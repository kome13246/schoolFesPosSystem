package com.it1f26;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class DatabaseManager {

    // プロジェクトのフォルダ直下に「pos.db」というデータベースファイルを作る指定
    private static final String DB_URL = "jdbc:sqlite:pos.db";

    /**
     * データベースに接続するためのメソッド（他のメソッドから何度も使い回す）
     */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    /**
     * アプリ起動時に1回だけ呼ぶ：テーブル作成と初期データ投入
     */
    public static void initializeDatabase() {
        // try (...) の括弧の中に書いたものは、処理が終わると自動で安全に閉じられる（try-with-resources文）
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {

            // 1. メニュー表
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS menu (
                    item_id INTEGER PRIMARY KEY,
                    name TEXT NOT NULL,
                    price INTEGER NOT NULL,
                    is_sold_out INTEGER NOT NULL DEFAULT 0
                )
            """);

            // 2. 材料表
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS ingredients (
                    ing_id INTEGER PRIMARY KEY,
                    name TEXT NOT NULL,
                    stock INTEGER NOT NULL
                )
            """);

            // 3. 商品ごとの必要材料（どの商品に、どの材料が、何個必要か）
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS recipe (
                    item_id INTEGER NOT NULL,
                    ing_id INTEGER NOT NULL,
                    required_qty INTEGER NOT NULL,
                    PRIMARY KEY (item_id, ing_id)
                )
            """);

            // 4. 所持紙幣・硬貨表
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS cash_drawer (
                    denomination INTEGER PRIMARY KEY,
                    count INTEGER NOT NULL
                )
            """);

            // 5. 売上実績ヘッダ表（1回の会計ごとの記録）
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sales_header (
                    sale_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sold_at TEXT NOT NULL,
                    total_amount INTEGER NOT NULL,
                    received_amount INTEGER NOT NULL,
                    change_amount INTEGER NOT NULL
                )
            """);

            // 6. 売上実績明細表（その会計でどの商品を何個買ったか）
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sales_detail (
                    detail_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sale_id INTEGER NOT NULL,
                    item_id INTEGER NOT NULL,
                    quantity INTEGER NOT NULL
                )
            """);

            // メニュー表の中身を数えて、0件（初回起動）のときだけ初期データを入れる
            ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM menu");
            if (rs.next() && rs.getInt(1) == 0) {
                insertInitialData(stmt);
                System.out.println("初回起動：データベースと初期データを作成しました！");
            } else {
                System.out.println("既存のデータベースを読み込みました。");
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * 画面構成案に合わせた初期データ投入（privateなのでこのクラスの中からしか呼ばれない）
     */
    private static void insertInitialData(Statement stmt) throws SQLException {
        
        // メニュー4種（価格と売切フラグ0=販売中）
        stmt.execute("INSERT INTO menu VALUES (1, 'ノーマル', 300, 0)");
        stmt.execute("INSERT INTO menu VALUES (2, 'ネギまよ', 350, 0)");
        stmt.execute("INSERT INTO menu VALUES (3, '明太マヨ', 350, 0)");
        stmt.execute("INSERT INTO menu VALUES (4, '明太ネギまよ', 400, 0)");

        // 材料4種（在庫数）
        stmt.execute("INSERT INTO ingredients VALUES (1, '共通ベース(生地・タコ・舟)', 100)");
        stmt.execute("INSERT INTO ingredients VALUES (2, 'ネギ', 50)");
        stmt.execute("INSERT INTO ingredients VALUES (3, 'マヨネーズ', 40)");
        stmt.execute("INSERT INTO ingredients VALUES (4, '明太ソース', 30)");

        // レシピ（商品ID, 材料ID, 1食あたりの消費量）
        stmt.execute("INSERT INTO recipe VALUES (1, 1, 1)"); // ノーマル：共通1
        stmt.execute("INSERT INTO recipe VALUES (2, 1, 1), (2, 2, 1), (2, 3, 1)"); // ネギまよ：共通1, ネギ1, マヨ1
        stmt.execute("INSERT INTO recipe VALUES (3, 1, 1), (3, 4, 1)"); // 明太マヨ：共通1, 明太1
        stmt.execute("INSERT INTO recipe VALUES (4, 1, 1), (4, 2, 1), (4, 3, 1), (4, 4, 1)"); // 明太ネギまよ：全部1

        // 初期釣銭準備金（金種, 枚数）
        stmt.execute("INSERT INTO cash_drawer VALUES (10000, 0), (5000, 0), (1000, 3), (500, 5), (100, 12), (50, 9), (10, 30)");
    }
    /**
     * 1枚目の商品カード1枚分のデータをまとめる箱（内部クラス）
     */
    public static class MenuItem {
        public final int itemId;
        public final String name;
        public final int price;
        public final boolean isSoldOut;
        public final boolean isLowStock; // 材料が1食分未満なら true（「＊材料に注意」表示用）

        public MenuItem(int itemId, String name, int price, boolean isSoldOut, boolean isLowStock) {
            this.itemId = itemId;
            this.name = name;
            this.price = price;
            this.isSoldOut = isSoldOut;
            this.isLowStock = isLowStock;
        }
    }

    /**
     * メニュー一覧と、材料不足警告フラグを取得する
     */
    public static List<MenuItem> getMenuList() {
        List<MenuItem> list = new ArrayList<>();
        // menu表とrecipe表・ingredients表を結合し、1つでも在庫 < 必要数 の材料があれば low_stock_count > 0 になるSQL
        String sql = """
            SELECT m.item_id, m.name, m.price, m.is_sold_out,
                   SUM(CASE WHEN i.stock < r.required_qty THEN 1 ELSE 0 END) AS low_stock_count
            FROM menu m
            LEFT JOIN recipe r ON m.item_id = r.item_id
            LEFT JOIN ingredients i ON r.ing_id = i.ing_id
            GROUP BY m.item_id, m.name, m.price, m.is_sold_out
            ORDER BY m.item_id
        """;

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                list.add(new MenuItem(
                    rs.getInt("item_id"),
                    rs.getString("name"),
                    rs.getInt("price"),
                    rs.getInt("is_sold_out") == 1,
                    rs.getInt("low_stock_count") > 0
                ));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    /**
     * 所持紙幣・硬貨の枚数を取得する（10000円〜10円）
     */
    public static Map<Integer, Integer> getCashDrawer() {
        Map<Integer, Integer> map = new LinkedHashMap<>();
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT denomination, count FROM cash_drawer ORDER BY denomination DESC")) {
            while (rs.next()) {
                map.put(rs.getInt("denomination"), rs.getInt("count"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return map;
    }

    /**
     * 商品を「売り切れ」状態に更新する
     */
    public static void markSoldOut(int itemId) {
        String sql = "UPDATE menu SET is_sold_out = 1 WHERE item_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, itemId);
            ps.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * これまでの売上合計金額を取得する
     */
    public static int getTotalSalesAmount() {
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COALESCE(SUM(total_amount), 0) FROM sales_header")) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    /**
     * これまでの総売上個数を取得する
     */
    public static int getTotalSoldCount() {
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COALESCE(SUM(quantity), 0) FROM sales_detail")) {
            if (rs.next()) return rs.getInt(1);
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }
/**
     * 3枚目の「会計完了」押下時のDB一括更新（トランザクション処理）
     */
    public static void completeSale(
            Map<Integer, Integer> cartItems,     // item_id -> 購入個数
            int totalAmount,
            int receivedAmount,
            int changeAmount,
            Map<Integer, Integer> receivedCash,  // 金種 -> 受取枚数
            Map<Integer, Integer> returnCash     // 金種 -> 返却枚数
    ) throws SQLException {

        try (Connection conn = getConnection()) {
            // オートコミット（1文ごとの自動確定）をオフにして、一括処理を開始する
            conn.setAutoCommit(false);

            try {
                // 1. 売上実績ヘッダ表に登録し、自動採番された sale_id を取得する
                String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                int saleId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO sales_header (sold_at, total_amount, received_amount, change_amount) VALUES (?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, now);
                    ps.setInt(2, totalAmount);
                    ps.setInt(3, receivedAmount);
                    ps.setInt(4, changeAmount);
                    ps.executeUpdate();

                    ResultSet keys = ps.getGeneratedKeys();
                    keys.next();
                    saleId = keys.getInt(1);
                }

                // 2. 売上明細の登録 ＆ レシピに基づく材料在庫の減算
                for (Map.Entry<Integer, Integer> entry : cartItems.entrySet()) {
                    int itemId = entry.getKey();
                    int qty = entry.getValue();
                    if (qty <= 0) continue;

                    try (PreparedStatement psDetail = conn.prepareStatement(
                            "INSERT INTO sales_detail (sale_id, item_id, quantity) VALUES (?, ?, ?)")) {
                        psDetail.setInt(1, saleId);
                        psDetail.setInt(2, itemId);
                        psDetail.setInt(3, qty);
                        psDetail.executeUpdate();
                    }

                    // レシピ表から必要材料を引いて在庫を減らす
                    try (PreparedStatement psRecipe = conn.prepareStatement(
                            "SELECT ing_id, required_qty FROM recipe WHERE item_id = ?")) {
                        psRecipe.setInt(1, itemId);
                        ResultSet rs = psRecipe.executeQuery();
                        while (rs.next()) {
                            int ingId = rs.getInt("ing_id");
                            int useQty = rs.getInt("required_qty") * qty;
                            try (PreparedStatement psUpdateStock = conn.prepareStatement(
                                    "UPDATE ingredients SET stock = MAX(0, stock - ?) WHERE ing_id = ?")) {
                                psUpdateStock.setInt(1, useQty);
                                psUpdateStock.setInt(2, ingId);
                                psUpdateStock.executeUpdate();
                            }
                        }
                    }
                }

                // 3. 所持紙幣・硬貨の更新（＋受取枚数 － 返却枚数）
                for (int denom : new int[]{10000, 5000, 1000, 500, 100, 50, 10}) {
                    int diff = receivedCash.getOrDefault(denom, 0) - returnCash.getOrDefault(denom, 0);
                    if (diff != 0) {
                        try (PreparedStatement psCash = conn.prepareStatement(
                                "UPDATE cash_drawer SET count = count + ? WHERE denomination = ?")) {
                            psCash.setInt(1, diff);
                            psCash.setInt(2, denom);
                            psCash.executeUpdate();
                        }
                    }
                }

                // すべてエラーなく終わったら確定（コミット）
                conn.commit();

            } catch (SQLException ex) {
                // 途中で1つでも失敗したらすべて元に戻す（ロールバック）
                conn.rollback();
                throw ex;
            }
        }
    }
}