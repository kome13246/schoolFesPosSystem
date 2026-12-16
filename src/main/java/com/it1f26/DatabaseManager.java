package com.it1f26;

import java.io.BufferedReader;
import java.io.IOException;
import java.net.URISyntaxException;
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
import java.util.UUID;

public class DatabaseManager {

    private static final String DB_FILENAME = "pos.db";
    private static final Path APP_DIR = findApplicationDirectory();
    private static final Path PROJECT_DIR = findMavenProjectDirectory();
    private static final Path DB_PATH = findDatabasePath();
    private static final Path INIT_DIR = findInitDirectory();
    private static final int[] DENOMINATIONS = { 10000, 5000, 1000, 500, 100, 50, 10 };
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter ID_DT_FMT = DateTimeFormatter.ofPattern("MMdd-HHmmss");

    public static void initializeDatabase() {
        try {
            initTables();
            // 初回起動時（menuテーブルが空のとき）はCSVから自動初期化する
            if (getMenuList().isEmpty()) {
                resetAndLoadFromCsv();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // =========================================================================
    // データモデルクラス
    // =========================================================================

    public static class MenuItem {
        public int itemId;
        public String name;
        public int price;
        public boolean isSoldOut;
        public boolean isLowStock;

        public MenuItem(int itemId, String name, int price, boolean isSoldOut, boolean isLowStock) {
            this.itemId = itemId;
            this.name = name;
            this.price = price;
            this.isSoldOut = isSoldOut;
            this.isLowStock = isLowStock;
        }
    }

    public static class IngredientItem {
        public int ingId;
        public String name;
        public int stock;
        public int lowStockThreshold;

        public IngredientItem(int ingId, String name, int stock, int lowStockThreshold) {
            this.ingId = ingId;
            this.name = name;
            this.stock = stock;
            this.lowStockThreshold = lowStockThreshold;
        }
    }

    public static class StaffMember {
        public String staffId;
        public String name;

        public StaffMember(String staffId, String name) {
            this.staffId = staffId;
            this.name = name;
        }

        @Override
        public String toString() {
            return staffId + " : " + name;
        }
    }

    public static class SyncQueueItem {
        public final long queueId;
        public final String payloadJson;

        public SyncQueueItem(long queueId, String payloadJson) {
            this.queueId = queueId;
            this.payloadJson = payloadJson;
        }
    }

    private static class CashTxResult {
        final String txId;
        final List<Object> gasRow;

        CashTxResult(String txId, List<Object> gasRow) {
            this.txId = txId;
            this.gasRow = gasRow;
        }
    }

    // =========================================================================
    // 接続・ID生成・テーブル初期化
    // =========================================================================

    private static Path findApplicationDirectory() {
        try {
            Path location = Path.of(DatabaseManager.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
            return Files.isDirectory(location) ? location : location.getParent();
        } catch (URISyntaxException e) {
            return Path.of("").toAbsolutePath();
        }
    }

    private static Path findMavenProjectDirectory() {
        Path buildDirectory = APP_DIR;
        if (buildDirectory.endsWith("target/classes")) {
            buildDirectory = buildDirectory.getParent();
        }
        if (buildDirectory.endsWith("target")) {
            Path parent = buildDirectory.getParent();
            if (Files.isRegularFile(parent.resolve("pom.xml"))) {
                return parent;
            }
        }
        return APP_DIR;
    }

    private static Path findInitDirectory() {
        Path workingDirectory = Path.of("init_data").toAbsolutePath();
        if (Files.isDirectory(workingDirectory)) {
            return workingDirectory;
        }
        Path applicationDirectory = APP_DIR.resolve("init_data");
        return Files.isDirectory(applicationDirectory) ? applicationDirectory : PROJECT_DIR.resolve("init_data");
    }

    private static Path findDatabasePath() {
        Path workingDatabase = Path.of(DB_FILENAME).toAbsolutePath();
        if (Files.isRegularFile(workingDatabase)) {
            return workingDatabase;
        }
        Path applicationDatabase = APP_DIR.resolve(DB_FILENAME);
        if (Files.isRegularFile(applicationDatabase)) {
            return applicationDatabase;
        }
        Path projectDatabase = PROJECT_DIR.resolve(DB_FILENAME);
        if (Files.isRegularFile(projectDatabase)) {
            return projectDatabase;
        }

        String localAppData = System.getenv("LOCALAPPDATA");
        Path dataDirectory = localAppData != null && !localAppData.isBlank()
                ? Path.of(localAppData, "schoolFesPosSystem")
                : Path.of(System.getProperty("user.home"), ".schoolFesPosSystem");
        return dataDirectory.toAbsolutePath().resolve(DB_FILENAME);
    }

    public static Path getDataDirectory() {
        Path parent = DB_PATH.getParent();
        return parent != null ? parent : Path.of("").toAbsolutePath();
    }

    public static Connection getConnection() throws SQLException {
        try {
            Files.createDirectories(DB_PATH.getParent());
        } catch (IOException e) {
            throw new SQLException("データベースの保存先を開けません: " + DB_PATH.getParent(), e);
        }
        Connection conn = DriverManager.getConnection("jdbc:sqlite:" + DB_PATH);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA busy_timeout = 5000;");
        }
        return conn;
    }

    /**
     * PC間で重複しない一意IDを生成する（例: TX-1211-114500-a1b2）
     */
    public static String generateId(String prefix) {
        String timePart = LocalDateTime.now().format(ID_DT_FMT);
        String randPart = UUID.randomUUID().toString().substring(0, 4);
        return prefix + "-" + timePart + "-" + randPart;
    }

    public static String nowString() {
        return LocalDateTime.now().format(DT_FMT);
    }

    /**
     * 全テーブルを作成する（存在しない場合のみ）
     */
    public static void initTables() throws SQLException {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            // 1. 設定マスタ
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS config (
                            key TEXT PRIMARY KEY,
                            value TEXT NOT NULL
                        )
                    """);

            // 2. レジ係マスタ
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS staff (
                            staff_id TEXT PRIMARY KEY,
                            name TEXT NOT NULL
                        )
                    """);

            // 3. 商品・材料マスタ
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
                            stock INTEGER NOT NULL DEFAULT 0,
                            low_stock_threshold INTEGER NOT NULL DEFAULT 5
                        )
                    """);

            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS menu_ingredients (
                            item_id INTEGER NOT NULL,
                            ing_id INTEGER NOT NULL,
                            required_qty INTEGER NOT NULL DEFAULT 1,
                            PRIMARY KEY (item_id, ing_id)
                        )
                    """);

            // 4. 初期準備金 ＆ 現在のレジ内金種残高
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS initial_cash_drawer (
                            denomination INTEGER PRIMARY KEY,
                            count INTEGER NOT NULL DEFAULT 0
                        )
                    """);

            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS cash_drawer (
                            denomination INTEGER PRIMARY KEY,
                            count INTEGER NOT NULL DEFAULT 0
                        )
                    """);

