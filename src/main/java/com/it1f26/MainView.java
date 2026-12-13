package com.it1f26;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public class MainView {

    // 上部エリアの部品
    private Label currentSalesLabel;
    private Label totalSoldCountLabel;
    private Label currentProfitLabel;
    private Label currentStaffLabel;
    private GridPane cashGrid;

    // オーバーレイ・担当者状態
    private ModalOverlayManager overlayManager;
    private String currentStaffName = "未選択";
    private String currentStaffId = "";

    // カート・商品・集計キャッシュ
    private final Map<Integer, Integer> cart = new LinkedHashMap<>();
    private List<DatabaseManager.MenuItem> cachedMenuList;
    private Map<Integer, Integer> cachedSalesCountMap = new LinkedHashMap<>();
    private Map<Integer, String> cachedServingsInfoMap = new LinkedHashMap<>();
    private HBox menuContainer;

    // 下部エリアの部品
    private Label cartTotalLabel;

    public StackPane createView() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: #E9EEF4;");

        // 1. 上部エリア（左上：担当表示・操作ボタン群 ／ 右上：総売上・総売上個数・現在収支・所持金種表）
        root.setTop(createTopArea());

        // 2. 中央エリア（商品カード一覧）
        menuContainer = new HBox(20);
        menuContainer.setPadding(new Insets(12, 20, 12, 20));
        menuContainer.setFillHeight(false);
        menuContainer.setAlignment(Pos.CENTER);
        root.setCenter(menuContainer);

        // 3. 下部エリア（中央：お会計合計 ＋ 精算に進むボタン）
        root.setBottom(createBottomArea());

        // 起動時に最新データを反映
        refreshData();

        this.overlayManager = new ModalOverlayManager(root);
        openStartShiftModal();
        return this.overlayManager;
    }

    /**
     * 画面上部エリア（左上：担当表示・シフト交代・管理 ／ 右上：総売上・総売上個数・現在収支・所持紙幣硬貨）
     */
    private HBox createTopArea() {
        // --- 左上：担当表示（上段） ＆ シフト交代・管理ボタン（下段） ---
        currentStaffLabel = new Label("担当：" + currentStaffName);
        currentStaffLabel.setStyle(
                "-fx-font-size: 32px; -fx-font-weight: bold; -fx-text-fill: #1E293B;" +
                "-fx-background-color: white; -fx-padding: 8 14; -fx-background-radius: 8;" +
                "-fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        Button handoverBtn = new Button("シフト交代");
        handoverBtn.setStyle(
                "-fx-background-color: #F59E0B; -fx-text-fill: #FFFFFF;" +
                "-fx-font-size: 15px; -fx-font-weight: bold;" +
                "-fx-padding: 10 18; -fx-background-radius: 8; -fx-cursor: hand;");
        handoverBtn.setOnAction(e -> openShiftHandoverModal());

        Button adminBtn = new Button("管理（在庫・売切・両替）");
        adminBtn.setStyle(
                "-fx-background-color: #FFF8E1; -fx-text-fill: #E65100;" +
                "-fx-font-size: 15px; -fx-font-weight: bold;" +
                "-fx-padding: 10 18; -fx-border-color: #FFE082; -fx-border-radius: 8; -fx-background-radius: 8; -fx-cursor: hand;");
        adminBtn.setOnAction(e -> {
            AdminDialog dialog = new AdminDialog();
            dialog.show(overlayManager, currentStaffId, currentStaffName, () -> refreshData());
        });

        HBox leftBtnRow = new HBox(12, handoverBtn, adminBtn);
        leftBtnRow.setAlignment(Pos.CENTER_LEFT);

        VBox topLeftBox = new VBox(10, currentStaffLabel, leftBtnRow);
        topLeftBox.setAlignment(Pos.TOP_LEFT);

        // --- 右上上段：総売上・総売上個数・現在収支 ---
        currentSalesLabel = new Label("総売上：0円");
        currentSalesLabel.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: #1E88E5;");

        totalSoldCountLabel = new Label("総売上個数：0個");
        totalSoldCountLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #334155;");

        currentProfitLabel = new Label("現在収支：0円");
        currentProfitLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #334155;");

        VBox salesSummaryBox = new VBox(4, currentSalesLabel, totalSoldCountLabel, currentProfitLabel);
        salesSummaryBox.setAlignment(Pos.CENTER_RIGHT);

        // --- 右上下段：所持紙幣・硬貨（レジ内残高・降順） ---
        Label drawerTitle = new Label("所持紙幣・硬貨（レジ内残高）");
        drawerTitle.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #475569;");

        cashGrid = new GridPane();
        cashGrid.setHgap(14);
        cashGrid.setVgap(4);
        cashGrid.setAlignment(Pos.CENTER_RIGHT);

        VBox drawerSection = new VBox(4, drawerTitle, cashGrid);
        drawerSection.setAlignment(Pos.CENTER_RIGHT);
        drawerSection.setPadding(new Insets(8, 0, 0, 0));
        drawerSection.setStyle("-fx-border-color: #E2E8F0 transparent transparent transparent; -fx-border-width: 1;");

        VBox topRightCard = new VBox(10, salesSummaryBox, drawerSection);
        topRightCard.setAlignment(Pos.CENTER_RIGHT);
        topRightCard.setPadding(new Insets(12, 18, 12, 18));
        topRightCard.setStyle(
                "-fx-background-color: white; -fx-background-radius: 10; -fx-border-color: #DCE1E7; -fx-border-radius: 10;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox topContainer = new HBox(16, topLeftBox, spacer, topRightCard);
        topContainer.setAlignment(Pos.TOP_CENTER);
        return topContainer;
    }

    /**
     * 画面下部エリア（中央にお会計合計 ＆ 精算に進むボタンを配置）
     */
    private HBox createBottomArea() {
        cartTotalLabel = new Label("お会計合計：0円");
        cartTotalLabel.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");

        Button checkoutBtn = new Button("精算に進む");
        checkoutBtn.setStyle(
                "-fx-background-color: #1E88E5; -fx-text-fill: white;" +
                "-fx-font-size: 20px; -fx-font-weight: bold;" +
                "-fx-padding: 14 44; -fx-background-radius: 10; -fx-cursor: hand;");
        checkoutBtn.setOnAction(e -> handleCheckout());

        HBox centerActionBox = new HBox(24, cartTotalLabel, checkoutBtn);
        centerActionBox.setAlignment(Pos.CENTER);
        centerActionBox.setPadding(new Insets(12, 28, 12, 28));
        centerActionBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 12; -fx-border-color: #DCE1E7; -fx-border-radius: 12;");

        HBox bottomContainer = new HBox(centerActionBox);
        bottomContainer.setAlignment(Pos.CENTER);
        return bottomContainer;
    }

    /**
     * 所持紙幣・硬貨のグリッド表をDBの最新状態で描き直す（降順表示）
     */
    private void rebuildCashGrid() {
        cashGrid.getChildren().clear();
        Map<Integer, Integer> drawer = DatabaseManager.getCashDrawer();
        int[] orderedDenoms = { 10, 50, 100, 500, 1000, 5000, 10000 };

        int col = 0;
        for (int denom : orderedDenoms) {
            int count = drawer.getOrDefault(denom, 0);
            if (denom >= 5000 && count == 0) {
                continue; // 5000円・10000円は0枚なら非表示
            }

            Label denomLabel = new Label(denom + "円");
            denomLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #64748B;");

            Label countLabel = new Label(count + "枚");
            countLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");

            cashGrid.add(denomLabel, col, 0);
            cashGrid.add(countLabel, col, 1);
            col++;
        }
    }

    private void updateCartTotal() {
        int total = calculateCartTotal();
        cartTotalLabel.setText("お会計合計：" + total + "円");
    }

    private int calculateCartTotal() {
        if (cachedMenuList == null) return 0;
        int total = 0;
        for (DatabaseManager.MenuItem item : cachedMenuList) {
            int qty = cart.getOrDefault(item.itemId, 0);
            total += item.price * qty;
        }
        return total;
    }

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

        CheckoutDialog dialog = new CheckoutDialog();
        dialog.show(overlayManager, cart, cachedMenuList, total, currentStaffId, () -> {
            cart.clear();
            refreshData();
        });
    }

    private void rebuildMenuCards() {
        menuContainer.getChildren().clear();
        cachedMenuList = DatabaseManager.getMenuList();
        cachedSalesCountMap = DatabaseManager.getMenuSalesCountMap();
        cachedServingsInfoMap = DatabaseManager.getMenuMaxServingsMap();

        for (DatabaseManager.MenuItem item : cachedMenuList) {
            VBox card = createMenuCard(item);
            card.setMaxWidth(Double.MAX_VALUE);
            menuContainer.getChildren().add(card);
        }
    }

    private VBox createMenuCard(DatabaseManager.MenuItem item) {
        VBox card = new VBox(8);
        card.setPrefWidth(245);
        card.setPadding(new Insets(16));

        if (item.isSoldOut) {
            card.setStyle(
                    "-fx-background-color: #E0E0E0; -fx-background-radius: 10; -fx-border-color: #BDBDBD; -fx-border-radius: 10;");
        } else {
            card.setStyle(
                    "-fx-background-color: white; -fx-background-radius: 10; -fx-border-color: #DCE1E7; -fx-border-radius: 10;");
        }

        Label nameLabel = new Label(item.name);
        nameLabel.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");
        nameLabel.setMaxWidth(Double.MAX_VALUE);
        nameLabel.setAlignment(Pos.CENTER);

        Label priceLabel = new Label(item.price + "円");
        priceLabel.setStyle("-fx-font-size: 19px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");
        priceLabel.setMaxWidth(Double.MAX_VALUE);
        priceLabel.setAlignment(Pos.CENTER);

        // --- 売上個数 ＆ 提供可能残数ボックス ---
        int soldCount = cachedSalesCountMap.getOrDefault(item.itemId, 0);
        Label soldCountLabel = new Label("売上個数：" + soldCount + "個");
        soldCountLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #0369A1;");
        soldCountLabel.setMaxWidth(Double.MAX_VALUE);
        soldCountLabel.setAlignment(Pos.CENTER);

        String servingsText = item.isSoldOut
                ? "提供可能：売り切れ"
                : cachedServingsInfoMap.getOrDefault(item.itemId, "提供可能：計算中");
        Label servingsLabel = new Label(servingsText);
        servingsLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #475569;");
        servingsLabel.setMaxWidth(Double.MAX_VALUE);
        servingsLabel.setAlignment(Pos.CENTER);
        servingsLabel.setWrapText(true);

        VBox statsBox = new VBox(3, soldCountLabel, servingsLabel);
        statsBox.setPadding(new Insets(6, 8, 6, 8));
        statsBox.setStyle(
                "-fx-background-color: #F8FAFC; -fx-background-radius: 6; -fx-border-color: #E2E8F0; -fx-border-radius: 6;");

        Label warningLabel = new Label(item.isLowStock && !item.isSoldOut ? "＊材料に注意" : " ");
        warningLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #D32F2F;");
        warningLabel.setMaxWidth(Double.MAX_VALUE);
        warningLabel.setAlignment(Pos.CENTER);

        int currentQty = cart.getOrDefault(item.itemId, 0);
        HBox qtyBox = ModalOverlayManager.createNumberStepper(currentQty, 64, newQty -> {
            cart.put(item.itemId, newQty);
            updateCartTotal();
        });

        Button soldOutBtn = new Button(item.isSoldOut ? "売切済" : "売切");
        soldOutBtn.setMaxWidth(Double.MAX_VALUE);
        soldOutBtn.setStyle("-fx-background-color: #FFEBEE; -fx-text-fill: #C62828; -fx-font-weight: bold; -fx-cursor: hand;");
        soldOutBtn.setOnAction(e -> {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.setTitle("売り切れ確認");
            alert.setHeaderText("「" + item.name + "」を売り切れにしますか？");
            alert.setContentText("一度売り切れにすると、販売リストから選択できなくなります。");

            Optional<ButtonType> result = alert.showAndWait();
            if (result.isPresent() && result.get() == ButtonType.OK) {
                DatabaseManager.markSoldOut(item.itemId);
                cart.remove(item.itemId);
                refreshData();
            }
        });

        if (item.isSoldOut) {
            qtyBox.setDisable(true);
            soldOutBtn.setDisable(true);
        }

        card.getChildren().addAll(nameLabel, priceLabel, statsBox, warningLabel, qtyBox, soldOutBtn);
        return card;
    }

    public void refreshData() {
        rebuildMenuCards();
        rebuildCashGrid();
        updateCartTotal();

        int sales = DatabaseManager.getTotalSalesAmount();
        int totalCount = cachedSalesCountMap.values().stream().mapToInt(Integer::intValue).sum();
        int initialCost = DatabaseManager.getTotalCost();
        int profit = sales - initialCost;

        currentSalesLabel.setText("総売上：" + sales + "円");
        totalSoldCountLabel.setText("総売上個数：" + totalCount + "個");
        currentProfitLabel.setText("現在収支：" + (profit > 0 ? "+" : "") + profit + "円");
        currentProfitLabel.setStyle(profit >= 0
                ? "-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #2E7D32;"
                : "-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");
    }

    /**
     * シフト開始モーダル（スピナー付き非同期GAS同期 ＋ 会計係の登録）
     */
    private void openStartShiftModal() {
        VBox body = new VBox(16);
        body.setAlignment(Pos.CENTER_LEFT);

        Label guideLabel = new Label("今回の会計係の氏名（フルネーム）を入力して「会計をスタート」を押してください。\n※開始時にスプレッドシートから最新データを自動で取り込みます。");
        guideLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: #334155;");

        TextField nameField = new TextField();
        nameField.setPromptText("例：山田 太郎");
        nameField.setStyle("-fx-font-size: 16px; -fx-padding: 10;");

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(28, 28);
        Label loadingLabel = new Label("スプレッドシートから最新データを読み込み中...");
        loadingLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #1E88E5;");

        HBox loadingBox = new HBox(10, spinner, loadingLabel);
        loadingBox.setAlignment(Pos.CENTER_LEFT);
        loadingBox.setVisible(false);
        loadingBox.setManaged(false);

        Label errorLabel = new Label();
        errorLabel.setStyle("-fx-text-fill: #DC2626; -fx-font-size: 13px; -fx-font-weight: bold;");

        body.getChildren().addAll(guideLabel, nameField, loadingBox, errorLabel);

        overlayManager.showModal(
                "シフト開始・会計係の登録",
                body,
                null, null,
                "会計をスタート", () -> {
                    if (loadingBox.isVisible()) return;

                    String inputName = nameField.getText().trim();
                    if (inputName.isEmpty()) {
                        errorLabel.setText("※会計係の氏名を入力してください");
                        return;
                    }

                    errorLabel.setText("");
                    nameField.setDisable(true);
                    loadingBox.setVisible(true);
                    loadingBox.setManaged(true);

                    CompletableFuture.supplyAsync(() -> {
                        try {
                            boolean synced = GasSyncManager.fetchAllFromGas();
                            DatabaseManager.StaffMember staff = DatabaseManager.findOrCreateStaff(inputName);
                            return new Object[] { synced, staff };
                        } catch (java.sql.SQLException e) {
                            throw new RuntimeException(e);
                        }
                    }).whenComplete((res, ex) -> {
                        Platform.runLater(() -> {
                            loadingBox.setVisible(false);
                            loadingBox.setManaged(false);
                            nameField.setDisable(false);

                            if (ex != null) {
                                Throwable cause = ex;
                                while (cause.getCause() != null) {
                                    cause = cause.getCause();
                                }
                                cause.printStackTrace();
                                errorLabel.setText("開始エラー: " + cause.getMessage());
                                return;
                            }

                            boolean synced = (boolean) res[0];
                            DatabaseManager.StaffMember staff = (DatabaseManager.StaffMember) res[1];

                            if (!synced) {
                                Alert warn = new Alert(Alert.AlertType.WARNING);
                                warn.setTitle("オフライン開始");
                                warn.setHeaderText("スプレッドシートに接続できなかったため、このPC内のデータで開始します");
                                warn.showAndWait();
                            }

                            this.currentStaffId = staff.staffId;
                            this.currentStaffName = staff.name;
                            if (this.currentStaffLabel != null) {
                                this.currentStaffLabel.setText("担当：" + staff.name);
                            }

                            refreshData();
                            overlayManager.closeModal();
                        });
                    });
                },
                560, 380);
    }

    /**
     * シフト交代・レジ点検ポップアップ（金種降順統一 ＋ GAS同期対応）
     */
private void openShiftHandoverModal() {
        VBox body = new VBox(14);
        body.setAlignment(Pos.CENTER_LEFT);

        Label currentInfo = new Label("現在の会計係: " + currentStaffName + "（" + currentStaffId + "）");
        currentInfo.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");

        Map<Integer, Integer> expectedDrawer = DatabaseManager.getCashDrawer();
        Map<Integer, Integer> actualDrawer = new LinkedHashMap<>(expectedDrawer);
        // 金種を降順に統一
        int[] denoms = { 10000, 5000, 1000, 500, 100, 50, 10 };

        int expectedTotal = 0;
        for (int d : denoms) {
            expectedTotal += d * expectedDrawer.getOrDefault(d, 0);
        }
        final int finalExpectedTotal = expectedTotal;

        Label expectedLabel = new Label("帳簿上の理論残高：" + finalExpectedTotal + "円");
        expectedLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #334155;");

        Label actualLabel = new Label("実測合計：" + finalExpectedTotal + "円（差額：0円）");
        actualLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #2E7D32;");

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);
        grid.setAlignment(Pos.CENTER);

        int col = 0;
        for (int denom : denoms) {
            VBox cell = new VBox(4);
            cell.setAlignment(Pos.CENTER);
            cell.setPadding(new Insets(6, 4, 6, 4));
            cell.setStyle("-fx-background-color: white; -fx-border-color: #DCE1E7; -fx-border-radius: 6;");

            Label dLabel = new Label(denom + "円");
            dLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");

            Label expSub = new Label("理論:" + expectedDrawer.getOrDefault(denom, 0));
            expSub.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");

            int initVal = actualDrawer.getOrDefault(denom, 0);
            HBox stepper = ModalOverlayManager.createNumberStepper(initVal, 48, newVal -> {
                actualDrawer.put(denom, newVal);
                int actSum = 0;
                for (int d : denoms) {
                    actSum += d * actualDrawer.getOrDefault(d, 0);
                }
                int diff = actSum - finalExpectedTotal;
                String diffStr = (diff > 0 ? "+" : "") + diff + "円";
                actualLabel.setText("実測合計：" + actSum + "円（差額：" + diffStr + "）");
                actualLabel.setStyle(diff == 0
                        ? "-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #2E7D32;"
                        : "-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");
            });

            cell.getChildren().addAll(dLabel, expSub, stepper);
            grid.add(cell, col, 0);
            col++;
        }

        TextField noteField = new TextField();
        noteField.setPromptText("備考（差額が出た場合の原因や引き継ぎ事項があれば入力）");
        noteField.setStyle("-fx-font-size: 14px; -fx-padding: 8;");

        body.getChildren().addAll(currentInfo, expectedLabel, actualLabel, grid, noteField);

        overlayManager.showModal(
                "シフト交代・レジ点検",
                body,
                "レジに戻る", () -> overlayManager.closeModal(),
                "点検確定・画面ロック", () -> {
                    int actSum = 0;
                    for (int d : denoms) {
                        actSum += d * actualDrawer.getOrDefault(d, 0);
                    }
                    String noteText = noteField.getText().trim();

                    try {
                        // ※recordShiftCheck内でGAS送信（8列）もキュー登録されるため二重送信は不要
                        DatabaseManager.recordShiftCheck(
                                currentStaffId,
                                "NEXT",
                                finalExpectedTotal,
                                actSum,
                                noteText);
                    } catch (Exception ex) {
                        ex.printStackTrace();
                    }

                    overlayManager.lockForShiftHandover(
                            currentStaffName,
                            "次の担当者",
                            // ① 「このPCのまま次の会計係と交代する」→ シートから最新データを同期して開始
                            () -> {
                                CompletableFuture.supplyAsync(GasSyncManager::fetchAllFromGas)
                                        .whenComplete((synced, err) -> Platform.runLater(() -> {
                                            if (err != null || !Boolean.TRUE.equals(synced)) {
                                                Alert warn = new Alert(Alert.AlertType.WARNING);
                                                warn.setTitle("同期警告");
                                                warn.setHeaderText("スプレッドシートとの最新同期に失敗しました");
                                                warn.setContentText("ローカルの最新データのまま次の担当者の開始画面へ移動します。");
                                                warn.showAndWait();
                                            }
                                            refreshData();
                                            overlayManager.unlock();
                                            openStartShiftModal();
                                        }));
                            },
                            // ② 「このPCでの会計を終了する」→ データ正常送信を確認してからウィンドウを閉じる
                            () -> {
                                CompletableFuture.supplyAsync(GasSyncManager::flushQueueSync)
                                        .whenComplete((allSent, err) -> Platform.runLater(() -> {
                                            if (err == null && Boolean.TRUE.equals(allSent)
                                                    && DatabaseManager.getPendingSyncCount() == 0) {
                                                Alert done = new Alert(Alert.AlertType.INFORMATION);
                                                done.setTitle("送信完了");
                                                done.setHeaderText("すべてのデータがスプレッドシートに正常送信されました。");
                                                done.setContentText("ウィンドウを閉じます。\n別のPCで引き継ぐ場合は、次のPCで「シートから最新データを同期して開始」を押してください。");
                                                done.showAndWait();

                                                Platform.exit();
                                                System.exit(0);
                                            } else {
                                                Alert fail = new Alert(Alert.AlertType.ERROR);
                                                fail.setTitle("未送信データがあります");
                                                fail.setHeaderText("スプレッドシートへのデータ送信が完了していません。");
                                                fail.setContentText(
                                                        "このまま終了すると、別のPCに最新の売上・点検データが引き継がれません。\n" +
                                                        "Wi-Fi等の接続を確認してから、もう一度「このPCでの会計を終了する」を押してください。");
                                                fail.showAndWait();
                                            }
                                        }));
                            });
                },
                960, 560);
    }
}