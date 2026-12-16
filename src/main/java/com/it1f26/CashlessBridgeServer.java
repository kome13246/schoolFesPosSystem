package com.it1f26;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * PC（JavaFX POS）と iPhone（Safari ＋ Square POS Tap to Pay）を
 * Tailscale Serve（HTTPS）経由でリアルタイム連携する内蔵HTTPブリッジサーバー。
 */
public class CashlessBridgeServer {

    private static final CashlessBridgeServer INSTANCE = new CashlessBridgeServer();
    private static final long PHONE_CONNECTED_WINDOW_MS = 22_000L;
    private static final long LONG_POLL_TIMEOUT_MS = 15_000L;
    private static final int MAX_NOTES_LENGTH = 500;
    private static final int MAX_TRACKED_SESSIONS = 60;

    private final Object lifecycleLock = new Object();
    private final Object stateLock = new Object();
    private final AtomicLong stateVersion = new AtomicLong(1);
    public record ConnectedDevice(String deviceId, String deviceName, long firstSeenEpochMs, long lastSeenEpochMs) {}

    private final Map<String, ConnectedDevice> devices = new ConcurrentHashMap<>();
    private final AtomicReference<CashlessPaymentSession> activeSession = new AtomicReference<>();
    private final Map<String, CashlessPaymentSession> sessionsById = new ConcurrentHashMap<>();
    private final AtomicReference<Consumer<CashlessPaymentSession>> sessionListener = new AtomicReference<>();
    // 会計画面が閉じた後（PC側キャンセル後など）に Square 決済完了を受信した場合の通知先
    private final AtomicReference<Consumer<CashlessPaymentSession>> unclaimedCompletionHandler = new AtomicReference<>();

    private volatile HttpServer server;
    private volatile ExecutorService executor;
    private volatile CashlessConfig config;
    private volatile boolean running = false;
    private volatile String lastStartupError = "";
    private volatile String cachedBridgeHtml;

    private CashlessBridgeServer() {
    }

    public static CashlessBridgeServer getInstance() {
        return INSTANCE;
    }

    public void start() {
        synchronized (lifecycleLock) {
            if (running) {
                return;
            }
            this.config = CashlessConfig.load();
            int port = this.config.bridgePort;
            try {
                // Tailscale Serve（tailscale serve --bg <port>）からのローカル転送を受けるため 127.0.0.1 にバインド
                HttpServer httpServer = HttpServer.create(
                        new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 32);

                ExecutorService pool = Executors.newCachedThreadPool(r -> {
                    Thread t = new Thread(r, "CashlessBridgeWorker");
                    t.setDaemon(true);
                    return t;
                });
                httpServer.setExecutor(pool);

                httpServer.createContext("/", this::handleRoot);
                httpServer.createContext("/api/status", this::handleApiStatus);
                httpServer.createContext("/api/poll", this::handleApiPoll);
                httpServer.createContext("/api/payments/launched", this::handleApiLaunched);
                httpServer.createContext("/api/payments/cancel", this::handleApiCancel);
                httpServer.createContext("/callback", this::handleSquareCallback);

                httpServer.start();
                this.server = httpServer;
                this.executor = pool;
                this.running = true;
                this.lastStartupError = "";
                System.out.println("[CashlessBridge] 起動完了: http://127.0.0.1:" + port);
            } catch (Exception e) {
                this.running = false;
                this.lastStartupError = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
                System.err.println("[CashlessBridge] 起動エラー (port=" + port + "): " + this.lastStartupError);
            }
        }
    }

    public void stop() {
        synchronized (lifecycleLock) {
            running = false;
            devices.clear();
            bumpStateVersion();
            if (server != null) {
                try {
                    server.stop(0);
                } catch (Exception ignored) {
                }
                server = null;
            }
            if (executor != null) {
                executor.shutdownNow();
                executor = null;
            }
        }
    }

    public void reloadAndRestart() {
        stop();
        start();
    }

    public boolean isRunning() {
        return running;
    }

    public String getLastStartupError() {
        return lastStartupError;
    }