            // 5. 金銭受払ログ（現金移動のマスター）
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS cash_transactions (
                            tx_id TEXT PRIMARY KEY,
                            created_at TEXT NOT NULL,
                            tx_type TEXT NOT NULL,
                            c10000 INTEGER NOT NULL DEFAULT 0,
                            c5000 INTEGER NOT NULL DEFAULT 0,
                            c1000 INTEGER NOT NULL DEFAULT 0,
                            c500 INTEGER NOT NULL DEFAULT 0,
                            c100 INTEGER NOT NULL DEFAULT 0,
                            c50 INTEGER NOT NULL DEFAULT 0,
                            c10 INTEGER NOT NULL DEFAULT 0,
                            total_amount INTEGER NOT NULL DEFAULT 0
                        )
                    """);

            // 6. 売上ログ ＆ 売上明細
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS sales (
                            sale_id TEXT PRIMARY KEY,
                            created_at TEXT NOT NULL,
                            total_amount INTEGER NOT NULL,
                            received_tx_id TEXT,
                            change_tx_id TEXT,
                            staff_id TEXT NOT NULL
                        )
                    """);

            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS sale_items (
                            sale_id TEXT NOT NULL,
                            item_id INTEGER NOT NULL,
                            quantity INTEGER NOT NULL,
                            subtotal INTEGER NOT NULL,
                            PRIMARY KEY (sale_id, item_id)
                        )
                    """);

            // 7. 両替ログ
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS exchange_log (
                            exchange_id TEXT PRIMARY KEY,
                            created_at TEXT NOT NULL,
                            in_tx_id TEXT,
                            out_tx_id TEXT,
                            diff_amount INTEGER NOT NULL DEFAULT 0,
                            staff_id TEXT NOT NULL
                        )
                    """);

            // 8. 経費・在庫補充ログ
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS expense_log (
                            expense_id TEXT PRIMARY KEY,
                            created_at TEXT NOT NULL,
                            ing_id INTEGER NOT NULL,
                            ing_name TEXT NOT NULL,
                            added_qty INTEGER NOT NULL,
                            cost_amount INTEGER NOT NULL DEFAULT 0,
                            staff_id TEXT NOT NULL
                        )
                    """);

            // 9. シフト交代・レジ点検ログ
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS shift_check_log (
                            check_id TEXT PRIMARY KEY,
                            created_at TEXT NOT NULL,
                            old_staff_id TEXT NOT NULL,
                            new_staff_id TEXT NOT NULL,
                            expected_total INTEGER NOT NULL,
                            actual_total INTEGER NOT NULL,
                            diff_amount INTEGER NOT NULL,
                            note TEXT
                        )
                    """);

            // 10. 初期化実行ログ（初期化時もクリア対象外）
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS init_log (
                            init_id TEXT PRIMARY KEY,
                            created_at TEXT NOT NULL,
                            staff_name TEXT NOT NULL
                        )
                    """);

            // 11. オフライン・通信失敗時の未送信キュー
            stmt.execute("""
                        CREATE TABLE IF NOT EXISTS sync_queue (
                            queue_id INTEGER PRIMARY KEY AUTOINCREMENT,
                            created_at TEXT NOT NULL,
                            payload_json TEXT NOT NULL,
                            retry_count INTEGER NOT NULL DEFAULT 0
                        )
                    """);
        }
    }

    // =========================================================================
    // 未送信キュー（sync_queue）操作
    // =========================================================================

    public static void enqueueSyncPayload(String payloadJson) {
        String sql = "INSERT INTO sync_queue(created_at, payload_json, retry_count) VALUES(?, ?, 0)";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, nowString());
            ps.setString(2, payloadJson);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("未送信キュー保存エラー: " + e.getMessage());
        }
    }

    public static List<SyncQueueItem> getPendingSyncQueue() {
        List<SyncQueueItem> list = new ArrayList<>();
        String sql = "SELECT queue_id, payload_json FROM sync_queue ORDER BY queue_id ASC";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new SyncQueueItem(rs.getLong("queue_id"), rs.getString("payload_json")));
            }
        } catch (SQLException e) {
            System.err.println("未送信キュー取得エラー: " + e.getMessage());
        }
        return list;
    }

    public static void deleteSyncQueueItem(long queueId) {
        String sql = "DELETE FROM sync_queue WHERE queue_id = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, queueId);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("未送信キュー削除エラー: " + e.getMessage());
        }
    }

    public static void incrementSyncRetry(long queueId) {
        String sql = "UPDATE sync_queue SET retry_count = retry_count + 1 WHERE queue_id = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, queueId);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("未送信キューリトライ更新エラー: " + e.getMessage());
        }
    }

    public static void clearSyncQueue() {
        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            stmt.execute("DELETE FROM sync_queue");
        } catch (SQLException e) {
            System.err.println("未送信キュー全削除エラー: " + e.getMessage());
        }
    }

    public static int getPendingSyncCount() {
        String sql = "SELECT COUNT(*) AS cnt FROM sync_queue";
        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next()) {
                return rs.getInt("cnt");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    // =========================================================================
    // CSVからの初期化（全テーブルリセット＆再読み込み）
    // =========================================================================

    public static void resetAndLoadFromCsv() throws Exception {
        initTables();
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (Statement stmt = conn.createStatement()) {
                // 全テーブルをクリア
                stmt.execute("DELETE FROM config");
                stmt.execute("DELETE FROM staff");
                stmt.execute("DELETE FROM menu");
                stmt.execute("DELETE FROM ingredients");
                stmt.execute("DELETE FROM menu_ingredients");
                stmt.execute("DELETE FROM initial_cash_drawer");
                stmt.execute("DELETE FROM cash_drawer");
                stmt.execute("DELETE FROM cash_transactions");
                stmt.execute("DELETE FROM sales");
                stmt.execute("DELETE FROM sale_items");
                stmt.execute("DELETE FROM exchange_log");
                stmt.execute("DELETE FROM expense_log");
                stmt.execute("DELETE FROM shift_check_log");
                stmt.execute("DELETE FROM sync_queue");

                // 1. config.csv
                for (String[] row : readCsv("config.csv")) {
                    if (row.length >= 2) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO config(key, value) VALUES(?, ?)")) {
                            ps.setString(1, row[0].trim());
                            ps.setString(2, row[1].trim());
                            ps.executeUpdate();
                        }
                    }
                }

                // 2. staff.csv（省略可）
                for (String[] row : readCsv("staff.csv")) {
                    if (row.length >= 2) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO staff(staff_id, name) VALUES(?, ?)")) {
                            ps.setString(1, row[0].trim());
                            ps.setString(2, row[1].trim());
                            ps.executeUpdate();
                        }
                    }
                }

                // 3. menu.csv
                for (String[] row : readCsv("menu.csv")) {
                    if (row.length >= 3) {
                        int soldOut = (row.length >= 4) ? Integer.parseInt(row[3].trim()) : 0;
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO menu(item_id, name, price, is_sold_out) VALUES(?, ?, ?, ?)")) {
                            ps.setInt(1, Integer.parseInt(row[0].trim()));
                            ps.setString(2, row[1].trim());
                            ps.setInt(3, Integer.parseInt(row[2].trim()));
                            ps.setInt(4, soldOut);
                            ps.executeUpdate();
                        }
                    }
                }

                // 4. ingredients.csv
                for (String[] row : readCsv("ingredients.csv")) {
                    if (row.length >= 3) {
                        int threshold = (row.length >= 4) ? Integer.parseInt(row[3].trim()) : 5;
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO ingredients(ing_id, name, stock, low_stock_threshold) VALUES(?, ?, ?, ?)")) {
                            ps.setInt(1, Integer.parseInt(row[0].trim()));
                            ps.setString(2, row[1].trim());
                            ps.setInt(3, Integer.parseInt(row[2].trim()));
                            ps.setInt(4, threshold);
                            ps.executeUpdate();
                        }
                    }
                }

                // 5. 商品と材料の対応（既存の menu_ingredients.csv を優先）
                String recipeFile = Files.exists(INIT_DIR.resolve("menu_ingredients.csv"))
                        ? "menu_ingredients.csv" : "recipe.csv";
                for (String[] row : readCsv(recipeFile)) {
                    if (row.length >= 3) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT INTO menu_ingredients(item_id, ing_id, required_qty) VALUES(?, ?, ?)")) {
                            ps.setInt(1, Integer.parseInt(row[0].trim()));
                            ps.setInt(2, Integer.parseInt(row[1].trim()));
                            ps.setInt(3, Integer.parseInt(row[2].trim()));
                            ps.executeUpdate();
                        }
                    }
                }

                // 6. cash_drawer.csv（初期準備金と現在残高の両方にセット）
                Map<Integer, Integer> initCash = new LinkedHashMap<>();
                for (int d : DENOMINATIONS)
                    initCash.put(d, 0);

                for (String[] row : readCsv("cash_drawer.csv")) {
                    if (row.length >= 2) {
                        int denom = Integer.parseInt(row[0].trim());
                        int count = Integer.parseInt(row[1].trim());
                        initCash.put(denom, count);
                    }
                }

                for (Map.Entry<Integer, Integer> entry : initCash.entrySet()) {
                    try (PreparedStatement ps1 = conn.prepareStatement(
                            "INSERT INTO initial_cash_drawer(denomination, count) VALUES(?, ?)");
                            PreparedStatement ps2 = conn.prepareStatement(
                                    "INSERT INTO cash_drawer(denomination, count) VALUES(?, ?)")) {
                        ps1.setInt(1, entry.getKey());
                        ps1.setInt(2, entry.getValue());
                        ps1.executeUpdate();

                        ps2.setInt(1, entry.getKey());
                        ps2.setInt(2, entry.getValue());
                        ps2.executeUpdate();
                    }
                }

                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        }
    }

    private static List<String[]> readCsv(String fileName) throws IOException {
        List<String[]> rows = new ArrayList<>();
        Path file = INIT_DIR.resolve(fileName);
        if (Files.notExists(file))
            return rows;

        try (BufferedReader br = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            boolean isFirst = true;
            while ((line = br.readLine()) != null) {
                // UTF-8 BOM除去
                line = line.replace("\uFEFF", "").trim();
                if (line.isEmpty())
                    continue;
                if (isFirst) {
                    isFirst = false; // ヘッダー行をスキップ
                    continue;
                }
                rows.add(line.split(",", -1));
            }
        }
        return rows;
    }

    // =========================================================================
    // 設定・レジ係マスタ取得
    // =========================================================================

    public static int getConfigInt(String key, int defaultValue) {
        String val = getConfigString(key, null);
        if (val == null)
            return defaultValue;
        try {
            return Integer.parseInt(val.trim());
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static String getConfigString(String key, String defaultValue) {
        String sql = "SELECT value FROM config WHERE key = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next())
                    return rs.getString("value");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return defaultValue;
    }

    public static List<StaffMember> getStaffList() {
        List<StaffMember> list = new ArrayList<>();
        String sql = "SELECT staff_id, name FROM staff ORDER BY staff_id";
        try {
            initTables();
            try (Connection conn = getConnection();
                    Statement stmt = conn.createStatement();
                    ResultSet rs = stmt.executeQuery(sql)) {
                while (rs.next()) {
                    list.add(new StaffMember(rs.getString("staff_id"), rs.getString("name")));
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public static String getStaffNameById(String staffId) {
        if (staffId == null || staffId.isEmpty())
            return "未選択";
        String sql = "SELECT name FROM staff WHERE staff_id = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, staffId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next())
                    return rs.getString("name");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return staffId;
    }

    /**
     * 名前からスタッフを検索し、未登録であればUUID付きIDを自動採番してDBに登録する
     */
    public static StaffMember findOrCreateStaff(String rawName) throws SQLException {
        String cleaned = rawName.trim().replace(" ", " ");
        String normalizedKey = cleaned.replace(" ", "");

        String selectSql = "SELECT staff_id, name FROM staff WHERE REPLACE(REPLACE(name, ' ', ''), ' ', '') = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(selectSql)) {
            ps.setString(1, normalizedKey);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new StaffMember(rs.getString("staff_id"), rs.getString("name"));
                }
            }
        }

        String newStaffId = generateId("ST");
        String insertSql = "INSERT INTO staff(staff_id, name) VALUES(?, ?)";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(insertSql)) {
            ps.setString(1, newStaffId);
            ps.setString(2, cleaned);
            ps.executeUpdate();
            GasSyncManager.appendRowsAsync("staff", List.of(List.of(newStaffId, cleaned)));
        }
        return new StaffMember(newStaffId, cleaned);
    }

    public static void addIngredientStock(int ingId, int delta, String staffId) {
        try {
            addIngredientStockWithExpense(ingId, delta, 0, staffId);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    // =========================================================================
    // 金銭受払ログ ＆ 残高復元（PC間同期のコアロジック）
    // =========================================================================

    private static CashTxResult insertCashTransaction(
            Connection conn,
            String createdAt,
            String txType,
            Map<Integer, Integer> deltaMap) throws SQLException {

        String txId = generateId("TX");
        int c10000 = deltaMap.getOrDefault(10000, 0);
        int c5000 = deltaMap.getOrDefault(5000, 0);
        int c1000 = deltaMap.getOrDefault(1000, 0);
        int c500 = deltaMap.getOrDefault(500, 0);
        int c100 = deltaMap.getOrDefault(100, 0);
        int c50 = deltaMap.getOrDefault(50, 0);
        int c10 = deltaMap.getOrDefault(10, 0);

        int total = 10000 * c10000 + 5000 * c5000 + 1000 * c1000
                + 500 * c500 + 100 * c100 + 50 * c50 + 10 * c10;

        String sql = """
                    INSERT INTO cash_transactions
                    (tx_id, created_at, tx_type, c10000, c5000, c1000, c500, c100, c50, c10, total_amount)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, txId);
            ps.setString(2, createdAt);
            ps.setString(3, txType);
            ps.setInt(4, c10000);
            ps.setInt(5, c5000);
            ps.setInt(6, c1000);
            ps.setInt(7, c500);
            ps.setInt(8, c100);
            ps.setInt(9, c50);
            ps.setInt(10, c10);
            ps.setInt(11, total);
            ps.executeUpdate();
        }

        List<Object> gasRow = List.of(
                txId, createdAt, txType,
                c10000, c5000, c1000, c500, c100, c50, c10, total);

        return new CashTxResult(txId, gasRow);
    }

    /**
     * 「初期準備金 ＋ 全金銭受払ログの合計」から現在のレジ内金種枚数（cash_drawer）を完全に再計算・復元する
     */
    public static void recalculateCashDrawerFromLogs() throws SQLException {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                Map<Integer, Integer> restored = new LinkedHashMap<>();
                for (int d : DENOMINATIONS)
                    restored.put(d, 0);

                try (Statement stmt = conn.createStatement();
                        ResultSet rs = stmt.executeQuery("SELECT denomination, count FROM initial_cash_drawer")) {
                    while (rs.next()) {
                        restored.put(rs.getInt("denomination"), rs.getInt("count"));
                    }
                }

                String sumSql = """
                            SELECT
                                COALESCE(SUM(c10000), 0) AS s10000,
                                COALESCE(SUM(c5000), 0)  AS s5000,
                                COALESCE(SUM(c1000), 0)  AS s1000,
                                COALESCE(SUM(c500), 0)   AS s500,
                                COALESCE(SUM(c100), 0)   AS s100,
                                COALESCE(SUM(c50), 0)    AS s50,
                                COALESCE(SUM(c10), 0)    AS s10
                            FROM cash_transactions
                        """;
                try (Statement stmt = conn.createStatement();
                        ResultSet rs = stmt.executeQuery(sumSql)) {
                    if (rs.next()) {
                        restored.put(10000, restored.get(10000) + rs.getInt("s10000"));
                        restored.put(5000, restored.get(5000) + rs.getInt("s5000"));
                        restored.put(1000, restored.get(1000) + rs.getInt("s1000"));
                        restored.put(500, restored.get(500) + rs.getInt("s500"));
                        restored.put(100, restored.get(100) + rs.getInt("s100"));
                        restored.put(50, restored.get(50) + rs.getInt("s50"));
                        restored.put(10, restored.get(10) + rs.getInt("s10"));
                    }
                }

                for (Map.Entry<Integer, Integer> entry : restored.entrySet()) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT OR REPLACE INTO cash_drawer(denomination, count) VALUES(?, ?)")) {
                        ps.setInt(1, entry.getKey());
                        ps.setInt(2, entry.getValue());
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }
    }

    /**
     * 「初期在庫 － 売上消費 ＋ 補充数量」から現在の材料在庫（ingredients.stock）を再計算・復元する
     */
    public static void recalculateIngredientsFromLogs() throws SQLException {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                String consumeSql = """
                            SELECT mi.ing_id, COALESCE(SUM(si.quantity * mi.required_qty), 0) AS used
                            FROM sale_items si
                            JOIN menu_ingredients mi ON si.item_id = mi.item_id
                            GROUP BY mi.ing_id
                        """;
                try (Statement stmt = conn.createStatement();
                        ResultSet rs = stmt.executeQuery(consumeSql)) {
                    while (rs.next()) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE ingredients SET stock = MAX(0, stock - ?) WHERE ing_id = ?")) {
                            ps.setInt(1, rs.getInt("used"));
                            ps.setInt(2, rs.getInt("ing_id"));
                            ps.executeUpdate();
                        }
                    }
                }

                String addSql = """
                            SELECT ing_id, COALESCE(SUM(added_qty), 0) AS added
                            FROM expense_log
                            GROUP BY ing_id
                        """;
                try (Statement stmt = conn.createStatement();
                        ResultSet rs = stmt.executeQuery(addSql)) {
                    while (rs.next()) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE ingredients SET stock = MAX(0, stock + ?) WHERE ing_id = ?")) {
                            ps.setInt(1, rs.getInt("added"));
                            ps.setInt(2, rs.getInt("ing_id"));
                            ps.executeUpdate();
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

    /**
     * GASから取得した全13シートのデータをローカルDBへ上書き反映し、現金残高と材料在庫を復元する
     */
    public static void applySyncedData(Map<String, List<List<String>>> sheets) throws SQLException {
        initTables();
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (Statement stmt = conn.createStatement()) {
                String[] tables = {
                        "config", "staff", "menu", "ingredients", "menu_ingredients",
                        "initial_cash_drawer", "cash_transactions", "sales", "sale_items",
                        "exchange_log", "expense_log", "shift_check_log", "init_log"
                };
                for (String t : tables) {
                    stmt.execute("DELETE FROM " + t);
                }

                for (List<String> r : sheets.getOrDefault("config", List.of())) {
                    if (r.size() >= 2)
                        execInsert(conn, "INSERT INTO config VALUES(?,?)", r.get(0), r.get(1));
                }
                for (List<String> r : sheets.getOrDefault("staff", List.of())) {
                    if (r.size() >= 2)
                        execInsert(conn, "INSERT INTO staff VALUES(?,?)", r.get(0), r.get(1));
                }
                for (List<String> r : sheets.getOrDefault("menu", List.of())) {
                    if (r.size() >= 4)
                        execInsert(conn, "INSERT INTO menu VALUES(?,?,?,?)",
                                parseIntSafe(r.get(0)), r.get(1), parseIntSafe(r.get(2)), parseIntSafe(r.get(3)));
                }
                for (List<String> r : sheets.getOrDefault("ingredients", List.of())) {
                    if (r.size() >= 4)
                        execInsert(conn, "INSERT INTO ingredients VALUES(?,?,?,?)",
                                parseIntSafe(r.get(0)), r.get(1), parseIntSafe(r.get(2)), parseIntSafe(r.get(3)));
                }
                for (List<String> r : sheets.getOrDefault("menu_ingredients", List.of())) {
                    if (r.size() >= 3)
                        execInsert(conn, "INSERT INTO menu_ingredients VALUES(?,?,?)",
                                parseIntSafe(r.get(0)), parseIntSafe(r.get(1)), parseIntSafe(r.get(2)));
                }
                for (List<String> r : sheets.getOrDefault("initial_cash_drawer", List.of())) {
                    if (r.size() >= 2)
                        execInsert(conn, "INSERT INTO initial_cash_drawer VALUES(?,?)",
                                parseIntSafe(r.get(0)), parseIntSafe(r.get(1)));
                }
                for (List<String> r : sheets.getOrDefault("cash_transactions", List.of())) {
                    if (r.size() >= 11)
                        execInsert(conn, "INSERT INTO cash_transactions VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                                r.get(0), r.get(1), r.get(2),
                                parseIntSafe(r.get(3)), parseIntSafe(r.get(4)), parseIntSafe(r.get(5)),
                                parseIntSafe(r.get(6)), parseIntSafe(r.get(7)), parseIntSafe(r.get(8)),
                                parseIntSafe(r.get(9)), parseIntSafe(r.get(10)));
                }
                for (List<String> r : sheets.getOrDefault("sales", List.of())) {
                    if (r.size() >= 6)
                        execInsert(conn, "INSERT INTO sales VALUES(?,?,?,?,?,?)",
                                r.get(0), r.get(1), parseIntSafe(r.get(2)), r.get(3), r.get(4), r.get(5));
                }
                for (List<String> r : sheets.getOrDefault("sale_items", List.of())) {
                    if (r.size() >= 4)
                        execInsert(conn, "INSERT INTO sale_items VALUES(?,?,?,?)",
                                r.get(0), parseIntSafe(r.get(1)), parseIntSafe(r.get(2)), parseIntSafe(r.get(3)));
                }
                for (List<String> r : sheets.getOrDefault("exchange_log", List.of())) {
                    if (r.size() >= 6)
                        execInsert(conn, "INSERT INTO exchange_log VALUES(?,?,?,?,?,?)",
                                r.get(0), r.get(1), r.get(2), r.get(3), parseIntSafe(r.get(4)), r.get(5));
                }
                for (List<String> r : sheets.getOrDefault("expense_log", List.of())) {
                    if (r.size() >= 7)
                        execInsert(conn, "INSERT INTO expense_log VALUES(?,?,?,?,?,?,?)",
                                r.get(0), r.get(1), parseIntSafe(r.get(2)), r.get(3),
                                parseIntSafe(r.get(4)), parseIntSafe(r.get(5)), r.get(6));
                }
                for (List<String> r : sheets.getOrDefault("shift_check_log", List.of())) {
                    if (r.size() >= 8)
                        execInsert(conn, "INSERT INTO shift_check_log VALUES(?,?,?,?,?,?,?,?)",
                                r.get(0), r.get(1), r.get(2), r.get(3),
                                parseIntSafe(r.get(4)), parseIntSafe(r.get(5)), parseIntSafe(r.get(6)), r.get(7));
                }
                for (List<String> r : sheets.getOrDefault("init_log", List.of())) {
                    if (r.size() >= 3)
                        execInsert(conn, "INSERT INTO init_log VALUES(?,?,?)",
                                r.get(0), r.get(1), r.get(2));
                }

                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }
        recalculateCashDrawerFromLogs();
        recalculateIngredientsFromLogs();
    }

    private static void execInsert(Connection conn, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            ps.executeUpdate();
        }
    }

    private static int parseIntSafe(String s) {
        if (s == null || s.trim().isEmpty())
            return 0;
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public static Map<Integer, Integer> getCashDrawer() {
        Map<Integer, Integer> map = new LinkedHashMap<>();
        for (int d : DENOMINATIONS)
            map.put(d, 0);

        String sql = "SELECT denomination, count FROM cash_drawer ORDER BY denomination DESC";
        try (Connection conn = getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                map.put(rs.getInt("denomination"), rs.getInt("count"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return map;
    }

    // =========================================================================
    // 会計処理（金銭受払ログ ＋ 売上ログ ＋ 在庫減算）
    // =========================================================================

    public static void completeSale(
            Map<Integer, Integer> cart,
            int totalAmount,
            int receivedTotal,
            int changeAmount,
            Map<Integer, Integer> receivedCash,
            Map<Integer, Integer> returnMap) throws SQLException {
        completeSale(cart, totalAmount, receivedTotal, changeAmount, receivedCash, returnMap, "S00", false);
    }

    /**
     * 受取ID・お釣りID・係IDを紐づけて売上を確定し、1リクエストにまとめてGASへ送信する（現金用）
     */
    public static void completeSale(
            Map<Integer, Integer> cart,
            int totalAmount,
            int receivedTotal,
            int changeAmount,
            Map<Integer, Integer> receivedCash,
            Map<Integer, Integer> returnMap,
            String staffId) throws SQLException {
        completeSale(cart, totalAmount, receivedTotal, changeAmount, receivedCash, returnMap, staffId, false);
    }

    /**
     * キャッシュレス決済用（係ID省略版）
     */
    public static void completeCashlessSale(
            Map<Integer, Integer> cart,
            int totalAmount) throws SQLException {
        completeSale(cart, totalAmount, 0, 0, null, null, "S00", true);
    }

    /**
     * キャッシュレス決済用（金銭受払・レジ内現金を更新せず、売上と在庫のみ確定する）
     */
    public static void completeCashlessSale(
            Map<Integer, Integer> cart,
            int totalAmount,
            String staffId) throws SQLException {
        completeSale(cart, totalAmount, 0, 0, null, null, staffId, true, null);
    }

    /**
     * キャッシュレス決済用（Square等の外部取引IDを記録可能）
     */
    public static void completeCashlessSale(
            Map<Integer, Integer> cart,
            int totalAmount,
            String staffId,
            String externalTxId) throws SQLException {
        completeSale(cart, totalAmount, 0, 0, null, null, staffId, true, externalTxId);
    }

    /**
     * 売上確定の共通本体（isCashless=true の場合は現金関連の処理をスキップ）
     */
    public static void completeSale(
            Map<Integer, Integer> cart,
            int totalAmount,
            int receivedTotal,
            int changeAmount,
            Map<Integer, Integer> receivedCash,
            Map<Integer, Integer> returnMap,
            String staffId,
            boolean isCashless) throws SQLException {
        completeSale(cart, totalAmount, receivedTotal, changeAmount, receivedCash, returnMap, staffId, isCashless, null);
    }

    public static void completeSale(
            Map<Integer, Integer> cart,
            int totalAmount,
            int receivedTotal,
            int changeAmount,
            Map<Integer, Integer> receivedCash,
            Map<Integer, Integer> returnMap,
            String staffId,
            boolean isCashless,
            String externalTxId) throws SQLException {

        String now = nowString();
        String saleId = generateId("SL");
        String safeStaffId = (staffId == null || staffId.isEmpty()) ? "S00" : staffId;

        String receivedTxId;
        String changeTxId = null;
        List<List<Object>> cashTxRows = new ArrayList<>();
        List<List<Object>> saleItemRows = new ArrayList<>();

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                if (!isCashless) {
                    // 1. 受取金を「金銭受払ログ」に登録（プラス値）
                    CashTxResult receivedTx = insertCashTransaction(conn, now, "売上受取", receivedCash);
                    receivedTxId = receivedTx.txId;
                    cashTxRows.add(receivedTx.gasRow);

                    // 2. お釣りがある場合はマイナス値に変換して「金銭受払ログ」に登録
                    if (changeAmount > 0 && returnMap != null) {
                        Map<Integer, Integer> negativeReturn = new LinkedHashMap<>();
                        for (int d : DENOMINATIONS) {
                            negativeReturn.put(d, -Math.abs(returnMap.getOrDefault(d, 0)));
                        }
                        CashTxResult changeTx = insertCashTransaction(conn, now, "お釣り", negativeReturn);
                        changeTxId = changeTx.txId;
                        cashTxRows.add(changeTx.gasRow);
                    }
                } else {
                    String trimmedTx = externalTxId == null ? "" : externalTxId.trim();
                    receivedTxId = trimmedTx.isEmpty() ? "CASHLESS" : "CASHLESS:" + trimmedTx;
                    changeTxId = "CASHLESS";
                }

                // 3. 売上ログ（sales）に登録
                String saleSql = """
                            INSERT INTO sales(sale_id, created_at, total_amount, received_tx_id, change_tx_id, staff_id)
                            VALUES (?, ?, ?, ?, ?, ?)
                        """;
                try (PreparedStatement ps = conn.prepareStatement(saleSql)) {
                    ps.setString(1, saleId);
                    ps.setString(2, now);
                    ps.setInt(3, totalAmount);
                    ps.setString(4, receivedTxId);
                    ps.setString(5, changeTxId);
                    ps.setString(6, safeStaffId);
                    ps.executeUpdate();
                }

                // 4. 売上明細（sale_items）登録 ＆ 材料在庫の減算
                for (Map.Entry<Integer, Integer> entry : cart.entrySet()) {
                    int itemId = entry.getKey();
                    int qty = entry.getValue();
                    if (qty <= 0)
                        continue;

                    int price = getMenuPrice(conn, itemId);
                    int subtotal = price * qty;

                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO sale_items(sale_id, item_id, quantity, subtotal) VALUES(?, ?, ?, ?)")) {
                        ps.setString(1, saleId);
                        ps.setInt(2, itemId);
                        ps.setInt(3, qty);
                        ps.setInt(4, subtotal);
                        ps.executeUpdate();
                    }

                    saleItemRows.add(List.of(saleId, itemId, qty, subtotal));

                    try (PreparedStatement psIng = conn.prepareStatement(
                            "SELECT ing_id, required_qty FROM menu_ingredients WHERE item_id = ?")) {
                        psIng.setInt(1, itemId);
                        try (ResultSet rs = psIng.executeQuery()) {
                            while (rs.next()) {
                                int ingId = rs.getInt("ing_id");
                                int consume = rs.getInt("required_qty") * qty;
                                try (PreparedStatement psUpd = conn.prepareStatement(
                                        "UPDATE ingredients SET stock = MAX(0, stock - ?) WHERE ing_id = ?")) {
                                    psUpd.setInt(1, consume);
                                    psUpd.setInt(2, ingId);
                                    psUpd.executeUpdate();
                                }
                            }
                        }
                    }
                }

                // 5. cash_drawer の更新（現金会計時のみ）
                if (!isCashless && receivedCash != null) {
                    for (int d : DENOMINATIONS) {
                        int inCount = receivedCash.getOrDefault(d, 0);
                        int outCount = (returnMap != null) ? returnMap.getOrDefault(d, 0) : 0;
                        int delta = inCount - outCount;
                        if (delta != 0) {
                            try (PreparedStatement ps = conn.prepareStatement(
                                    "UPDATE cash_drawer SET count = count + ? WHERE denomination = ?")) {
                                ps.setInt(1, delta);
                                ps.setInt(2, d);
                                ps.executeUpdate();
                            }
                        }
                    }
                }

                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }

        // 6. DB確定後に1リクエストにまとめてキュー保存＆非同期送信
        List<Object> saleRow = List.of(
                saleId,
                now,
                totalAmount,
                receivedTxId,
                changeTxId == null ? "" : changeTxId,
                safeStaffId);
        GasSyncManager.sendSaleAsync(cashTxRows, saleRow, saleItemRows);
    }

    private static int getMenuPrice(Connection conn, int itemId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT price FROM menu WHERE item_id = ?")) {
            ps.setInt(1, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next())
                    return rs.getInt("price");
            }
        }
        return 0;
    }

    // =========================================================================
    // 両替処理（金銭受払ログ ＋ 両替ログ）
    // =========================================================================

    public static void updateCashDrawer(Map<Integer, Integer> newDrawer, String staffIdOrName) throws SQLException {
        String now = nowString();
        String exchangeId = generateId("EX");
        String safeStaff = (staffIdOrName == null || staffIdOrName.isEmpty()) ? "S00" : staffIdOrName;

        Map<Integer, Integer> currentDrawer = getCashDrawer();
        Map<Integer, Integer> inDelta = new LinkedHashMap<>();
        Map<Integer, Integer> outDelta = new LinkedHashMap<>();
        boolean hasIn = false;
        boolean hasOut = false;
        int diffAmount = 0;

        for (int d : DENOMINATIONS) {
            int before = currentDrawer.getOrDefault(d, 0);
            int after = newDrawer.getOrDefault(d, 0);
            int diff = after - before;
            diffAmount += d * diff;

            if (diff > 0) {
                inDelta.put(d, diff);
                outDelta.put(d, 0);
                hasIn = true;
            } else if (diff < 0) {
                inDelta.put(d, 0);
                outDelta.put(d, diff);
                hasOut = true;
            } else {
                inDelta.put(d, 0);
                outDelta.put(d, 0);
            }
        }

        if (!hasIn && !hasOut)
            return;

        String inTxId = null;
        String outTxId = null;
        List<List<Object>> cashTxRows = new ArrayList<>();

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                if (hasIn) {
                    CashTxResult inTx = insertCashTransaction(conn, now, "両替入", inDelta);
                    inTxId = inTx.txId;
                    cashTxRows.add(inTx.gasRow);
                }
                if (hasOut) {
                    CashTxResult outTx = insertCashTransaction(conn, now, "両替出", outDelta);
                    outTxId = outTx.txId;
                    cashTxRows.add(outTx.gasRow);
                }

                String exSql = """
                            INSERT INTO exchange_log(exchange_id, created_at, in_tx_id, out_tx_id, diff_amount, staff_id)
                            VALUES (?, ?, ?, ?, ?, ?)
                        """;
                try (PreparedStatement ps = conn.prepareStatement(exSql)) {
                    ps.setString(1, exchangeId);
                    ps.setString(2, now);
                    ps.setString(3, inTxId);
                    ps.setString(4, outTxId);
                    ps.setInt(5, diffAmount);
                    ps.setString(6, safeStaff);
                    ps.executeUpdate();
                }

                for (int d : DENOMINATIONS) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE cash_drawer SET count = ? WHERE denomination = ?")) {
                        ps.setInt(1, newDrawer.getOrDefault(d, 0));
                        ps.setInt(2, d);
                        ps.executeUpdate();
                    }
                }

                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }

        // DB確定後に1リクエストにまとめてキュー保存＆非同期送信
        List<Object> exchangeRow = List.of(
                exchangeId,
                now,
                inTxId == null ? "" : inTxId,
                outTxId == null ? "" : outTxId,
                diffAmount,
                safeStaff);
        GasSyncManager.sendExchangeAsync(cashTxRows, exchangeRow);
    }

    public static List<String> getExchangeLogs() {
        List<String> logs = new ArrayList<>();
        String sql = "SELECT created_at, staff_id, diff_amount, exchange_id FROM exchange_log ORDER BY created_at DESC LIMIT 30";
        try (Connection conn = getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                String staffId = rs.getString("staff_id");
                String staffName = getStaffNameById(staffId);
                int diff = rs.getInt("diff_amount");
                String diffStr = (diff > 0 ? "+" : "") + diff + "円";
                logs.add(rs.getString("created_at") + " | 担当: " + staffName + " | 差額: " + diffStr);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return logs;
    }

    // =========================================================================
    // 在庫補充・追加費用・売切管理・収支集計
    // =========================================================================

    public static void addIngredientStock(int ingId, int delta) {
        try {
            addIngredientStockWithExpense(ingId, delta, 0, "S00");
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * 在庫補充数量と追加仕入れ費用を同時に記録する
     */
    public static void addIngredientStockWithExpense(
            int ingId,
            int addedQty,
            int costAmount,
            String staffId) throws SQLException {

        String now = nowString();
        String expenseId = generateId("EP");
        String safeStaff = (staffId == null || staffId.isEmpty()) ? "S00" : staffId;
        String ingName = "";

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement("SELECT name FROM ingredients WHERE ing_id = ?")) {
                    ps.setInt(1, ingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next())
                            ingName = rs.getString("name");
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE ingredients SET stock = MAX(0, stock + ?) WHERE ing_id = ?")) {
                    ps.setInt(1, addedQty);
                    ps.setInt(2, ingId);
                    ps.executeUpdate();
                }

                if (addedQty > 0 || costAmount > 0) {
                    String expSql = """
                                INSERT INTO expense_log(expense_id, created_at, ing_id, ing_name, added_qty, cost_amount, staff_id)
                                VALUES (?, ?, ?, ?, ?, ?, ?)
                            """;
                    try (PreparedStatement ps = conn.prepareStatement(expSql)) {
                        ps.setString(1, expenseId);
                        ps.setString(2, now);
                        ps.setInt(3, ingId);
                        ps.setString(4, ingName);
                        ps.setInt(5, addedQty);
                        ps.setInt(6, costAmount);
                        ps.setString(7, safeStaff);
                        ps.executeUpdate();
                    }
                }

                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            }
        }

        if (addedQty > 0 || costAmount > 0) {
            GasSyncManager.appendRowsAsync("expense_log", List.of(List.of(
                    expenseId, now, ingId, ingName, addedQty, costAmount, safeStaff)));
        }
    }

    public static int getTotalAdditionalExpense() {
        String sql = "SELECT COALESCE(SUM(cost_amount), 0) AS total FROM expense_log";
        try (Connection conn = getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next())
                return rs.getInt("total");
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    public static int getTotalCost() {
        int initialCost = getConfigInt("initial_cost", 15000);
        return initialCost + getTotalAdditionalExpense();
    }

    public static List<String> getExpenseLogs() {
        List<String> logs = new ArrayList<>();
        String sql = "SELECT created_at, ing_name, added_qty, cost_amount, staff_id FROM expense_log ORDER BY created_at DESC LIMIT 30";
        try (Connection conn = getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                String staffName = getStaffNameById(rs.getString("staff_id"));
                String ingName = rs.getString("ing_name");
                int qty = rs.getInt("added_qty");
                int cost = rs.getInt("cost_amount");
                logs.add(rs.getString("created_at")
                        + " | " + ingName + "（+" + qty + "）"
                        + " | 追加費用: " + cost + "円"
                        + " | 担当: " + staffName);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return logs;
    }

    public static int getTotalSalesAmount() {
        String sql = "SELECT COALESCE(SUM(total_amount), 0) AS total FROM sales";
        try (Connection conn = getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            if (rs.next())
                return rs.getInt("total");
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return 0;
    }

    // =========================================================================
    // シフト交代・レジ点検ログ
    // =========================================================================

    public static void recordShiftCheck(
            String oldStaffId,
            String newStaffId,
            int expectedTotal,
            int actualTotal,
            String note) throws SQLException {

        String checkId = generateId("CK");
        String now = nowString();
        int diff = actualTotal - expectedTotal;

        String sql = """
                    INSERT INTO shift_check_log
                    (check_id, created_at, old_staff_id, new_staff_id, expected_total, actual_total, diff_amount, note)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, checkId);
            ps.setString(2, now);
            ps.setString(3, oldStaffId == null ? "S00" : oldStaffId);
            ps.setString(4, newStaffId == null ? "S00" : newStaffId);
            ps.setInt(5, expectedTotal);
            ps.setInt(6, actualTotal);
            ps.setInt(7, diff);
            ps.setString(8, note == null ? "" : note);
            ps.executeUpdate();
            GasSyncManager.appendRowsAsync("shift_check_log", List.of(List.of(
                    checkId, now, oldStaffId == null ? "S00" : oldStaffId, newStaffId == null ? "S00" : newStaffId,
                    expectedTotal, actualTotal, diff, note == null ? "" : note)));
        }
    }

    // =========================================================================
    // メニュー・在庫一覧取得 ＆ 売切切替
    // =========================================================================

    public static List<MenuItem> getMenuList() {
        List<MenuItem> list = new ArrayList<>();
        String sql = "SELECT item_id, name, price, is_sold_out FROM menu ORDER BY item_id";
        try (Connection conn = getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                int itemId = rs.getInt("item_id");
                String name = rs.getString("name");
                int price = rs.getInt("price");
                boolean isSoldOut = rs.getInt("is_sold_out") == 1;
                boolean isLowStock = checkMenuLowStock(conn, itemId);
                list.add(new MenuItem(itemId, name, price, isSoldOut, isLowStock));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    private static boolean checkMenuLowStock(Connection conn, int itemId) throws SQLException {
        String sql = """
                    SELECT i.stock, i.low_stock_threshold
                    FROM menu_ingredients mi
                    JOIN ingredients i ON mi.ing_id = i.ing_id
                    WHERE mi.item_id = ?
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (rs.getInt("stock") <= rs.getInt("low_stock_threshold")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static List<IngredientItem> getIngredientList() {
        List<IngredientItem> list = new ArrayList<>();
        String sql = "SELECT ing_id, name, stock, low_stock_threshold FROM ingredients ORDER BY ing_id";
        try (Connection conn = getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                list.add(new IngredientItem(
                        rs.getInt("ing_id"),
                        rs.getString("name"),
                        rs.getInt("stock"),
                        rs.getInt("low_stock_threshold")));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return list;
    }

    public static void markSoldOut(int itemId) {
        updateSoldOutStatus(itemId, 1);
    }

    public static void cancelSoldOut(int itemId) {
        updateSoldOutStatus(itemId, 0);
    }

    private static void updateSoldOutStatus(int itemId, int status) {
        String sql = "UPDATE menu SET is_sold_out = ? WHERE item_id = ?";
        try (Connection conn = getConnection(); PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, status);
            ps.setInt(2, itemId);
            ps.executeUpdate();
            GasSyncManager.updateSoldOutAsync(itemId, status);
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * 商品IDごとの累計売上個数を取得する
     */
    public static Map<Integer, Integer> getMenuSalesCountMap() {
        Map<Integer, Integer> map = new LinkedHashMap<>();
        String sql = "SELECT item_id, COALESCE(SUM(quantity), 0) AS total_qty FROM sale_items GROUP BY item_id";
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                map.put(rs.getInt("item_id"), rs.getInt("total_qty"));
            }
        } catch (Exception e) {
            System.err.println("商品別売上個数の取得失敗: " + e.getMessage());
        }
        return map;
    }

    /**
     * 材料在庫から逆算した商品ごとの提供可能残数とボトルネック材料名を返す
     */
    public static Map<Integer, String> getMenuMaxServingsMap() {
        Map<Integer, String> result = new LinkedHashMap<>();
        String sql = """
            SELECT mi.item_id, i.name AS ing_name, i.stock AS stock_qty, mi.required_qty AS req_qty
            FROM menu_ingredients mi
            JOIN ingredients i ON mi.ing_id = i.ing_id
            WHERE mi.required_qty > 0
            ORDER BY mi.item_id ASC, i.ing_id ASC
            """;
        try (Connection conn = getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {

            Map<Integer, Integer> minServings = new LinkedHashMap<>();
            Map<Integer, String> bottleneckName = new LinkedHashMap<>();

            while (rs.next()) {
                int itemId = rs.getInt("item_id");
                String ingName = rs.getString("ing_name");
                int stock = rs.getInt("stock_qty");
                int req = rs.getInt("req_qty");
                int possible = Math.max(0, stock / req);

                if (!minServings.containsKey(itemId) || possible < minServings.get(itemId)) {
                    minServings.put(itemId, possible);
                    bottleneckName.put(itemId, ingName);
                }
            }

            for (Map.Entry<Integer, Integer> entry : minServings.entrySet()) {
                int itemId = entry.getKey();
                int count = entry.getValue();
                String ing = bottleneckName.get(itemId);
                result.put(itemId, "提供可能：あと" + count + "食（" + ing + "基準）");
            }
        } catch (Exception e) {
            System.err.println("提供可能残数の計算失敗: " + e.getMessage());
        }
        return result;
    }

    /**
     * 入力された管理者パスワードを config テーブルの admin_password と照合する
     */
    public static boolean verifyAdminPassword(String inputPassword) {
        if (inputPassword == null || inputPassword.isEmpty()) {
            return false;
        }
        String saved = getConfigString("admin_password", null);
        if (saved == null) {
            saved = getConfigString("admin_pass", "");
        }
        return !saved.isEmpty() && saved.trim().equals(inputPassword.trim());
    }

    /**
     * 業務スプレッドシートから初期値を読み込み、ローカルDBと業務ログを初期化する
     */
    public static void executeSystemInitialization(String staffName) throws Exception {
        String initId = generateId("IN");
        String now = nowString();

        // 1. GAS側でスプレッドシートの業務ログを消去し、init_log に追記
        boolean gasCleared = GasSyncManager.resetLogsOnGas(initId, now, staffName);
        if (!gasCleared) {
            throw new RuntimeException("スプレッドシート側の初期化通信に失敗しました。ネットワーク接続を確認してください。");
        }

        // 2. クリア後の最新スプレッドシート全体を取得し、ローカルDBへ上書き・在庫と残高を復元
        boolean synced = GasSyncManager.fetchAllFromGas();
        if (!synced) {
            throw new RuntimeException("スプレッドシートからの初期値再読み込みに失敗しました。");
        }
    }

    /**
     * 直近の初期化実行履歴を取得する
     */
    public static List<String> getInitLogs() {
        List<String> logs = new ArrayList<>();
        String sql = "SELECT created_at, staff_name FROM init_log ORDER BY created_at DESC LIMIT 30";
        try (Connection conn = getConnection();
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                logs.add(rs.getString("created_at") + " | 実行者: " + rs.getString("staff_name"));
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return logs;
    }
}
