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
                CREATE TABLE IF NOT EXISTS config (
                    config_key TEXT PRIMARY KEY,
                    config_value INTEGER NOT NULL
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

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS exchange_log (
                    log_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    exchanged_at TEXT NOT NULL,
                    staff_name TEXT NOT NULL,
                    detail TEXT NOT NULL,
                    diff_amount INTEGER NOT NULL
                )
            """);

            ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM menu");
            if (rs.next() && rs.getInt(1) == 0) {
                resetAndLoadFromCsv();
                System.out.println("初回起動：init_data のCSVから初期データを作成しました！");
            } else {
                // 既存DBにconfigテーブルが空の場合だけconfig.csvを補填する
                ResultSet rsConf = stmt.executeQuery("SELECT COUNT(*) FROM config");
                if (rsConf.next() && rsConf.getInt(1) == 0) {
                    loadConfigOnly(conn);
                }
                System.out.println("既存のデータベースを読み込みました。");
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void loadConfigOnly(Connection conn) throws IOException, SQLException {
        List<String> configLines = readCsvDataLines("init_data/config.csv");
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO config (config_key, config_value) VALUES (?, ?)")) {
            for (String line : configLines) {
                String[] cols = line.split(",");
                ps.setString(1, cols[0].trim());
                ps.setInt(2, Integer.parseInt(cols[1].trim()));
                ps.executeUpdate();
            }
        }
    }

    /**
     * 全テーブルのデータを消去し、init_data/ 内の5つのCSVファイルを読み込んで初期化する
     */
    public static void resetAndLoadFromCsv() throws SQLException, IOException {
        List<String> menuLines = readCsvDataLines("init_data/menu.csv");
        List<String> ingLines = readCsvDataLines("init_data/ingredients.csv");
        List<String> recipeLines = readCsvDataLines("init_data/recipe.csv");
        List<String> cashLines = readCsvDataLines("init_data/cash_drawer.csv");
        List<String> configLines = readCsvDataLines("init_data/config.csv");

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (Statement stmt = conn.createStatement()) {

                stmt.execute("DELETE FROM sales_detail");
                stmt.execute("DELETE FROM sales_header");
                stmt.execute("DELETE FROM recipe");
                stmt.execute("DELETE FROM ingredients");
                stmt.execute("DELETE FROM menu");
                stmt.execute("DELETE FROM cash_drawer");
                stmt.execute("DELETE FROM config");
                stmt.execute("DELETE FROM sqlite_sequence");
                stmt.execute("DELETE FROM exchange_log");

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

                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO cash_drawer (denomination, count) VALUES (?, ?)")) {
                    for (String line : cashLines) {
                        String[] cols = line.split(",");
                        ps.setInt(1, Integer.parseInt(cols[0].trim()));
                        ps.setInt(2, Integer.parseInt(cols[1].trim()));
                        ps.executeUpdate();
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO config (config_key, config_value) VALUES (?, ?)")) {
                    for (String line : configLines) {
                        String[] cols = line.split(",");
                        ps.setString(1, cols[0].trim());
                        ps.setInt(2, Integer.parseInt(cols[1].trim()));
                        ps.executeUpdate();
                    }
                }

                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        }

        SheetSyncService.syncAsync("reset", null, null, 0, getMenuList(), getIngredientStocks());
    }

    /**
     * configテーブルから指定キーの整数値を取得する（見つからない場合は defaultValue を返す）
     */
    public static int getConfigInt(String key, int defaultValue) {
        String sql = "SELECT config_value FROM config WHERE config_key = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return rs.getInt("config_value");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return defaultValue;
    }

    private static List<String> readCsvDataLines(String filePath) throws IOException {
        List<String> allLines = Files.readAllLines(Path.of(filePath), StandardCharsets.UTF_8);
        List<String> dataLines = new ArrayList<>();
        for (int i = 1; i < allLines.size(); i++) {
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

    public static Map<String, Integer> getIngredientStocks() {
        Map<String, Integer> map = new LinkedHashMap<>();
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT name, stock FROM ingredients ORDER BY ing_id")) {
            while (rs.next()) {
                map.put(rs.getString("name"), rs.getInt("stock"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return map;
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

            SheetSyncService.syncAsync("sold_out", null, null, 0, getMenuList(), getIngredientStocks());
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

        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        Map<Integer, Integer> cartSnapshot = new LinkedHashMap<>(cartItems);

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);

            try {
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

                for (Map.Entry<Integer, Integer> entry : cartSnapshot.entrySet()) {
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

        SheetSyncService.syncAsync("sale", now, cartSnapshot, totalAmount, getMenuList(), getIngredientStocks());
    }
    /**
     * 管理画面用：材料データ1件分を表すクラス
     */
    public static class IngredientItem {
        public final int ingId;
        public final String name;
        public final int stock;

        public IngredientItem(int ingId, String name, int stock) {
            this.ingId = ingId;
            this.name = name;
            this.stock = stock;
        }
    }

    /**
     * 管理画面用：ID・名前・在庫数の材料一覧を取得する
     */
    public static List<IngredientItem> getIngredientList() {
        List<IngredientItem> list = new ArrayList<>();
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT ing_id, name, stock FROM ingredients ORDER BY ing_id")) {
            while (rs.next()) {
                list.add(new IngredientItem(
                    rs.getInt("ing_id"),
                    rs.getString("name"),
                    rs.getInt("stock")
                ));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    /**
     * 材料の在庫数を増減し、スプレッドシートへも連動する
     */
    public static void addIngredientStock(int ingId, int delta) {
        String sql = "UPDATE ingredients SET stock = MAX(0, stock + ?) WHERE ing_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, delta);
            ps.setInt(2, ingId);
            ps.executeUpdate();

            SheetSyncService.syncAsync("admin_update", null, null, 0, getMenuList(), getIngredientStocks());
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * 商品の「売り切れ」状態を解除し、スプレッドシートへも連動する
     */
    public static void cancelSoldOut(int itemId) {
        String sql = "UPDATE menu SET is_sold_out = 0 WHERE item_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, itemId);
            ps.executeUpdate();

            SheetSyncService.syncAsync("admin_update", null, null, 0, getMenuList(), getIngredientStocks());
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * レジ内現金の枚数を一括更新する（両替・枚数修正用）
     */
/**
     * レジ内現金の枚数を更新し、担当者名と変更差分を exchange_log に記録する
     */
    public static void updateCashDrawer(Map<Integer, Integer> newDrawer, String staffName) throws SQLException {
        Map<Integer, Integer> oldDrawer = getCashDrawer();

        // 変更があった金種だけを「1000円: 3→2枚」の形式で文字列化する
        List<String> changes = new ArrayList<>();
        int oldTotal = 0;
        int newTotal = 0;

        for (int denom : new int[]{10000, 5000, 1000, 500, 100, 50, 10}) {
            int oldCount = oldDrawer.getOrDefault(denom, 0);
            int newCount = Math.max(0, newDrawer.getOrDefault(denom, 0));
            oldTotal += denom * oldCount;
            newTotal += denom * newCount;

            if (oldCount != newCount) {
                changes.add(denom + "円: " + oldCount + "→" + newCount + "枚");
            }
        }

        if (changes.isEmpty()) {
            throw new SQLException("枚数が1枚も変更されていません。");
        }

        String detailText = String.join(", ", changes);
        int diffAmount = newTotal - oldTotal;
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                // 1. cash_drawer の枚数を更新
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE cash_drawer SET count = ? WHERE denomination = ?")) {
                    for (Map.Entry<Integer, Integer> entry : newDrawer.entrySet()) {
                        ps.setInt(1, Math.max(0, entry.getValue()));
                        ps.setInt(2, entry.getKey());
                        ps.executeUpdate();
                    }
                }

                // 2. exchange_log に担当者・変更内容を記録
                try (PreparedStatement psLog = conn.prepareStatement(
                        "INSERT INTO exchange_log (exchanged_at, staff_name, detail, diff_amount) VALUES (?, ?, ?, ?)")) {
                    psLog.setString(1, now);
                    psLog.setString(2, staffName);
                    psLog.setString(3, detailText);
                    psLog.setInt(4, diffAmount);
                    psLog.executeUpdate();
                }

                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }

        // 3. スプレッドシートにも両替記録を送信
        SheetSyncService.syncExchangeAsync(now, staffName, detailText, diffAmount);
    }

    /**
     * 直近の両替履歴を新しい順で取得する（最大20件）
     */
    public static List<String> getExchangeLogs() {
        List<String> logs = new ArrayList<>();
        String sql = "SELECT exchanged_at, staff_name, detail, diff_amount FROM exchange_log ORDER BY log_id DESC LIMIT 20";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                int diff = rs.getInt("diff_amount");
                String diffStr = (diff > 0 ? "+" : "") + diff + "円";
                logs.add("[" + rs.getString("exchanged_at") + "] "
                        + rs.getString("staff_name") + " ： "
                        + rs.getString("detail") + "（差額: " + diffStr + "）");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return logs;
    }
}