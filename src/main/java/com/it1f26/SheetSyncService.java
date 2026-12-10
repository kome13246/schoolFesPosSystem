package com.it1f26;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class SheetSyncService {

    // GAS側の SECRET_TOKEN と一致させる合言葉
    private static final String SECRET_TOKEN = "it1f26_takoyaki";

    // HTTP通信を行うクライアント（GASの302リダイレクトに自動追従する設定）
    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    /**
     * スプレッドシートへ最新データを非同期（別スレッド）で送信する
     *
     * @param action           "sale"（会計完了） / "sold_out"（売切） / "reset"（初期化）
     * @param soldAt           会計日時（sale以外は null）
     * @param cartItems        今回の購入個数マップ（sale以外は null）
     * @param totalAmount      今回の会計合計（sale以外は 0）
     * @param menuList         最新のメニュー一覧
     * @param ingredientStocks 最新の材料在庫マップ（材料名 -> 残り在庫数）
     */
    public static void syncAsync(
            String action,
            String soldAt,
            Map<Integer, Integer> cartItems,
            int totalAmount,
            List<DatabaseManager.MenuItem> menuList,
            Map<String, Integer> ingredientStocks) {

        // 画面（レジ操作）を一切待たせないよう、裏側の別スレッドで実行する
        CompletableFuture.runAsync(() -> {
            try {
                String gasUrl = loadGasUrl();
                if (gasUrl == null || gasUrl.isBlank()) {
                    System.out.println("スプレッドシート連携スキップ: gas_url.txt が未設定です");
                    return;
                }

                // GASへ送るJSON文字列を組み立てる
                String jsonBody = buildJsonPayload(action, soldAt, cartItems, totalAmount, menuList, ingredientStocks);

                // POSTリクエストを作成して送信
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(gasUrl))
                        .timeout(Duration.ofSeconds(15))
                        .header("Content-Type", "application/json; charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                        .build();

                HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
                System.out.println("スプレッドシート同期完了 [" + action + "]: " + response.body());

            } catch (Exception e) {
                // 会場のWi-Fiが切れていても、ローカルのレジは止めずにログだけ出す
                System.err.println("スプレッドシート同期失敗（ローカルDBは保存済み）: " + e.getMessage());
            }
        });
    }

    /**
     * gas_url.txt からURLを読み込む
     */
    private static String loadGasUrl() {
        try {
            Path path = Path.of("gas_url.txt");
            if (!Files.exists(path)) return null;
            return Files.readString(path, StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * GASの doPost() が受け取る形式のJSON文字列を組み立てる
     */
    private static String buildJsonPayload(
            String action,
            String soldAt,
            Map<Integer, Integer> cartItems,
            int totalAmount,
            List<DatabaseManager.MenuItem> menuList,
            Map<String, Integer> ingredientStocks) {

        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"token\":\"").append(SECRET_TOKEN).append("\",");
        sb.append("\"action\":\"").append(action).append("\",");

        // 1. 会計データ（action が "sale" のときだけ中身を入れる）
        if ("sale".equals(action) && cartItems != null) {
            sb.append("\"sale\":{");
            sb.append("\"soldAt\":\"").append(escapeJson(soldAt)).append("\",");
            sb.append("\"totalAmount\":").append(totalAmount).append(",");
            sb.append("\"items\":{");
            boolean firstItem = true;
            for (Map.Entry<Integer, Integer> entry : cartItems.entrySet()) {
                if (!firstItem) sb.append(",");
                sb.append("\"").append(entry.getKey()).append("\":").append(entry.getValue());
                firstItem = false;
            }
            sb.append("}},");
        }

        // 2. 商品の販売状況リスト
        sb.append("\"menuStatus\":[");
        for (int i = 0; i < menuList.size(); i++) {
            DatabaseManager.MenuItem item = menuList.get(i);
            String status = item.isSoldOut ? "売切" : (item.isLowStock ? "＊材料に注意" : "販売中");
            if (i > 0) sb.append(",");
            sb.append("{")
              .append("\"name\":\"").append(escapeJson(item.name)).append("\",")
              .append("\"price\":").append(item.price).append(",")
              .append("\"status\":\"").append(status).append("\"")
              .append("}");
        }
        sb.append("],");

        // 3. 材料の残り在庫リスト
        sb.append("\"ingredients\":[");
        int idx = 0;
        for (Map.Entry<String, Integer> entry : ingredientStocks.entrySet()) {
            if (idx > 0) sb.append(",");
            sb.append("{")
              .append("\"name\":\"").append(escapeJson(entry.getKey())).append("\",")
              .append("\"stock\":").append(entry.getValue())
              .append("}");
            idx++;
        }
        sb.append("]");

        sb.append("}");
        return sb.toString();
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
/**
     * 両替履歴をスプレッドシートへ非同期送信する
     */
    public static void syncExchangeAsync(String exchangedAt, String staffName, String detail, int diffAmount) {
        CompletableFuture.runAsync(() -> {
            try {
                String gasUrl = loadGasUrl();
                if (gasUrl == null || gasUrl.isBlank()) return;

                String jsonBody = "{"
                        + "\"token\":\"" + SECRET_TOKEN + "\","
                        + "\"action\":\"exchange\","
                        + "\"exchange\":{"
                        + "\"exchangedAt\":\"" + escapeJson(exchangedAt) + "\","
                        + "\"staffName\":\"" + escapeJson(staffName) + "\","
                        + "\"detail\":\"" + escapeJson(detail) + "\","
                        + "\"diffAmount\":" + diffAmount
                        + "}}";

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(gasUrl))
                        .timeout(Duration.ofSeconds(15))
                        .header("Content-Type", "application/json; charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                        .build();

                HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
                System.out.println("スプレッドシート同期完了 [exchange]: " + response.body());
            } catch (Exception e) {
                System.err.println("両替履歴のスプレッドシート送信失敗: " + e.getMessage());
            }
        });
    }
}