package com.it1f26;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class DatabaseManager {

    private static final String DB_URL = "jdbc:sqlite:pos.db";

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(DB_URL);
    }

    /**
     * アプリ起動時に1回だけ呼ぶ：テーブル作成と、初回のみCSVからのデータ投入
     */
    public static void initializeDatabase() {
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS menu (
                    item_id INTEGER PRIMARY KEY,
                    name TEXT NOT NULL,
                    price INTEGER NOT NULL,
                    is_sold_out INTEGER NOT NULL DEFAULT 0
                )
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS ingredients (
                    ing_id INTEGER PRIMARY KEY,
                    name TEXT NOT NULL,
                    stock INTEGER NOT NULL
                )
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS recipe (
                    item_id INTEGER NOT NULL,
                    ing_id INTEGER NOT NULL,
                    required_qty INTEGER NOT NULL,
                    PRIMARY KEY (item_id, ing_id)
                )
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS cash_drawer (
                    denomination INTEGER PRIMARY KEY,
                    count INTEGER NOT NULL
                )
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sales_header (
                    sale_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sold_at TEXT NOT NULL,
                    total_amount INTEGER NOT NULL,
                    received_amount INTEGER NOT NULL,
                    change_amount INTEGER NOT NULL
                )
            """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS sales_detail (
                    detail_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    sale_id INTEGER NOT NULL,
                    item_id INTEGER NOT NULL,
                    quantity INTEGER NOT NULL
                )
            """);

            // 初回起動（メニューが0件）なら、init_dataフォルダのCSVを読み込んで投入する
            ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM menu");
            if (rs.next() && rs.getInt(1) == 0) {
                resetAndLoadFromCsv();
                System.out.println("初回起動：init_data のCSVから初期データを作成しました！");
            } else {
                System.out.println("既存のデータベースを読み込みました。");
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * 全テーブルのデータを消去し、init_data/ 内の4つのCSVファイルを読み込んで初期化する
     */
    public static void resetAndLoadFromCsv() throws SQLException, IOException {
        // 先にCSVファイルをすべて読み込んでおく（ファイルが無い場合はここでエラーになりDBは消えない）
        List<String> menuLines = readCsvDataLines("init_data/menu.csv");
        List<String> ingLines = readCsvDataLines("init_data/ingredients.csv");
        List<String> recipeLines = readCsvDataLines("init_data/recipe.csv");
        List<String> cashLines = readCsvDataLines("init_data/cash_drawer.csv");

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false); // トランザクション開始
            try (Statement stmt = conn.createStatement()) {

                // 1. 既存データを全削除し、売上IDの連番カウンターもリセットする
                stmt.execute("DELETE FROM sales_detail");
                stmt.execute("DELETE FROM sales_header");
                stmt.execute("DELETE FROM recipe");
                stmt.execute("DELETE FROM ingredients");
                stmt.execute("DELETE FROM menu");
                stmt.execute("DELETE FROM cash_drawer");
                stmt.execute("DELETE FROM sqlite_sequence");

                // 2. menu.csv の投入 (item_id, name, price)
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO menu (item_id, name, price, is_sold_out) VALUES (?, ?, ?, 0)")) {
                    for (String line : menuLines) {
                        String[] cols = line.split(",");
                        ps.setInt(1, Integer.parseInt(cols[0].trim()));
                        ps.setString(2, cols[1].trim());
                        ps.setInt(3, Integer.parseInt(cols[2].trim()));
                        ps.executeUpdate();
                    }
                }

                // 3. ingredients.csv の投入 (ing_id, name, stock)
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO ingredients (ing_id, name, stock) VALUES (?, ?, ?)")) {
                    for (String line : ingLines) {
                        String[] cols = line.split(",");
                        ps.setInt(1, Integer.parseInt(cols[0].trim()));
                        ps.setString(2, cols[1].trim());
                        ps.setInt(3, Integer.parseInt(cols[2].trim()));
                        ps.executeUpdate();
                    }
                }

                // 4. recipe.csv の投入 (item_id, ing_id, required_qty)
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO recipe (item_id, ing_id, required_qty) VALUES (?, ?, ?)")) {
                    for (String line : recipeLines) {
                        String[] cols = line.split(",");
                        ps.setInt(1, Integer.parseInt(cols[0].trim()));
                        ps.setInt(2, Integer.parseInt(cols[1].trim()));
                        ps.setInt(3, Integer.parseInt(cols[2].trim()));
                        ps.executeUpdate();
                    }
                }

                // 5. cash_drawer.csv の投入 (denomination, count)
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO cash_drawer (denomination, count) VALUES (?, ?)")) {
                    for (String line : cashLines) {
                        String[] cols = line.split(",");
                        ps.setInt(1, Integer.parseInt(cols[0].trim()));
                        ps.setInt(2, Integer.parseInt(cols[1].trim()));
                        ps.executeUpdate();
                    }
                }

                conn.commit(); // すべて成功したら確定
            } catch (Exception ex) {
                conn.rollback(); // 失敗したら元に戻す
                throw ex;
            }
        }
    }

    /**
     * CSVファイルを読み込み、1行目（ヘッダ）と空行を除いたデータ行リストを返す補助メソッド
     */
    private static List<String> readCsvDataLines(String filePath) throws IOException {
        List<String> allLines = Files.readAllLines(Path.of(filePath), StandardCharsets.UTF_8);
        List<String> dataLines = new ArrayList<>();
        for (int i = 1; i < allLines.size(); i++) { // i = 1 から始めることで1行目(見出し)をスキップ
            String line = allLines.get(i).trim();
            if (!line.isEmpty()) {
                dataLines.add(line);
            }
        }
        return dataLines;
    }

    public static class MenuItem {
        public final int itemId;
        public final String name;
        public final int price;
        public final boolean isSoldOut;
        public final boolean isLowStock;

        public MenuItem(int itemId, String name, int price, boolean isSoldOut, boolean isLowStock) {
            this.itemId = itemId;
            this.name = name;
            this.price = price;
            this.isSoldOut = isSoldOut;
            this.isLowStock = isLowStock;
        }
    }

    public static List<MenuItem> getMenuList() {
        List<MenuItem> list = new ArrayList<>();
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

    public static void completeSale(
            Map<Integer, Integer> cartItems,
            int totalAmount,
            int receivedAmount,
            int changeAmount,
            Map<Integer, Integer> receivedCash,
            Map<Integer, Integer> returnCash
    ) throws SQLException {

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);

            try {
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

                conn.commit();

            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }
    }
}