package com.it1f26;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

public class AdminDialog {

    private static final int[] DENOMINATIONS = {10000, 5000, 1000, 500, 100, 50, 10};

    public void show(Runnable onUpdated) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.setTitle("管理メニュー（在庫補充・売切解除・両替）");

        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Tab stockTab = new Tab("1. 材料の在庫補充", createStockTabContent());
        Tab soldOutTab = new Tab("2. 売り切れ管理", createSoldOutTabContent());
        Tab cashTab = new Tab("3. レジ現金・両替", createCashTabContent());

        tabPane.getTabs().addAll(stockTab, soldOutTab, cashTab);

        Button closeBtn = new Button("閉じる（メイン画面に反映）");
        closeBtn.setStyle("-fx-background-color: #455A64; -fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold; -fx-padding: 10 20 10 20;");
        closeBtn.setOnAction(e -> {
            onUpdated.run();
            dialog.close();
        });

        HBox bottomBar = new HBox(closeBtn);
        bottomBar.setAlignment(Pos.CENTER_RIGHT);
        bottomBar.setPadding(new Insets(12, 16, 12, 16));

        VBox root = new VBox(tabPane, bottomBar);
        VBox.setVgrow(tabPane, Priority.ALWAYS);
        root.setStyle("-fx-background-color: #F4F6F9;");

