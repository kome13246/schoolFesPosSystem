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
import java.util.concurrent.CompletableFuture;

public class GasSyncManager {

    // GASのコールドスタートと302リダイレクトに耐えられるよう20秒に設定
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    private static String getGasUrl() {
        String url = DatabaseManager.getConfigString("gas_url", "").trim();
        return url.startsWith("http") ? url : "";
    }

    /**
     * スプレッドシートから全シートの最新データを取得し、ローカルDBに反映する
     * 
     * @return 同期成功なら true、URL未設定または通信エラーなら false
     */
    public static boolean fetchAllFromGas() {
        String url = getGasUrl();
        if (url.isEmpty())
            return false;

        try {
            String jsonBody = "{\"action\":\"fetch_all\"}";
            // タイムアウト25秒・最大2回リトライで取得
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
     * 指定シートに複数行を非同期で追記送信する
     */
    public static void appendRowsAsync(String sheetName, List<List<Object>> rows) {
        String url = getGasUrl();
        if (url.isEmpty() || rows == null || rows.isEmpty())
            return;

        StringBuilder sb = new StringBuilder();
        sb.append("{\"action\":\"append\",\"sheet\":\"").append(escapeJson(sheetName)).append("\",\"rows\":[");
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0)
                sb.append(",");
            sb.append("[");
            List<Object> row = rows.get(i);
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
        }
        sb.append("]}");

        final String payload = sb.toString();
        CompletableFuture.runAsync(() -> {
            try {
                postJsonWithRetry(url, payload, 25, 2);
            } catch (Exception e) {
                System.err.println("GAS送信失敗 (" + sheetName + "): " + e.getMessage());
            }
        });
    }

    /**
     * 売り切れ状態の切替を非同期で送信する
     */
    public static void updateSoldOutAsync(int itemId, int isSoldOut) {
        String url = getGasUrl();
        if (url.isEmpty())
            return;

        String payload = "{\"action\":\"update_sold_out\",\"item_id\":" + itemId + ",\"is_sold_out\":" + isSoldOut
                + "}";
        CompletableFuture.runAsync(() -> {
            try {
                postJsonWithRetry(url, payload, 25, 2);
            } catch (Exception e) {
                System.err.println("GAS売切更新失敗: " + e.getMessage());
            }
        });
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
                pos[0]++; // 外側の '['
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
                        pos[0]++; // 行の '['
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
            // ※既存のPOST送信処理に合わせて JSON ペイロードを送信してください
            String jsonBody = String.format(
                    "{\"action\":\"resetLogs\",\"initRow\":[\"%s\",\"%s\",\"%s\"]}",
                    escapeJson(initId), escapeJson(createdAt), escapeJson(staffName));
            String response = postJsonWithRetry(url, jsonBody, 25, 2); // 既存のPOST送信メソッドを呼び出し
            // "ok" と "success" のどちらで返ってきても成功扱いにする
            if (response != null && (response.contains("\"ok\"") || response.contains("\"success\""))) {
                return true;
            }
            System.err.println("[GAS resetLogs error] response=" + response);
            return false;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

}