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
import javafx.scene.layout.VBox;

public class CheckoutDialog {

    private static final int[] DENOMINATIONS = { 10000, 5000, 1000, 500, 100, 50, 10 };

    private final Map<Integer, Integer> receivedCash = new LinkedHashMap<>();

    private Label receivedTotalLabel;
    private Label changeStatusLabel;

    private ChangeCalculator.ChangeResult latestResult;
    private int latestReceivedTotal = 0;
    private boolean canProceed = false; // お釣り計算OKで次へ進めるかの判定フラグ

    // 2枚目・3枚目を行き来するために状態を保持するフィールド
    private ModalOverlayManager overlayManager;
    private Map<Integer, Integer> currentCart;
    private List<DatabaseManager.MenuItem> currentMenuList;
    private int currentTotalAmount;
    private Runnable onSaleCompleted;

    public void show(
            ModalOverlayManager overlayManager,
            Map<Integer, Integer> cart,
            List<DatabaseManager.MenuItem> menuList,
            int totalAmount,
            Runnable onComplete) {

        this.overlayManager = overlayManager;
        this.currentCart = cart;
        this.currentMenuList = menuList;
        this.currentTotalAmount = totalAmount;
        this.onSaleCompleted = onComplete;

        for (int d : DENOMINATIONS) {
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

        // --- 2. 受取紙幣・硬貨の入力エリア ---
        VBox inputBox = new VBox(10);
        inputBox.setPadding(new Insets(12, 16, 12, 16));
        inputBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        Label inputTitle = new Label("お客さんから受け取った紙幣・硬貨を入力");
        inputTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setAlignment(Pos.CENTER);

        Map<Integer, Integer> currentDrawer = DatabaseManager.getCashDrawer();

        int col = 0;
        for (int denom : DENOMINATIONS) {
            VBox cell = new VBox(6);
            cell.setAlignment(Pos.CENTER);
            cell.setPadding(new Insets(8));
            cell.setStyle("-fx-border-color: #E0E0E0; -fx-border-radius: 6;");

            Label dLabel = new Label(denom + "円");
            dLabel.setStyle("-fx-font-weight: bold;");

            int initialCount = receivedCash.getOrDefault(denom, 0);
            Label countLabel = new Label(initialCount + "枚");
            countLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

            Button plusBtn = new Button("＋");
            plusBtn.setMinWidth(44);
            plusBtn.setOnAction(e -> {
                int c = receivedCash.get(denom) + 1;
                receivedCash.put(denom, c);
                countLabel.setText(c + "枚");
                updateJudgment(currentDrawer, currentTotalAmount);
            });

            Button minusBtn = new Button("－");
            minusBtn.setMinWidth(44);
            minusBtn.setOnAction(e -> {
                int c = receivedCash.get(denom);
                if (c > 0) {
                    receivedCash.put(denom, c - 1);
                    countLabel.setText((c - 1) + "枚");
                    updateJudgment(currentDrawer, currentTotalAmount);
                }
            });

            cell.getChildren().addAll(dLabel, plusBtn, countLabel, minusBtn);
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

        // 3枚目から戻ってきた場合も現在の入力値で判定を再表示する
        updateJudgment(currentDrawer, currentTotalAmount);

        // 3つのエリアを root に追加する
        root.getChildren().addAll(summaryBox, inputBox, judgeBox);

        // --- 4. 共通ポップアップ枠で表示（7金種が並ぶよう幅を780に設定） ---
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
                780, 620);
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

        // 左上：受取入力へ戻る / 右下：会計確定
        overlayManager.showModal(
                "お釣り返却の指示",
                root,
                "受取入力へ戻る", () -> showPaymentStep(),
                "お渡し完了・会計確定", () -> {
                    try {
                        // DBへ売上・明細・在庫減算・金種増減を一括保存
                        DatabaseManager.completeSale(
                                currentCart,
                                currentTotalAmount,
                                latestReceivedTotal,
                                changeAmount,
                                receivedCash,
                                latestResult.returnMap);
                        // 1枚目の画面を更新してポップアップを閉じる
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