        dialog.setOnCloseRequest(e -> onUpdated.run());
        dialog.setScene(new Scene(root, 700, 560));
        dialog.showAndWait();
    }

    private VBox createStockTabContent() {
        VBox container = new VBox(12);
        container.setPadding(new Insets(16));

        Label desc = new Label("買い出しで追加した材料の数量を足せます（ボタンを押すと即座にDB・シートへ反映されます）。");
        desc.setStyle("-fx-font-size: 13px; -fx-text-fill: #555555;");
        container.getChildren().add(desc);

        List<DatabaseManager.IngredientItem> list = DatabaseManager.getIngredientList();
        for (DatabaseManager.IngredientItem ing : list) {
            HBox row = new HBox(12);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(12, 16, 12, 16));
            row.setStyle("-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

            Label nameLabel = new Label(ing.name);
            nameLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            final int[] currentStock = {ing.stock};
            Label stockLabel = new Label("残り：" + currentStock[0]);
            stockLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-min-width: 90;");

            Button minus1Btn = new Button("-1");
            minus1Btn.setOnAction(e -> {
                if (currentStock[0] > 0) {
                    DatabaseManager.addIngredientStock(ing.ingId, -1);
                    currentStock[0]--;
                    stockLabel.setText("残り：" + currentStock[0]);
                }
            });

            Button plus1Btn = new Button("+1");
            plus1Btn.setOnAction(e -> {
                DatabaseManager.addIngredientStock(ing.ingId, 1);
                currentStock[0]++;
                stockLabel.setText("残り：" + currentStock[0]);
            });

            Button plus10Btn = new Button("+10");
            plus10Btn.setStyle("-fx-background-color: #E3F2FD; -fx-text-fill: #1565C0; -fx-font-weight: bold;");
            plus10Btn.setOnAction(e -> {
                DatabaseManager.addIngredientStock(ing.ingId, 10);
                currentStock[0] += 10;
                stockLabel.setText("残り：" + currentStock[0]);
            });

            row.getChildren().addAll(nameLabel, spacer, stockLabel, minus1Btn, plus1Btn, plus10Btn);
            container.getChildren().add(row);
        }

        return container;
    }

    private VBox createSoldOutTabContent() {
        VBox container = new VBox(12);
        container.setPadding(new Insets(16));

        Label desc = new Label("誤って「売切」にした商品を販売中に戻せます。");
        desc.setStyle("-fx-font-size: 13px; -fx-text-fill: #555555;");
        container.getChildren().add(desc);

        List<DatabaseManager.MenuItem> items = DatabaseManager.getMenuList();
        for (DatabaseManager.MenuItem item : items) {
            HBox row = new HBox(12);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(12, 16, 12, 16));
            row.setStyle("-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

            Label nameLabel = new Label(item.name + "（" + item.price + "円）");
            nameLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            final boolean[] soldOut = {item.isSoldOut};
            Label statusLabel = new Label(soldOut[0] ? "現在：売切済" : "現在：販売中");
            statusLabel.setStyle(soldOut[0]
                    ? "-fx-font-weight: bold; -fx-text-fill: #C62828;"
                    : "-fx-font-weight: bold; -fx-text-fill: #2E7D32;");

            Button toggleBtn = new Button(soldOut[0] ? "売り切れを解除する" : "売り切れにする");
            toggleBtn.setStyle(soldOut[0]
                    ? "-fx-background-color: #E8F5E9; -fx-text-fill: #2E7D32; -fx-font-weight: bold;"
                    : "-fx-background-color: #FFEBEE; -fx-text-fill: #C62828; -fx-font-weight: bold;");

            toggleBtn.setOnAction(e -> {
                if (soldOut[0]) {
                    DatabaseManager.cancelSoldOut(item.itemId);
                    soldOut[0] = false;
                } else {
                    DatabaseManager.markSoldOut(item.itemId);
                    soldOut[0] = true;
                }
                statusLabel.setText(soldOut[0] ? "現在：売切済" : "現在：販売中");
                statusLabel.setStyle(soldOut[0]
                        ? "-fx-font-weight: bold; -fx-text-fill: #C62828;"
                        : "-fx-font-weight: bold; -fx-text-fill: #2E7D32;");
                toggleBtn.setText(soldOut[0] ? "売り切れを解除する" : "売り切れにする");
                toggleBtn.setStyle(soldOut[0]
                        ? "-fx-background-color: #E8F5E9; -fx-text-fill: #2E7D32; -fx-font-weight: bold;"
                        : "-fx-background-color: #FFEBEE; -fx-text-fill: #C62828; -fx-font-weight: bold;");
            });

            row.getChildren().addAll(nameLabel, spacer, statusLabel, toggleBtn);
            container.getChildren().add(row);
        }

        return container;
    }

    /**
     * タブ3：レジ内現金の枚数修正・両替（担当者記録＆履歴表示付き）
     */
    private VBox createCashTabContent() {
        VBox container = new VBox(10);
        container.setPadding(new Insets(16));

        // 担当者入力欄
        Label staffLabel = new Label("両替を行った人（必須）：");
        staffLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        TextField staffField = new TextField();
        staffField.setPromptText("例：山田（レジ担当）");
        staffField.setPrefWidth(220);

        HBox staffBox = new HBox(10, staffLabel, staffField);
        staffBox.setAlignment(Pos.CENTER_LEFT);

        Map<Integer, Integer> initialDrawer = DatabaseManager.getCashDrawer();
        Map<Integer, Integer> editingDrawer = new LinkedHashMap<>(initialDrawer);

        final int[] initialTotal = {calcTotal(initialDrawer)};
        Label beforeLabel = new Label("変更前のレジ内合計：" + initialTotal[0] + "円");
        beforeLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: bold;");

        Label afterLabel = new Label("変更後のレジ内合計：" + initialTotal[0] + "円（差額：0円）");
        afterLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #2E7D32;");

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);

        int col = 0;
        for (int denom : DENOMINATIONS) {
            VBox cell = new VBox(4);
            cell.setAlignment(Pos.CENTER);
            cell.setPadding(new Insets(6));
            cell.setStyle("-fx-background-color: white; -fx-border-color: #DCE1E7; -fx-border-radius: 6; -fx-background-radius: 6;");

            Label dLabel = new Label(denom + "円");
            dLabel.setStyle("-fx-font-weight: bold;");

            Label countLabel = new Label(editingDrawer.getOrDefault(denom, 0) + "枚");
            countLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

            Button plusBtn = new Button("＋");
            plusBtn.setMinWidth(42);
            plusBtn.setOnAction(e -> {
                int next = editingDrawer.getOrDefault(denom, 0) + 1;
                editingDrawer.put(denom, next);
                countLabel.setText(next + "枚");
                updateDiffLabel(initialTotal[0], editingDrawer, afterLabel);
            });

            Button minusBtn = new Button("－");
            minusBtn.setMinWidth(42);
            minusBtn.setOnAction(e -> {
                int curr = editingDrawer.getOrDefault(denom, 0);
                if (curr > 0) {
                    editingDrawer.put(denom, curr - 1);
                    countLabel.setText((curr - 1) + "枚");
                    updateDiffLabel(initialTotal[0], editingDrawer, afterLabel);
                }
            });

            cell.getChildren().addAll(dLabel, plusBtn, countLabel, minusBtn);
            grid.add(cell, col, 0);
            col++;
        }

        // 直近の両替履歴リスト
        Label historyTitle = new Label("直近の両替履歴：");
        historyTitle.setStyle("-fx-font-size: 13px; -fx-font-weight: bold;");
        ListView<String> historyList = new ListView<>();
        historyList.setPrefHeight(110);
        historyList.getItems().setAll(DatabaseManager.getExchangeLogs());

        Button saveBtn = new Button("この内容で両替・現金更新を確定する");
        saveBtn.setStyle("-fx-background-color: #1E88E5; -fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold; -fx-padding: 8 18 8 18;");
        saveBtn.setOnAction(e -> {
            String staffName = staffField.getText().trim();
            if (staffName.isEmpty()) {
                Alert warn = new Alert(Alert.AlertType.WARNING);
                warn.setTitle("入力不足");
                warn.setHeaderText("両替を行った人の名前を入力してください");
                warn.showAndWait();
                return;
            }

            try {
                DatabaseManager.updateCashDrawer(editingDrawer, staffName);

                // 確定後の状態を基準に更新し、履歴リストを再読み込み
                initialTotal[0] = calcTotal(editingDrawer);
                beforeLabel.setText("変更前のレジ内合計：" + initialTotal[0] + "円");
                updateDiffLabel(initialTotal[0], editingDrawer, afterLabel);
                historyList.getItems().setAll(DatabaseManager.getExchangeLogs());

                Alert ok = new Alert(Alert.AlertType.INFORMATION);
                ok.setTitle("記録完了");
                ok.setHeaderText("担当者「" + staffName + "」の両替記録を保存しました！");
                ok.showAndWait();
            } catch (SQLException ex) {
                Alert err = new Alert(Alert.AlertType.ERROR);
                err.setTitle("更新エラー");
                err.setHeaderText(ex.getMessage());
                err.showAndWait();
            }
        });

        container.getChildren().addAll(staffBox, beforeLabel, afterLabel, grid, saveBtn, historyTitle, historyList);
        return container;
    }

    private int calcTotal(Map<Integer, Integer> drawer) {
        int sum = 0;
        for (Map.Entry<Integer, Integer> e : drawer.entrySet()) {
            sum += e.getKey() * e.getValue();
        }
        return sum;
    }

    private void updateDiffLabel(int initialTotal, Map<Integer, Integer> editingDrawer, Label afterLabel) {
        int currentTotal = calcTotal(editingDrawer);
        int diff = currentTotal - initialTotal;
        String diffText = (diff > 0 ? "+" : "") + diff + "円";
        afterLabel.setText("変更後のレジ内合計：" + currentTotal + "円（差額：" + diffText + "）");
        afterLabel.setStyle(diff == 0
                ? "-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #2E7D32;"
                : "-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #E65100;");
    }
}