    public CashlessConfig getConfig() {
        CashlessConfig c = this.config;
        return c != null ? c : CashlessConfig.load();
    }

    public boolean isPhoneConnected() {
        return !getConnectedDevices().isEmpty();
    }

    public List<ConnectedDevice> getConnectedDevices() {
        long cutoff = System.currentTimeMillis() - PHONE_CONNECTED_WINDOW_MS;
        devices.values().removeIf(d -> d.lastSeenEpochMs() < cutoff);
        return devices.values().stream()
                .sorted(Comparator.comparingLong(ConnectedDevice::firstSeenEpochMs)
                        .thenComparing(ConnectedDevice::deviceId))
                .toList();
    }

    public void setSessionListener(Consumer<CashlessPaymentSession> listener) {
        this.sessionListener.set(listener);
    }

    public void clearSessionListener(Consumer<CashlessPaymentSession> listener) {
        this.sessionListener.compareAndSet(listener, null);
    }

    public void setUnclaimedCompletionHandler(Consumer<CashlessPaymentSession> handler) {
        this.unclaimedCompletionHandler.set(handler);
    }

    /**
     * 会計画面で処理されなかった Square 決済完了を PC 側へ警告する（売上として記録済みのものは無視）。
     */
    public void reportUnclaimedCompletion(CashlessPaymentSession session) {
        if (session == null || session.isSaleRecorded()) {
            return;
        }
        System.err.println("[CashlessBridge] 未確定の Square 決済完了を受信: requestId=" + session.requestId
                + ", amount=" + session.amountYen + ", tx=" + session.getTransactionId());
        Consumer<CashlessPaymentSession> handler = unclaimedCompletionHandler.get();
        if (handler != null) {
            try {
                handler.accept(session);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    public CashlessPaymentSession findSession(String requestId) {
        return requestId == null ? null : sessionsById.get(requestId);
    }

    /**
     * PCの「キャッシュレス決済へ」押下時に呼び出し、新しい決済リクエストを作成してiPhoneへ即時配信する。
     */
    public CashlessPaymentSession createPaymentRequest(
            Map<Integer, Integer> cart,
            List<DatabaseManager.MenuItem> menuList,
            int totalAmount,
            String staffId) {
        return createPaymentRequest(cart, menuList, totalAmount, staffId, "", "");
    }

    public CashlessPaymentSession createPaymentRequest(
            Map<Integer, Integer> cart, List<DatabaseManager.MenuItem> menuList,
            int totalAmount, String staffId, String targetDeviceId, String targetDeviceName) {

        this.config = CashlessConfig.load();
        if (!running) {
            start();
        }

        // 以前の未完了セッションが残っていればキャンセル扱いにする
        CashlessPaymentSession prev = activeSession.get();
        if (prev != null && !prev.isTerminal()) {
            prev.markCanceled("新しい決済リクエストに置き換えられました");
        }

        List<CashlessPaymentSession.LineItem> lineItems = new ArrayList<>();
        StringBuilder notesSb = new StringBuilder();
        if (menuList != null && cart != null) {
            for (DatabaseManager.MenuItem item : menuList) {
                int qty = cart.getOrDefault(item.itemId, 0);
                if (qty > 0) {
                    int subtotal = item.price * qty;
                    lineItems.add(new CashlessPaymentSession.LineItem(item.name, qty, subtotal));
                    if (notesSb.length() > 0) {
                        notesSb.append(", ");
                    }
                    notesSb.append(item.name).append("×").append(qty);
                }
            }
        }
        String notes = notesSb.length() > 0 ? notesSb.toString() : "学園祭POS決済";
        if (notes.length() > MAX_NOTES_LENGTH) {
            notes = notes.substring(0, MAX_NOTES_LENGTH - 1) + "…";
        }

        String requestId = DatabaseManager.generateId("CL");
        CashlessPaymentSession session = new CashlessPaymentSession(
                requestId, totalAmount, notes, lineItems, staffId, targetDeviceId, targetDeviceName);

        if (sessionsById.size() >= MAX_TRACKED_SESSIONS) {
            // 終了済み（完了・キャンセル・失敗）の古いセッションから破棄する（進行中のものは保持）
            sessionsById.values().removeIf(CashlessPaymentSession::isTerminal);
        }
        sessionsById.put(requestId, session);
        activeSession.set(session);
        bumpStateVersion();
        return session;
    }

    public void cancelSession(String requestId, String reason) {
        if (requestId == null || requestId.isBlank()) {
            return;
        }
        CashlessPaymentSession session = sessionsById.get(requestId);
        if (session != null && session.markCanceled(reason)) {
            if (activeSession.get() == session) {
                activeSession.set(null);
            }
            bumpStateVersion();
            notifyListener(session);
        }
    }

    public void clearActiveSession(String requestId) {
        CashlessPaymentSession current = activeSession.get();
        if (current != null && (requestId == null || requestId.equals(current.requestId))) {
            activeSession.compareAndSet(current, null);
            bumpStateVersion();
        }
    }

    /**
     * Square Point of Sale API（iOS URLスキーム）の起動URLを構築する。
     */
    public String buildSquareIosUrl(CashlessPaymentSession session, CashlessConfig cfg) {
        if (session == null || cfg == null || !cfg.isSquareReady()) {
            return "";
        }

        StringBuilder json = new StringBuilder();
        json.append("{");
        json.append("\"amount_money\":{");
        json.append("\"amount\":").append(session.amountYen).append(",");
        json.append("\"currency_code\":\"JPY\"");
        json.append("},");
        json.append("\"callback_url\":\"").append(escapeJson(cfg.getCallbackUrl())).append("\",");
        json.append("\"client_id\":\"").append(escapeJson(cfg.squareApplicationId)).append("\",");
        json.append("\"version\":\"1.3\",");
        json.append("\"state\":\"").append(escapeJson(session.requestId)).append("\",");
        json.append("\"notes\":\"").append(escapeJson(session.notes)).append("\",");
        json.append("\"options\":{");
        json.append("\"supported_tender_types\":[");
        List<String> tenders = cfg.getTenderTypeList();
        for (int i = 0; i < tenders.size(); i++) {
            if (i > 0) {
                json.append(",");
            }
            json.append("\"").append(escapeJson(tenders.get(i))).append("\"");
        }
        json.append("],");
        json.append("\"auto_return\":").append(cfg.autoReturn).append(",");
        json.append("\"skip_receipt\":").append(cfg.skipReceipt).append(",");
        json.append("\"clear_default_fees\":").append(cfg.clearDefaultFees);
        json.append("}");
        json.append("}");

        String encoded = URLEncoder.encode(json.toString(), StandardCharsets.UTF_8).replace("+", "%20");
        return "square-commerce-v1://payment/create?data=" + encoded;
    }

    // =========================================================================
    // HTTP ハンドラー
    // =========================================================================

    private void handleRoot(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (!"/".equals(path) && !"/index.html".equals(path)) {
            sendText(exchange, 404, "text/plain; charset=UTF-8", "Not Found");
            return;
        }
        sendText(exchange, 200, "text/html; charset=UTF-8", loadBridgeHtml());
    }

    private void handleApiStatus(HttpExchange exchange) throws IOException {
        if (!isAuthorized(exchange)) {
            sendText(exchange, 401, "application/json; charset=UTF-8",
                    "{\"error\":\"unauthorized\",\"message\":\"トークンが一致しません。PCの管理画面から正しいURLを開いてください。\"}");
            return;
        }
        String deviceId = registerDevice(exchange, parseQuery(exchange.getRequestURI().getRawQuery()));
        sendText(exchange, 200, "application/json; charset=UTF-8", buildStatusJson(deviceId));
    }

    private void handleApiPoll(HttpExchange exchange) throws IOException {
        if (!isAuthorized(exchange)) {
            sendText(exchange, 401, "application/json; charset=UTF-8", "{\"error\":\"unauthorized\"}");
            return;
        }

        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String deviceId = registerDevice(exchange, query);
        long since = parseLongSafe(query.get("since"), 0L);

        if (since > 0 && stateVersion.get() == since) {
            synchronized (stateLock) {
                long deadline = System.currentTimeMillis() + LONG_POLL_TIMEOUT_MS;
                while (running && stateVersion.get() == since) {
                    long remaining = deadline - System.currentTimeMillis();
                    if (remaining <= 0) {
                        break;
                    }
                    try {
                        stateLock.wait(remaining);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        sendText(exchange, 200, "application/json; charset=UTF-8", buildStatusJson(deviceId));
    }

    private void handleApiLaunched(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendText(exchange, 405, "application/json; charset=UTF-8", "{\"error\":\"method_not_allowed\"}");
            return;
        }
        if (!isAuthorized(exchange)) {
            sendText(exchange, 401, "application/json; charset=UTF-8", "{\"error\":\"unauthorized\"}");
            return;
        }

        String body = readRequestBody(exchange);
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String requestId = firstNonBlank(extractJsonString(body, "requestId"), query.get("requestId"));

        CashlessPaymentSession session = resolveSession(requestId);
        if (session != null && session.markLaunched()) {
            bumpStateVersion();
            notifyListener(session);
        }
        sendText(exchange, 200, "application/json; charset=UTF-8", "{\"status\":\"ok\"}");
    }

    private void handleApiCancel(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendText(exchange, 405, "application/json; charset=UTF-8", "{\"error\":\"method_not_allowed\"}");
            return;
        }
        if (!isAuthorized(exchange)) {
            sendText(exchange, 401, "application/json; charset=UTF-8", "{\"error\":\"unauthorized\"}");
            return;
        }

        String body = readRequestBody(exchange);
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String requestId = firstNonBlank(extractJsonString(body, "requestId"), query.get("requestId"));
        String reason = firstNonBlank(extractJsonString(body, "reason"), "iPhone側でキャンセルされました");

        CashlessPaymentSession session = resolveSession(requestId);
        if (session != null && session.markCanceled(reason)) {
            if (activeSession.get() == session) {
                activeSession.set(null);
            }
            bumpStateVersion();
            notifyListener(session);
        }
        sendText(exchange, 200, "application/json; charset=UTF-8", "{\"status\":\"ok\"}");
    }

    /**
     * Square POS アプリ（iPhone）からのコールバック受信エンドポイント。
     * 例: GET /callback?data={"status":"ok","transaction_id":"...","client_transaction_id":"...","state":"CL-..."}
     */
    private void handleSquareCallback(HttpExchange exchange) throws IOException {
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        String rawData = query.get("data");

        if (rawData == null || rawData.isBlank()) {
            String html = buildCallbackHtml(
                    false,
                    "コールバック情報が見つかりません",
                    "Squareアプリからの決済データ（dataパラメータ）が空でした。PC側で状態を確認してください。",
                    0);
            sendText(exchange, 400, "text/html; charset=UTF-8", html);
            return;
        }

        String status = extractJsonString(rawData, "status");
        String state = extractJsonString(rawData, "state");
        String txId = firstNonBlank(
                extractJsonString(rawData, "transaction_id"),
                extractJsonString(rawData, "client_transaction_id"));
        String errorCode = extractJsonString(rawData, "error_code");

        // コールバックは iPhone Safari 経由で無認証のため、PC が発行した state と完全一致する場合のみ受け付ける
        CashlessPaymentSession session = (state == null || state.isBlank()) ? null : sessionsById.get(state.trim());
        if (session == null) {
            String html = buildCallbackHtml(
                    false,
                    "対応する決済リクエストが見つかりません",
                    "すでに完了・キャンセルされた決済か、PCアプリが再起動されています。（state=" + state + "）",
                    0);
            sendText(exchange, 200, "text/html; charset=UTF-8", html);
            return;
        }

        boolean success = "ok".equalsIgnoreCase(status);
        String title;
        String detail;

        if (success) {
            boolean changed = session.markCompleted(txId);
            if (activeSession.get() == session) {
                activeSession.set(null);
            }
            bumpStateVersion();
            if (changed) {
                if (sessionListener.get() != null) {
                    notifyListener(session);
                } else {
                    reportUnclaimedCompletion(session);
                }
            }
            if (session.isCompletedAfterCancel() && !session.isSaleRecorded()) {
                title = "決済は完了しましたが、レジ側は会計キャンセル済みです";
                detail = "Squareでは決済済みです。レジPCに表示される案内に従って、売上の手動記録またはSquareでの返金を行ってください。";
            } else {
                title = "決済が完了しました！";
                detail = "レジPCへ売上完了を自動送信しました。まもなく待機画面に戻ります。";
            }
        } else if ("payment_canceled".equalsIgnoreCase(errorCode)) {
            boolean changed = session.markCanceled("Squareアプリで決済がキャンセルされました");
            if (activeSession.get() == session) {
                activeSession.set(null);
            }
            bumpStateVersion();
            if (changed) {
                notifyListener(session);
            }
            title = "決済がキャンセルされました";
            detail = "レジPCへキャンセルを通知しました。まもなく待機画面に戻ります。";
        } else {
            String jpReason = translateSquareErrorCode(errorCode);
            boolean changed = session.markFailed(errorCode, jpReason);
            if (activeSession.get() == session) {
                activeSession.set(null);
            }
            bumpStateVersion();
            if (changed) {
                notifyListener(session);
            }
            title = "決済エラー";
            detail = jpReason + (errorCode.isEmpty() ? "" : "（code: " + errorCode + "）");
        }

        String html = buildCallbackHtml(success, title, detail, session.amountYen);
        sendText(exchange, 200, "text/html; charset=UTF-8", html);
    }

    // =========================================================================
    // 内部ヘルパー
    // =========================================================================

    private CashlessPaymentSession resolveSession(String requestId) {
        if (requestId != null && !requestId.isBlank()) {
            CashlessPaymentSession byId = sessionsById.get(requestId.trim());
            if (byId != null) {
                return byId;
            }
        }
        return activeSession.get();
    }

    private boolean isAuthorized(HttpExchange exchange) {
        CashlessConfig cfg = getConfig();
        String expected = cfg.bridgeToken;
        if (expected == null || expected.isBlank()) {
            // CashlessConfig.load() で必ず生成されるため通常は到達しない（安全側に倒して拒否）
            return false;
        }
        String headerToken = exchange.getRequestHeaders().getFirst("X-Bridge-Token");
        if (tokenEquals(expected, headerToken)) {
            return true;
        }
        Map<String, String> query = parseQuery(exchange.getRequestURI().getRawQuery());
        return tokenEquals(expected, query.get("token"));
    }

    private static boolean tokenEquals(String expected, String actual) {
        if (actual == null || actual.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.trim().getBytes(StandardCharsets.UTF_8));
    }

    private String registerDevice(HttpExchange exchange, Map<String, String> query) {
        Headers headers = exchange.getRequestHeaders();
        String id = firstNonBlank(query.get("deviceId"), headers.getFirst("X-Device-Id"));
        if (id.isEmpty()) {
            return id;
        }
        String name = firstNonBlank(query.get("deviceName"), headers.getFirst("X-Device-Name"));
        String displayName = name.isEmpty() ? "iPhone (" + id.substring(0, Math.min(4, id.length())) + ")" : name;
        // 応答時に古いポーリングの端末名で上書きしないよう、受信時のみ更新する。
        devices.compute(id, (key, old) -> {
            long now = System.currentTimeMillis();
            long first = old == null || now - old.lastSeenEpochMs() > PHONE_CONNECTED_WINDOW_MS
                    ? now : old.firstSeenEpochMs();
            return new ConnectedDevice(id, displayName, first, now);
        });
        return id;
    }

    private void bumpStateVersion() {
        synchronized (stateLock) {
            stateVersion.incrementAndGet();
            stateLock.notifyAll();
        }
    }

    private void notifyListener(CashlessPaymentSession session) {
        Consumer<CashlessPaymentSession> listener = sessionListener.get();
        if (listener != null && session != null) {
            try {
                listener.accept(session);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    private String buildStatusJson(String requesterDeviceId) {
        long version = stateVersion.get();
        CashlessConfig cfg = getConfig();
        CashlessPaymentSession session = activeSession.get();
        if (session != null && (session.isTerminal()
                || (!session.targetDeviceId.isEmpty() && !session.targetDeviceId.equals(requesterDeviceId)))) {
            session = null;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"version\":").append(version).append(",");
        sb.append("\"configReady\":").append(cfg.isSquareReady()).append(",");
        sb.append("\"callbackUrl\":\"").append(escapeJson(cfg.getCallbackUrl())).append("\",");
        sb.append("\"activePayment\":");
        if (session == null) {
            sb.append("null");
        } else {
            sb.append("{");
            sb.append("\"requestId\":\"").append(escapeJson(session.requestId)).append("\",");
            sb.append("\"amountYen\":").append(session.amountYen).append(",");
            sb.append("\"notes\":\"").append(escapeJson(session.notes)).append("\",");
            sb.append("\"status\":\"").append(session.getStatus().name()).append("\",");
            sb.append("\"squareIosUrl\":\"").append(escapeJson(buildSquareIosUrl(session, cfg))).append("\",");
            sb.append("\"items\":[");
            for (int i = 0; i < session.items.size(); i++) {
                CashlessPaymentSession.LineItem li = session.items.get(i);
                if (i > 0) {
                    sb.append(",");
                }
                sb.append("{\"name\":\"").append(escapeJson(li.name))
                        .append("\",\"quantity\":").append(li.quantity)
                        .append(",\"subtotal\":").append(li.subtotal).append("}");
            }
            sb.append("]");
            sb.append("}");
        }
        sb.append("}");
        return sb.toString();
    }

    private String loadBridgeHtml() {
        if (cachedBridgeHtml != null) {
            return cachedBridgeHtml;
        }
        try (InputStream in = CashlessBridgeServer.class.getResourceAsStream("/cashless/index.html")) {
            if (in != null) {
                cachedBridgeHtml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                return cachedBridgeHtml;
            }
        } catch (IOException e) {
            System.err.println("cashless/index.html 読み込みエラー: " + e.getMessage());
        }
        return "<!doctype html><html lang='ja'><body><h1>Cashless Bridge UI not found</h1></body></html>";
    }

    private String buildCallbackHtml(boolean success, String title, String detail, int amountYen) {
        String accent = success ? "#16A34A" : "#DC2626";
        String bg = success ? "#F0FDF4" : "#FEF2F2";
        String badge = success ? "✓ 完了" : "！ 未完了";
        String amountHtml = amountYen > 0
                ? "<div style='font-size:36px;font-weight:800;margin:12px 0;color:#0F172A;'>¥" + amountYen + "</div>"
                : "";

        return "<!doctype html><html lang='ja'><head><meta charset='UTF-8'>"
                + "<meta name='viewport' content='width=device-width,initial-scale=1,viewport-fit=cover'>"
                + "<title>" + escapeHtml(title) + "</title>"
                + "<style>"
                + "body{margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;"
                + "font-family:-apple-system,BlinkMacSystemFont,'Hiragino Sans',sans-serif;background:#0F172A;color:#0F172A;padding:20px;box-sizing:border-box;}"
                + ".card{width:100%;max-width:420px;background:#fff;border-radius:20px;padding:28px 24px;text-align:center;"
                + "box-shadow:0 20px 50px rgba(0,0,0,0.35);}"
                + ".badge{display:inline-block;padding:6px 16px;border-radius:999px;font-weight:700;font-size:15px;"
                + "background:" + bg + ";color:" + accent + ";}"
                + "h1{font-size:22px;margin:16px 0 8px;}"
                + "p{font-size:15px;color:#475569;line-height:1.6;margin:0 0 22px;}"
                + "a.btn{display:block;width:100%;padding:16px;border-radius:14px;background:#1E88E5;color:#fff;"
                + "font-size:17px;font-weight:700;text-decoration:none;box-sizing:border-box;}"
                + "</style></head><body><div class='card'>"
                + "<div class='badge'>" + badge + "</div>"
                + "<h1>" + escapeHtml(title) + "</h1>"
                + amountHtml
                + "<p>" + escapeHtml(detail) + "</p>"
                + "<a class='btn' href='/'>待機画面に戻る</a>"
                + "</div>"
                + "<script>setTimeout(function(){ window.location.replace('/'); }, 1800);</script>"
                + "</body></html>";
    }

    private static String translateSquareErrorCode(String code) {
        if (code == null || code.isBlank()) {
            return "Square決済が完了しませんでした";
        }
        return switch (code) {
            case "payment_canceled" -> "Squareアプリで決済がキャンセルされました";
            case "not_logged_in", "user_not_logged_in" -> "Square POSアプリにログインしていません";
            case "user_not_active" -> "Squareアカウントが有効化されていません（本人確認・カード決済の有効化を確認してください）";
            case "user_id_mismatch" -> "Squareアカウントが一致しません";
            case "no_network_connection", "no_network" -> "iPhoneがオフラインのため決済できませんでした";
            case "unsupported_api_version" -> "Square POSアプリを最新版にアップデートしてください";
            case "client_not_authorized" -> "Square Developer Console で Point of Sale API（iOS の Bundle ID / Web Callback URL）が許可されていません";
            case "invalid_callback_url" -> "Square Developer ConsoleのWeb Callback URLが一致していません";
            case "data_invalid" -> "Squareへ送信したデータ形式が不正です";
            case "amount_invalid_format" -> "決済金額の形式が不正です";
            case "amount_too_small" -> "決済金額がSquareの下限未満です";
            case "amount_too_large" -> "決済金額がSquareの上限を超えています";
            case "currency_code_mismatch", "unsupported_currency_code", "currency_code_missing" ->
                "通貨設定（JPY）がSquareアカウントと一致しません";
            case "unsupported_tender_type", "invalid_tender_type" ->
                "指定された決済手段がSquare側で使用できません（対応決済種別の設定を確認してください）";
            case "could_not_perform" -> "Square POSアプリが別の処理中のため決済を開始できませんでした";
            default -> "Square決済エラー（" + code + "）";
        };
    }

    private static void sendText(HttpExchange exchange, int statusCode, String contentType, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", contentType);
        headers.set("Cache-Control", "no-store, no-cache, must-revalidate");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static String readRequestBody(HttpExchange exchange) throws IOException {
        try (InputStream in = exchange.getRequestBody()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> map = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return map;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq >= 0) {
                String k = safeUrlDecode(pair.substring(0, eq));
                String v = safeUrlDecode(pair.substring(eq + 1));
                map.putIfAbsent(k, v);
            } else if (!pair.isEmpty()) {
                map.putIfAbsent(safeUrlDecode(pair), "");
            }
        }
        return map;
    }

    private static String safeUrlDecode(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            // 不正な %エスケープでもハンドラーを落とさない
            return s;
        }
    }

    private static String extractJsonString(String json, String key) {
        if (json == null || key == null) {
            return "";
        }
        String needle = "\"" + key + "\"";
        int keyIdx = json.indexOf(needle);
        if (keyIdx < 0) {
            return "";
        }
        int colonIdx = json.indexOf(':', keyIdx + needle.length());
        if (colonIdx < 0) {
            return "";
        }
        int i = colonIdx + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        if (i >= json.length() || json.charAt(i) != '"') {
            return "";
        }
        i++;
        StringBuilder sb = new StringBuilder();
        while (i < json.length()) {
            char c = json.charAt(i++);
            if (c == '"') {
                break;
            }
            if (c == '\\' && i < json.length()) {
                char next = json.charAt(i++);
                switch (next) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case '/' -> sb.append('/');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'u' -> {
                        if (i + 4 <= json.length()) {
                            String hex = json.substring(i, i + 4);
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                                i += 4;
                            } catch (NumberFormatException ignored) {
                                sb.append('u');
                            }
                        }
                    }
                    default -> sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String escapeJson(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static String escapeHtml(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String firstNonBlank(String a, String b) {
        if (a != null && !a.isBlank()) {
            return a.trim();
        }
        return b == null ? "" : b.trim();
    }

    private static long parseLongSafe(String s, long fallback) {
        if (s == null || s.isBlank()) {
            return fallback;
        }
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
