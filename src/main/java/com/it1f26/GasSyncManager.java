package com.it1f26;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GasSyncManager {

    // GASのコールドスタートと302リダイレクトに耐えられるよう20秒に設定
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    // 送信順序の逆転を防ぐ単一デーモンスレッド
    private static final ExecutorService SYNC_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "GasSyncWorker");
        t.setDaemon(true);
        return t;
    });

    private static final Object QUEUE_LOCK = new Object();

    private static String getGasUrl() {
        String url = DatabaseManager.getConfigString("gas_url", "").trim();
        return url.startsWith("http") ? url : "";
    }

    /**
     * 未送信キューをすべてGASへ送り切る（同期実行）
     *
     * @return キューが空、または全件送信成功なら true / 通信失敗で未送信が残ったら false
     */
    public static boolean flushQueueSync() {
        synchronized (QUEUE_LOCK) {
            List<DatabaseManager.SyncQueueItem> pending = DatabaseManager.getPendingSyncQueue();
            if (pending.isEmpty()) {
                return true;
            }

            String url = getGasUrl();
            if (url.isEmpty()) {
                return false;
            }

            for (DatabaseManager.SyncQueueItem item : pending) {
                try {
                    String response = postJsonWithRetry(url, item.payloadJson, 25, 2);
                    if (response != null && (response.contains("\"ok\"") || response.contains("\"success\""))) {
                        DatabaseManager.deleteSyncQueueItem(item.queueId);
                    } else {
                        DatabaseManager.incrementSyncRetry(item.queueId);
                        System.err.println("GASキュー送信異常レスポンス (ID=" + item.queueId + "): " + response);
                        return false;
                    }
                } catch (Exception e) {
                    DatabaseManager.incrementSyncRetry(item.queueId);
                    System.err.println("GASキュー送信失敗・次回再送保留 (ID=" + item.queueId + "): " + e.getMessage());
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * スプレッドシートから全シートの最新データを取得し、ローカルDBに反映する
     * （未送信キューが残っている場合は先にすべて送信してから取得する）
     */
    public static boolean fetchAllFromGas() {
        String url = getGasUrl();
        if (url.isEmpty())
            return false;

        // 未送信のローカル記録を先に送り切る。送信できない（オフライン等）場合は上書きを中止してローカルデータを守る
        if (!flushQueueSync()) {
            System.err.println("未送信データが残っているため、スプレッドシートからの上書き同期を保留しました。");
            return false;
        }

        try {
            String jsonBody = "{\"action\":\"fetch_all\"}";
            String responseText = postJsonWithRetry(url, jsonBody, 25, 2);
            Map<String, List<List<String>>> sheets = parseFetchResponse(responseText);
            if (sheets == null || sheets.isEmpty())
                return false;

            DatabaseManager.applySyncedData(sheets);
            return true;
        } catch (Exception e) {
            System.err.println("GAS同期エラー（ローカルデータで継続します）: " + e.getMessage());
            return false;
        }
    }

    /**
     * 会計データ（金銭受払・売上・売上明細）を1リクエストにまとめてキュー保存＆非同期送信する
     */
    public static void sendSaleAsync(
            List<List<Object>> cashTxRows,
            List<Object> saleRow,
            List<List<Object>> saleItemRows) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"action\":\"complete_sale\",");
        sb.append("\"cash_transactions\":").append(toJsonRows(cashTxRows)).append(",");
        sb.append("\"sale\":").append(toJsonRow(saleRow)).append(",");
        sb.append("\"sale_items\":").append(toJsonRows(saleItemRows));
        sb.append("}");

        enqueueAndSendAsync(sb.toString());
    }

    /**
     * 両替データ（金銭受払・両替ログ）を1リクエストにまとめてキュー保存＆非同期送信する
     */
    public static void sendExchangeAsync(
            List<List<Object>> cashTxRows,
            List<Object> exchangeRow) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"action\":\"record_exchange\",");
        sb.append("\"cash_transactions\":").append(toJsonRows(cashTxRows)).append(",");
        sb.append("\"exchange\":").append(toJsonRow(exchangeRow));
        sb.append("}");

        enqueueAndSendAsync(sb.toString());
    }

    /**
     * 指定シートに複数行をキュー保存＆非同期で追記送信する
     */
    public static void appendRowsAsync(String sheetName, List<List<Object>> rows) {
        if (rows == null || rows.isEmpty())
            return;

        String payload = "{\"action\":\"append\",\"sheet\":\"" + escapeJson(sheetName)
                + "\",\"rows\":" + toJsonRows(rows) + "}";
        enqueueAndSendAsync(payload);
    }

    /**
     * 売り切れ状態の切替をキュー保存＆非同期で送信する
     */
    public static void updateSoldOutAsync(int itemId, int isSoldOut) {
        String payload = "{\"action\":\"update_sold_out\",\"item_id\":" + itemId
                + ",\"is_sold_out\":" + isSoldOut + "}";
        enqueueAndSendAsync(payload);
    }

    /**
     * 送信前にローカルDBの sync_queue へ保存し、単一ワーカースレッドで順次送信する
     */
    private static void enqueueAndSendAsync(String payload) {
        DatabaseManager.enqueueSyncPayload(payload);
        SYNC_EXECUTOR.submit(GasSyncManager::flushQueueSync);
    }

    private static String toJsonRows(List<List<Object>> rows) {
        if (rows == null || rows.isEmpty())
            return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0)
                sb.append(",");
            sb.append(toJsonRow(rows.get(i)));
        }
        sb.append("]");
        return sb.toString();
    }

    private static String toJsonRow(List<Object> row) {
        if (row == null || row.isEmpty())
            return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int j = 0; j < row.size(); j++) {
            if (j > 0)
                sb.append(",");
            Object val = row.get(j);
            if (val == null) {
                sb.append("\"\"");
            } else if (val instanceof Number || val instanceof Boolean) {
                sb.append(val);
            } else {
                sb.append("\"").append(escapeJson(String.valueOf(val))).append("\"");
            }
        }
        sb.append("]");
        return sb.toString();
    }

    /**
     * リトライ機能付きのJSON POST送信
     */
    private static String postJsonWithRetry(String url, String jsonBody, int timeoutSec, int maxRetries)
            throws Exception {
        Exception lastException = null;

        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(timeoutSec))
                        .header("Content-Type", "application/json; charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                        .build();

                HttpResponse<String> response = CLIENT.send(request,
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new RuntimeException("HTTP Error: " + response.statusCode());
                }
                return response.body();
            } catch (Exception e) {
                lastException = e;
                if (attempt < maxRetries) {
                    System.out.println("GAS接続再試行中 (" + (attempt + 1) + "/" + maxRetries + "): " + e.getMessage());
                    Thread.sleep(1500);
                }
            }
        }
        throw lastException;
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    // =========================================================================
    // GASレスポンス用 軽量JSONパーサー
    // =========================================================================

    private static Map<String, List<List<String>>> parseFetchResponse(String json) {
        if (json == null || !json.contains("\"status\":\"ok\""))
            return null;
        int sheetsIdx = json.indexOf("\"sheets\"");
        if (sheetsIdx < 0)
            return null;
        int objStart = json.indexOf('{', sheetsIdx);
        if (objStart < 0)
            return null;

        Map<String, List<List<String>>> result = new LinkedHashMap<>();
        int[] pos = { objStart + 1 };

        while (pos[0] < json.length()) {
            skipWhitespace(json, pos);
            if (pos[0] >= json.length() || json.charAt(pos[0]) == '}')
                break;
            if (json.charAt(pos[0]) == ',') {
                pos[0]++;
                continue;
            }
            String sheetName = readJsonString(json, pos);
            skipWhitespace(json, pos);
            if (pos[0] < json.length() && json.charAt(pos[0]) == ':')
                pos[0]++;
            skipWhitespace(json, pos);

            List<List<String>> rows = new ArrayList<>();
            if (pos[0] < json.length() && json.charAt(pos[0]) == '[') {
                pos[0]++;
                while (pos[0] < json.length()) {
                    skipWhitespace(json, pos);
                    if (json.charAt(pos[0]) == ']') {
                        pos[0]++;
                        break;
                    }
                    if (json.charAt(pos[0]) == ',') {
                        pos[0]++;
                        continue;
                    }
                    if (json.charAt(pos[0]) == '[') {
                        pos[0]++;
                        List<String> row = new ArrayList<>();
                        while (pos[0] < json.length()) {
                            skipWhitespace(json, pos);
                            if (json.charAt(pos[0]) == ']') {
                                pos[0]++;
                                break;
                            }
                            if (json.charAt(pos[0]) == ',') {
                                pos[0]++;
                                continue;
                            }
                            row.add(readJsonValueAsString(json, pos));
                        }
                        rows.add(row);
                    }
                }
            }
            result.put(sheetName, rows);
        }
        return result;
    }

    private static void skipWhitespace(String s, int[] pos) {
        while (pos[0] < s.length() && Character.isWhitespace(s.charAt(pos[0]))) {
            pos[0]++;
        }
    }

    private static String readJsonString(String s, int[] pos) {
        skipWhitespace(s, pos);
        if (pos[0] >= s.length() || s.charAt(pos[0]) != '"')
            return "";
        pos[0]++;
        StringBuilder sb = new StringBuilder();
        while (pos[0] < s.length()) {
            char c = s.charAt(pos[0]++);
            if (c == '"')
                break;
            if (c == '\\' && pos[0] < s.length()) {
                char next = s.charAt(pos[0]++);
                switch (next) {
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    default -> sb.append(next);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String readJsonValueAsString(String s, int[] pos) {
        skipWhitespace(s, pos);
        if (pos[0] < s.length() && s.charAt(pos[0]) == '"') {
            return readJsonString(s, pos);
        }
        int start = pos[0];
        while (pos[0] < s.length() && s.charAt(pos[0]) != ',' && s.charAt(pos[0]) != ']') {
            pos[0]++;
        }
        return s.substring(start, pos[0]).trim();
    }

    /**
     * スプレッドシート上の全業務ログをクリアし、init_log に実行履歴を追記する
     */
    public static boolean resetLogsOnGas(String initId, String createdAt, String staffName) {
        String url = getGasUrl();
        try {
            String jsonBody = String.format(
                    "{\"action\":\"resetLogs\",\"initRow\":[\"%s\",\"%s\",\"%s\"]}",
                    escapeJson(initId), escapeJson(createdAt), escapeJson(staffName));
            String response = postJsonWithRetry(url, jsonBody, 25, 2);
            if (response != null && (response.contains("\"ok\"") || response.contains("\"success\""))) {
                DatabaseManager.clearSyncQueue();
                return true;
            }
            System.err.println("[GAS resetLogs error] response=" + response);
            return false;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 未送信キューをすべて送信し、全件完了したかを非同期で返す（PC終了前の確認用）
     */
    public static java.util.concurrent.CompletableFuture<Boolean> flushQueueAsync() {
        return java.util.concurrent.CompletableFuture.supplyAsync(GasSyncManager::flushQueueSync);
    }

    /**
     * スプレッドシートから最新データを非同期で同期する（同一PCでの交代開始用）
     */
    public static java.util.concurrent.CompletableFuture<Boolean> fetchAllFromGasAsync() {
        return java.util.concurrent.CompletableFuture.supplyAsync(GasSyncManager::fetchAllFromGas);
    }
}