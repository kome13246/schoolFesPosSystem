package com.it1f26;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public class CheckoutDialog {

    // DB・お釣り計算用の全7金種
    private static final int[] ALL_DENOMINATIONS = { 10, 50, 100, 500, 1000, 5000, 10000 };
    // お客さんから受け付ける金種（1万円・5千円を除外・昇順）
    private static final int[] ACCEPTED_DENOMINATIONS = { 10, 50, 100, 500, 1000 };

    private final Map<Integer, Integer> receivedCash = new LinkedHashMap<>();

    private Label receivedTotalLabel;
    private Label changeStatusLabel;

    private ChangeCalculator.ChangeResult latestResult;
    private int latestReceivedTotal = 0;
    private boolean canProceed = false;

    private ModalOverlayManager overlayManager;
    private Map<Integer, Integer> currentCart;
    private List<DatabaseManager.MenuItem> currentMenuList;
    private int currentTotalAmount;
    private String currentStaffId;
    private Runnable onSaleCompleted;

    public void show(
            ModalOverlayManager overlayManager,
            Map<Integer, Integer> cart,
            List<DatabaseManager.MenuItem> menuList,
            int totalAmount,
            String staffId,
            Runnable onComplete) {

        this.overlayManager = overlayManager;
        this.currentCart = cart;
        this.currentMenuList = menuList;
        this.currentTotalAmount = totalAmount;
        this.currentStaffId = staffId;
        this.onSaleCompleted = onComplete;

        for (int d : ALL_DENOMINATIONS) {
            receivedCash.put(d, 0);
        }
        this.latestReceivedTotal = 0;
        this.canProceed = false;

        showPaymentStep();
    }

    /**
     * 2枚目：注文明細の確認 ＆ 受取紙幣・硬貨の入力画面
     */
    private void showPaymentStep() {
        VBox root = new VBox(16);
        root.setPadding(new Insets(10));
        root.setStyle("-fx-background-color: #F4F6F9;");

        // --- 1. 購入明細と合計金額 ---
        VBox summaryBox = new VBox(6);
        summaryBox.setPadding(new Insets(12, 16, 12, 16));
        summaryBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        Label titleLabel = new Label("お買い上げ明細");
        titleLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        summaryBox.getChildren().add(titleLabel);

        for (DatabaseManager.MenuItem item : currentMenuList) {
            int qty = currentCart.getOrDefault(item.itemId, 0);
            if (qty > 0) {
                Label itemLine = new Label("・" + item.name + " × " + qty + "個 ＝ " + (item.price * qty) + "円");
                itemLine.setStyle("-fx-font-size: 14px;");
                summaryBox.getChildren().add(itemLine);
            }
        }

        Label totalLabel = new Label("お支払い合計：" + currentTotalAmount + "円");
        totalLabel.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #1E88E5;");
        summaryBox.getChildren().addAll(new Separator(), totalLabel);

        // --- 2. 受取紙幣・硬貨の入力エリア（昇順） ---
        VBox inputBox = new VBox(10);
        inputBox.setPadding(new Insets(12, 16, 12, 16));
        inputBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        Label inputTitle = new Label("お客さんから受け取った紙幣・硬貨を入力（※1万円札・5千円札は受付不可）");
        inputTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #B45309;");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setAlignment(Pos.CENTER);

        Map<Integer, Integer> currentDrawer = DatabaseManager.getCashDrawer();

        int col = 0;
        for (int denom : ACCEPTED_DENOMINATIONS) {
            VBox cell = new VBox(6);
            cell.setAlignment(Pos.CENTER);
            cell.setPadding(new Insets(8, 6, 8, 6));
            cell.setStyle("-fx-border-color: #E0E0E0; -fx-border-radius: 6;");

            Label dLabel = new Label(denom + "円");
            dLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

            int initialCount = receivedCash.getOrDefault(denom, 0);
            HBox stepper = ModalOverlayManager.createNumberStepper(initialCount, 60, newCount -> {
                receivedCash.put(denom, newCount);
                updateJudgment(currentDrawer, currentTotalAmount);
            });

            cell.getChildren().addAll(dLabel, stepper);
            grid.add(cell, col, 0);
            col++;
        }

        inputBox.getChildren().addAll(inputTitle, grid);

        // --- 3. お釣り判定結果エリア ---
        VBox judgeBox = new VBox(8);
        judgeBox.setPadding(new Insets(12, 16, 12, 16));
        judgeBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        receivedTotalLabel = new Label("受取合計：0円");
        receivedTotalLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

        changeStatusLabel = new Label("金額が不足しています");
        changeStatusLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #D32F2F;");

        judgeBox.getChildren().addAll(receivedTotalLabel, changeStatusLabel);

        updateJudgment(currentDrawer, currentTotalAmount);

        // --- 4. キャッシュレス決済への分岐ボタン（左下配置） ---
        Button cashlessBtn = new Button("キャッシュレス決済へ");
        cashlessBtn.setStyle(
                "-fx-background-color: #374151; -fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold; -fx-padding: 8 16; -fx-background-radius: 6; -fx-cursor: hand;");
        cashlessBtn.setOnAction(e -> showCashlessStep());

        HBox cashlessBox = new HBox(cashlessBtn);
        cashlessBox.setAlignment(Pos.CENTER_LEFT);

        root.getChildren().addAll(summaryBox, inputBox, judgeBox, cashlessBox);

        overlayManager.showModal(
                "お会計・受取金額入力",
                root,
                "レジに戻る", () -> overlayManager.closeModal(),
                "お釣り確認へ", () -> {
                    if (!canProceed) {
                        Alert alert = new Alert(Alert.AlertType.WARNING);
                        alert.setTitle("精算不可");
                        alert.setHeaderText("お支払いを進められません");
                        alert.setContentText(changeStatusLabel.getText());
                        alert.showAndWait();
                        return;
                    }
                    showReturnChangeStep();
                },
                900, 660);
    }

    private void updateJudgment(Map<Integer, Integer> currentDrawer, int totalAmount) {
        int receivedTotal = 0;
        for (Map.Entry<Integer, Integer> entry : receivedCash.entrySet()) {
            receivedTotal += entry.getKey() * entry.getValue();
        }
        latestReceivedTotal = receivedTotal;
        receivedTotalLabel.setText("受取合計：" + receivedTotal + "円");

        int changeAmount = receivedTotal - totalAmount;
        if (changeAmount < 0) {
            changeStatusLabel.setText("あと " + (-changeAmount) + "円 不足しています");
            changeStatusLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #D32F2F;");
            canProceed = false;
            return;
        }

        latestResult = ChangeCalculator.calculate(currentDrawer, receivedCash, changeAmount);

        if (latestResult.isPossible) {
            changeStatusLabel.setText("お釣り可能（お釣り：" + changeAmount + "円）");
            changeStatusLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #2E7D32;");
            canProceed = true;
        } else {
            changeStatusLabel.setText("お釣り不可（レジ内の小銭が足りません：必要お釣り " + changeAmount + "円）");
            changeStatusLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: #D32F2F;");
            canProceed = false;
        }
    }

    /**
     * 3枚目：お釣りとして返す紙幣・硬貨の指示と会計完了確定画面
     */
    private void showReturnChangeStep() {
        int changeAmount = latestReceivedTotal - currentTotalAmount;

        VBox root = new VBox(18);
        root.setPadding(new Insets(16));
        root.setStyle("-fx-background-color: #F4F6F9;");

        Label header = new Label("お釣り合計：" + changeAmount + "円");
        header.setStyle("-fx-font-size: 26px; -fx-font-weight: bold; -fx-text-fill: #2E7D32;");

        VBox listBox = new VBox(10);
        listBox.setPadding(new Insets(16));
        listBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        Label guide = new Label("以下の紙幣・硬貨をお客さんに渡してください：");
        guide.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        listBox.getChildren().add(guide);

        if (changeAmount == 0) {
            Label noneLabel = new Label("お釣りなし（0円）");
            noneLabel.setStyle("-fx-font-size: 18px; -fx-text-fill: #555555;");
            listBox.getChildren().add(noneLabel);
        } else {
            for (Map.Entry<Integer, Integer> entry : latestResult.returnMap.entrySet()) {
                int denom = entry.getKey();
                int count = entry.getValue();
                if (count > 0) {
                    Label row = new Label("・" + denom + "円 ： " + count + "枚");
                    row.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #D84315;");
                    listBox.getChildren().add(row);
                }
            }
        }

        root.getChildren().addAll(header, listBox);

        overlayManager.showModal(
                "お釣り返却の指示",
                root,
                "受取入力へ戻る", () -> showPaymentStep(),
                "お渡し完了・会計確定", () -> {
                    try {
                        DatabaseManager.completeSale(
                                currentCart,
                                currentTotalAmount,
                                latestReceivedTotal,
                                changeAmount,
                                receivedCash,
                                latestResult.returnMap,
                                currentStaffId);
                        if (onSaleCompleted != null) {
                            onSaleCompleted.run();
                        }
                        overlayManager.closeModal();
                    } catch (SQLException ex) {
                        ex.printStackTrace();
                        Alert err = new Alert(Alert.AlertType.ERROR);
                        err.setTitle("保存エラー");
                        err.setHeaderText("データベースの更新に失敗しました");
                        err.setContentText(ex.getMessage());
                        err.showAndWait();
                    }
                },
                620, 480);
    }

    /**
     * 3枚目（分岐）：キャッシュレス決済の指示と会計完了確定画面
     */
    private void showCashlessStep() {
        VBox root = new VBox(18);
        root.setPadding(new Insets(16));
        root.setStyle("-fx-background-color: #F4F6F9;");

        Label header = new Label("お支払い合計：" + currentTotalAmount + "円");
        header.setStyle("-fx-font-size: 26px; -fx-font-weight: bold; -fx-text-fill: #1E88E5;");

        VBox guideBox = new VBox(10);
        guideBox.setPadding(new Insets(16));
        guideBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        Label guide = new Label("決済端末（Square等）で上記の金額を決済してください：");
        guide.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");

        Label note1 = new Label("・端末側で決済が正常に完了したことを確認してから確定を押してください。");
        note1.setStyle("-fx-font-size: 14px; -fx-text-fill: #374151;");

        Label note2 = new Label("※キャッシュレス売上はレジ内の現金残高（お釣り用硬貨・紙幣）には加算されません。");
        note2.setStyle("-fx-font-size: 13px; -fx-text-fill: #B45309;");

        guideBox.getChildren().addAll(guide, note1, note2);

        root.getChildren().addAll(header, guideBox);

        overlayManager.showModal(
                "キャッシュレス決済の指示",
                root,
                "受取入力へ戻る", () -> showPaymentStep(),
                "決済完了・会計確定", () -> {
                    try {
                        DatabaseManager.completeCashlessSale(
                                currentCart,
                                currentTotalAmount,
                                currentStaffId);
                        if (onSaleCompleted != null) {
                            onSaleCompleted.run();
                        }
                        overlayManager.closeModal();
                    } catch (SQLException ex) {
                        ex.printStackTrace();
                        Alert err = new Alert(Alert.AlertType.ERROR);
                        err.setTitle("保存エラー");
                        err.setHeaderText("データベースの更新に失敗しました");
                        err.setContentText(ex.getMessage());
                        err.showAndWait();
                    }
                },
                620, 480);
    }
}
