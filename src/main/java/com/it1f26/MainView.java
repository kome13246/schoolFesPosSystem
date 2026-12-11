package com.it1f26;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
//import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
//import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public class MainView {

    // 上部エリアのラベル
    private Label targetRemainLabel;
    private Label profitRemainLabel;
    private Label currentProfitLabel;
    private Label currentSalesLabel;
    private ModalOverlayManager overlayManager;
    private String currentStaffName = "未選択";
    private Label currentStaffLabel;

    // カートと商品リストのキャッシュ（合計金額計算用）
    private final Map<Integer, Integer> cart = new LinkedHashMap<>();
    private List<DatabaseManager.MenuItem> cachedMenuList;
    private HBox menuContainer;
    // 下部エリアの部品（所持金種グリッド と カート合計ラベル）
    private GridPane cashGrid;
    private Label cartTotalLabel;

    public StackPane createView() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: #E9EEF4;");

        // 1. 上部エリア
        root.setTop(createTopArea());

        // 2. 中央エリア（商品カード一覧）
        menuContainer = new HBox(20); // カード間の隙間20px
        menuContainer.setPadding(new Insets(20));
        menuContainer.setFillHeight(false); // ← 1. カードを縦に引き伸ばさない
        menuContainer.setAlignment(Pos.CENTER); // ← 2. 縦方向の真ん中に配置する
        root.setCenter(menuContainer);

        // 3. 下部エリア（所持紙幣・硬貨表 ＋ 精算に進むボタン）
        root.setBottom(createBottomArea());

        // 起動時に最新データを反映
        refreshData();

        this.overlayManager = new ModalOverlayManager(root);
        return this.overlayManager;
    }

    private HBox createTopArea() {
        targetRemainLabel = new Label("目標売上まであと：計算中...");
        targetRemainLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        profitRemainLabel = new Label("黒字まであと：計算中...");
        profitRemainLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        VBox leftBox = new VBox(8, targetRemainLabel, profitRemainLabel);
        leftBox.setPadding(new Insets(12, 16, 12, 16));
        leftBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        currentProfitLabel = new Label("現在の収支：0円");
        currentProfitLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        currentSalesLabel = new Label("現在の売上：0円");
        currentSalesLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #1E88E5;");

        VBox rightBox = new VBox(8, currentProfitLabel, currentSalesLabel);
        rightBox.setAlignment(Pos.CENTER_RIGHT);
        rightBox.setPadding(new Insets(12, 16, 12, 16));
        rightBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        // createTopArea() の中に追加
        currentStaffLabel = new Label("担当: " + currentStaffName);
        currentStaffLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");

        Button handoverBtn = new Button("シフト交代");
        handoverBtn.setStyle(
                "-fx-background-color: #F59E0B; -fx-text-fill: #FFFFFF;" +
                        "-fx-font-size: 14px; -fx-font-weight: bold;" +
                        "-fx-padding: 8 16; -fx-background-radius: 8; -fx-cursor: hand;");
        handoverBtn.setOnAction(e -> openShiftHandoverModal());

        // topBox.getChildren().addAll(..., currentStaffLabel, handoverBtn); のように配置

        VBox staffBox = new VBox(6, currentStaffLabel, handoverBtn);
        staffBox.setAlignment(Pos.CENTER);
        staffBox.setPadding(new Insets(10, 16, 10, 16));
        staffBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        Region leftSpacer = new Region();
        Region rightSpacer = new Region();
        HBox.setHgrow(leftSpacer, Priority.ALWAYS);
        HBox.setHgrow(rightSpacer, Priority.ALWAYS);

        return new HBox(16, leftBox, leftSpacer, staffBox, rightSpacer, rightBox);
    }

    /**
     * 画面下部エリア（左：所持金種表、右：カート合計＆精算ボタン）を作る
     */
    private HBox createBottomArea() {
        // --- 左側：所持紙幣・硬貨表 ---
        Label drawerTitle = new Label("所持紙幣・硬貨（レジ内残高）");
        drawerTitle.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #333333;");

        cashGrid = new GridPane();
        cashGrid.setHgap(16);
        cashGrid.setVgap(6);

        VBox drawerBox = new VBox(8, drawerTitle, cashGrid);
        drawerBox.setPadding(new Insets(12, 16, 12, 16));
        drawerBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        // --- 中央寄り：管理ボタン ＆ CSV初期化ボタン ---
        Button adminBtn = new Button("管理（在庫・売切・両替）");
        adminBtn.setStyle(
                "-fx-background-color: #FFF8E1; -fx-text-fill: #E65100; -fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 8 14 8 14; -fx-border-color: #FFE082; -fx-border-radius: 6; -fx-background-radius: 6;");
        adminBtn.setOnAction(e -> {
            AdminDialog dialog = new AdminDialog();
            dialog.show(overlayManager, () -> refreshData());
        });
        Button resetBtn = new Button("CSVから初期化");
        resetBtn.setStyle(
                "-fx-background-color: #ECEFF1; -fx-text-fill: #455A64; -fx-font-size: 13px; -fx-font-weight: bold; -fx-padding: 8 14 8 14; -fx-border-color: #CFD8DC; -fx-border-radius: 6; -fx-background-radius: 6;");
        resetBtn.setOnAction(e -> handleResetFromCsv());

        VBox subBtnBox = new VBox(8, adminBtn, resetBtn);
        subBtnBox.setAlignment(Pos.BOTTOM_LEFT);

        // --- 右側：カート合計表示 ＋ 精算に進むボタン ---
        cartTotalLabel = new Label("お会計合計：0円");
        cartTotalLabel.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");

        Button checkoutBtn = new Button("精算に進む");
        checkoutBtn.setStyle(
                "-fx-background-color: #1E88E5; -fx-text-fill: white; -fx-font-size: 18px; -fx-font-weight: bold; -fx-padding: 12 28 12 28; -fx-background-radius: 8;");
        checkoutBtn.setOnAction(e -> handleCheckout());

        VBox actionBox = new VBox(10, cartTotalLabel, checkoutBtn);
        actionBox.setAlignment(Pos.BOTTOM_RIGHT);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox bottomContainer = new HBox(16, drawerBox, subBtnBox, spacer, actionBox);
        bottomContainer.setAlignment(Pos.BOTTOM_CENTER);
        return bottomContainer;
    }

    /**
     * 「CSVから初期化」ボタン押下時の処理
     */
    private void handleResetFromCsv() {
        VBox body = new VBox(14);
        body.setAlignment(Pos.CENTER_LEFT);

        Label warnLabel = new Label("すべての売上・在庫データを消去して、CSVの初期値に戻します。\n実行するには管理者パスワードを入力してください。");
        warnLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: #334155;");

        javafx.scene.control.PasswordField passField = new javafx.scene.control.PasswordField();
        passField.setPromptText("パスワードを入力");
        passField.setStyle("-fx-font-size: 16px; -fx-padding: 10;");

        Label errorLabel = new Label();
        errorLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");

        body.getChildren().addAll(warnLabel, passField, errorLabel);

        overlayManager.showModal(
                "データ初期化の認証",
                body,
                "キャンセル", () -> overlayManager.closeModal(),
                "初期化を実行", () -> {
                    // config.csv の admin_password（未設定時は "1234"）と照合
                    String expectedPass = String.valueOf(DatabaseManager.getConfigInt("admin_password", 1234));
                    if (!expectedPass.equals(passField.getText())) {
                        errorLabel.setText("※パスワードが違います");
                        passField.clear();
                        return;
                    }

                    try {
                        DatabaseManager.resetAndLoadFromCsv();
                        cart.clear();
                        refreshData();
                        overlayManager.closeModal();

                        Alert done = new Alert(Alert.AlertType.INFORMATION);
                        done.setTitle("初期化完了");
                        done.setHeaderText("CSVからの初期データ読み込みが完了しました！");
                        done.showAndWait();
                    } catch (Exception ex) {
                        ex.printStackTrace();
                        errorLabel.setText("読み込みエラー: " + ex.getMessage());
                    }
                },
                540, 360);
    }

    /**
     * 所持紙幣・硬貨のグリッド表をDBの最新状態で描き直す
     */
    private void rebuildCashGrid() {
        cashGrid.getChildren().clear();
        Map<Integer, Integer> drawer = DatabaseManager.getCashDrawer();

        int col = 0;
        for (Map.Entry<Integer, Integer> entry : drawer.entrySet()) {
            int denom = entry.getKey();
            int count = entry.getValue();
            if (denom >= 5000 && count == 0) continue; // 5000円以上は0枚なら非表示

            Label denomLabel = new Label(denom + "円");
            denomLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #555555;");

            Label countLabel = new Label(count + "枚");
            countLabel.setStyle("-fx-font-size: 14px;");

            // 0行目に金種、1行目に枚数を配置する
            cashGrid.add(denomLabel, col, 0);
            cashGrid.add(countLabel, col, 1);
            col++;
        }
    }

    /**
     * カート内の合計金額を再計算してラベルに反映する
     */
    private void updateCartTotal() {
        int total = calculateCartTotal();
        cartTotalLabel.setText("お会計合計：" + total + "円");
    }

    private int calculateCartTotal() {
        if (cachedMenuList == null)
            return 0;
        int total = 0;
        for (DatabaseManager.MenuItem item : cachedMenuList) {
            int qty = cart.getOrDefault(item.itemId, 0);
            total += item.price * qty;
        }
        return total;
    }

    /**
     * 「精算に進む」ボタンが押されたときの処理（次のステップで2枚目ポップアップを開く）
     */
    private void handleCheckout() {
        int total = calculateCartTotal();
        if (total == 0) {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("商品未選択");
            alert.setHeaderText("商品が選択されていません");
            alert.setContentText("＋ボタンを押して購入する商品を1つ以上選んでください。");
            alert.showAndWait();
            return;
        }

        // 仮の動作確認メッセージ（次のステップでここを「2枚目：受取金額入力ポップアップ」に差し替えます）
        // 2枚目の精算ポップアップを開く
        CheckoutDialog dialog = new CheckoutDialog();
        dialog.show(overlayManager, cart, cachedMenuList, total, () -> {
            // 決済完了時に実行される処理（カートを空にして1枚目を最新化）
            cart.clear();
            refreshData();
        });
    }

    private void rebuildMenuCards() {
        menuContainer.getChildren().clear();
        cachedMenuList = DatabaseManager.getMenuList();

        /*
         * for (DatabaseManager.MenuItem item : cachedMenuList) {
         * VBox card = createMenuCard(item);
         * menuContainer.getChildren().add(card);
         * }
         */
        for (DatabaseManager.MenuItem item : cachedMenuList) {
            VBox card = createMenuCard(item);
            card.setMaxWidth(Double.MAX_VALUE);
            // card.setMaxHeight(Double.MAX_VALUE);
            // HBox.setHgrow(card, Priority.ALWAYS); // 4枚で横幅を均等分けする
            menuContainer.getChildren().add(card);
        }
    }

    private VBox createMenuCard(DatabaseManager.MenuItem item) {
        VBox card = new VBox(10);
        card.setPrefWidth(220);
        card.setPadding(new Insets(16));

        if (item.isSoldOut) {
            card.setStyle(
                    "-fx-background-color: #E0E0E0; -fx-background-radius: 10; -fx-border-color: #BDBDBD; -fx-border-radius: 10;");
        } else {
            card.setStyle(
                    "-fx-background-color: white; -fx-background-radius: 10; -fx-border-color: #DCE1E7; -fx-border-radius: 10;");
        }

        Label nameLabel = new Label(item.name);
        nameLabel.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");
        nameLabel.setMaxWidth(Double.MAX_VALUE);
        nameLabel.setAlignment(Pos.CENTER);

        Label priceLabel = new Label(item.price + "円");
        priceLabel.setStyle("-fx-font-size: 20px; -fx-text-fill: #2e2e2e;");
        priceLabel.setMaxWidth(Double.MAX_VALUE);
        priceLabel.setAlignment(Pos.TOP_CENTER);

        Label warningLabel = new Label(item.isLowStock && !item.isSoldOut ? "＊材料に注意" : "");
        warningLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #D32F2F;");

        int currentQty = cart.getOrDefault(item.itemId, 0);
        HBox qtyBox = ModalOverlayManager.createNumberStepper(currentQty, 64, newQty -> {
            cart.put(item.itemId, newQty);
            updateCartTotal();
        });

        Button soldOutBtn = new Button(item.isSoldOut ? "売切済" : "売切");
        soldOutBtn.setMaxWidth(Double.MAX_VALUE);
        soldOutBtn.setStyle("-fx-background-color: #FFEBEE; -fx-text-fill: #C62828; -fx-font-weight: bold;");
        soldOutBtn.setOnAction(e -> {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.setTitle("売り切れ確認");
            alert.setHeaderText("「" + item.name + "」を売り切れにしますか？");
            alert.setContentText("一度売り切れにすると、販売リストから選択できなくなります。");

            Optional<ButtonType> result = alert.showAndWait();
            if (result.isPresent() && result.get() == ButtonType.OK) {
                DatabaseManager.markSoldOut(item.itemId);
                cart.remove(item.itemId);
                rebuildMenuCards();
                updateCartTotal();
            }
        });

        if (item.isSoldOut) {
            qtyBox.setDisable(true);
            soldOutBtn.setDisable(true);
        }

        card.getChildren().addAll(nameLabel, priceLabel, warningLabel, qtyBox, soldOutBtn);
        return card;
    }
    // ※先頭にあった TARGET_SALES / INITIAL_COST / AVG_PRICE の3行は削除します

    public void refreshData() {
        // DB（config.csv由来）から目標売上・仕入れ原価・平均単価を取得する
        int targetSales = DatabaseManager.getConfigInt("target_sales", 30000);
        int initialCost = DatabaseManager.getConfigInt("initial_cost", 15000);
        int avgPrice = Math.max(1, DatabaseManager.getConfigInt("avg_price", 350));

        int sales = DatabaseManager.getTotalSalesAmount();
        int profit = sales - initialCost;

        int remainToTarget = Math.max(0, targetSales - sales);
        int targetCount = (int) Math.ceil((double) remainToTarget / avgPrice);

        int remainToProfit = Math.max(0, initialCost - sales);
        int profitCount = (int) Math.ceil((double) remainToProfit / avgPrice);

        targetRemainLabel.setText("目標売上まであと：" + targetCount + "個（残り " + remainToTarget + "円）");
        profitRemainLabel.setText(remainToProfit == 0
                ? "黒字達成済み！"
                : "黒字まであと：" + profitCount + "個（残り " + remainToProfit + "円）");

        currentProfitLabel.setText("現在の収支：" + (profit >= 0 ? "+" : "") + profit + "円");
        currentSalesLabel.setText("現在の売上：" + sales + "円");

        rebuildMenuCards();
        rebuildCashGrid();
        updateCartTotal();
    }

    /**
     * シフト交代ポップアップを開く
     */
    private void openShiftHandoverModal() {
        VBox body = new VBox(16);
        body.setAlignment(Pos.CENTER_LEFT);

        Label currentInfo = new Label("現在のレジ係: " + currentStaffName);
        currentInfo.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        Label guideLabel = new Label("次の担当者の名前を入力（または選択）して「交代確定」を押してください。\n※確定すると誤操作防止のため画面がロックされます。");
        guideLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: #475569;");

        TextField nextStaffField = new TextField();
        nextStaffField.setPromptText("次のレジ係名を入力（例: 佐藤）");
        nextStaffField.setStyle("-fx-font-size: 16px; -fx-padding: 10;");

        Label errorLabel = new Label();
        errorLabel.setStyle("-fx-text-fill: #DC2626; -fx-font-size: 13px;");

        body.getChildren().addAll(currentInfo, guideLabel, nextStaffField, errorLabel);

        overlayManager.showModal(
                "シフト交代・点検",
                body,
                "レジに戻る", () -> overlayManager.closeModal(), // 左上ボタン
                "交代確定", () -> { // 右下ボタン
                    String nextName = nextStaffField.getText().trim();
                    if (nextName.isEmpty()) {
                        errorLabel.setText("※次のレジ係名を入力してください");
                        return;
                    }
                    // ロック画面へ移行
                    executeShiftHandover(currentStaffName, nextName);
                },
                600, 420);
    }

    /**
     * 交代処理を実行し、画面を操作ロック状態にする
     */
    private void executeShiftHandover(String oldStaffName, String newStaffName) {
        // TODO: 将来ここに「点検ログのDB保存＆スプレッドシート送信」を追加する

        // 操作ロック画面を表示（既存のポップアップは自動で閉じられる）
        overlayManager.lockForShiftHandover(
                oldStaffName,
                newStaffName,
                () -> {
                    // 「シートから最新データを同期して開始」が押されたときの処理
                    // TODO: 将来ここに GAS からのデータ取得処理を入れる
                    System.out.println("シートと同期して再開します");

                    applyNewStaffAndUnlock(newStaffName);
                },
                () -> {
                    // 「このPCのデータのままロック解除」が押されたときの処理
                    System.out.println("ローカルデータのまま再開します");

                    applyNewStaffAndUnlock(newStaffName);
                });
    }

    /**
     * 担当者を新しい人に切り替えてロックを解除する共通処理
     */
    private void applyNewStaffAndUnlock(String newStaffName) {
        this.currentStaffName = newStaffName;
        if (this.currentStaffLabel != null) {
            this.currentStaffLabel.setText("担当: " + newStaffName);
        }
        overlayManager.unlock();
    }
}