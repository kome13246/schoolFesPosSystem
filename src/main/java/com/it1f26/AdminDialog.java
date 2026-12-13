package com.it1f26;

import java.sql.SQLException;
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
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public class AdminDialog {

    // 両替対応金種（10円〜1000円・昇順）
    private static final int[] EXCHANGE_DENOMINATIONS = { 10, 50, 100, 500, 1000 };
    private String currentStaffName = "";
    private String currentStaffId = "S00";

    public void show(ModalOverlayManager overlayManager, String staffId, String staffName, Runnable onUpdated) {
        this.currentStaffId = (staffId == null || staffId.isEmpty()) ? "S00" : staffId;
        this.currentStaffName = (staffName == null) ? "" : staffName;

        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Tab stockTab = new Tab("1. 材料の在庫補充", createStockTabContent());
        Tab soldOutTab = new Tab("2. 売り切れ管理", createSoldOutTabContent());
        Tab cashTab = new Tab("3. レジ現金・両替", createCashTabContent());
        Tab initTab = new Tab("4. データ初期化", createInitTabContent(onUpdated));

        tabPane.getTabs().addAll(stockTab, soldOutTab, cashTab, initTab);

        overlayManager.showModal(
                "店舗管理（売切・在庫補充・両替・初期化）",
                tabPane,
                "メイン画面に戻る", () -> {
                    if (onUpdated != null) {
                        onUpdated.run();
                    }
                    overlayManager.closeModal();
                },
                null, null,
                960, 700);
    }

    private VBox createStockTabContent() {
        VBox container = new VBox(10);
        container.setPadding(new Insets(16));

        Label desc = new Label("買い出しで追加した材料の「数量」と「追加費用（円）」を入力して確定してください（黒字計算に自動反映されます）。");
        desc.setStyle("-fx-font-size: 13px; -fx-text-fill: #555555;");

        Label totalExpenseLabel = new Label("現在の追加仕入れ費用 累計：" + DatabaseManager.getTotalAdditionalExpense() + "円");
        totalExpenseLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #D84315;");

        container.getChildren().addAll(desc, totalExpenseLabel);

        ListView<String> expenseHistoryList = new ListView<>();
        expenseHistoryList.setPrefHeight(120);
        expenseHistoryList.getItems().setAll(DatabaseManager.getExpenseLogs());

        List<DatabaseManager.IngredientItem> list = DatabaseManager.getIngredientList();
        for (DatabaseManager.IngredientItem ing : list) {
            HBox row = new HBox(10);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(10, 14, 10, 14));
            row.setStyle(
                    "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

            Label nameLabel = new Label(ing.name);
            nameLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            final int[] currentStock = { ing.stock };
            Label stockLabel = new Label("残り：" + currentStock[0]);
            stockLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-min-width: 85;");

            Button minus1Btn = new Button("-1");
            minus1Btn.setStyle("-fx-font-size: 12px;");
            minus1Btn.setOnAction(e -> {
                if (currentStock[0] > 0) {
                    DatabaseManager.addIngredientStock(ing.ingId, -1, currentStaffId);
                    currentStock[0]--;
                    stockLabel.setText("残り：" + currentStock[0]);
                }
            });

            Label qtyCaption = new Label("追加数:");
            qtyCaption.setStyle("-fx-font-size: 12px; -fx-text-fill: #555555;");

            final int[] addQty = { 0 };
            HBox qtyStepper = ModalOverlayManager.createNumberStepper(0, 52, val -> addQty[0] = val);

            Label costCaption = new Label("費用:");
            costCaption.setStyle("-fx-font-size: 12px; -fx-text-fill: #555555;");

            TextField costField = new TextField("0");
            costField.setPrefWidth(85);
            costField.setAlignment(Pos.CENTER_RIGHT);
            costField.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");
            costField.setTextFormatter(new TextFormatter<>(change -> {
                String newText = change.getControlNewText();
                return newText.matches("\\d{0,6}") ? change : null;
            }));
            costField.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
                if (!isFocused && costField.getText().isEmpty()) {
                    costField.setText("0");
                }
            });

            Label yenLabel = new Label("円");
            yenLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: bold;");

            Button commitBtn = new Button("補充確定");
            commitBtn.setStyle(
                    "-fx-background-color: #1E88E5; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 6 12;");
            commitBtn.setOnAction(e -> {
                int qty = addQty[0];
                int cost = costField.getText().isEmpty() ? 0 : Integer.parseInt(costField.getText());
                if (qty <= 0 && cost <= 0) {
                    Alert warn = new Alert(Alert.AlertType.WARNING);
                    warn.setTitle("入力不足");
                    warn.setHeaderText("追加数量または追加費用を入力してください");
                    warn.showAndWait();
                    return;
                }

                try {
                    DatabaseManager.addIngredientStockWithExpense(ing.ingId, qty, cost, currentStaffId);
                    currentStock[0] += qty;
                    stockLabel.setText("残り：" + currentStock[0]);

                    addQty[0] = 0;
                    ((TextField) qtyStepper.getChildren().get(1)).setText("0");
                    costField.setText("0");

                    totalExpenseLabel.setText(
                            "現在の追加仕入れ費用 累計：" + DatabaseManager.getTotalAdditionalExpense() + "円");
                    expenseHistoryList.getItems().setAll(DatabaseManager.getExpenseLogs());

                    Alert ok = new Alert(Alert.AlertType.INFORMATION);
                    ok.setTitle("補充完了");
                    ok.setHeaderText("「" + ing.name + "」の補充（+" + qty + "）と追加費用（" + cost + "円）を記録しました");
                    ok.showAndWait();
                } catch (SQLException ex) {
                    ex.printStackTrace();
                    Alert err = new Alert(Alert.AlertType.ERROR);
                    err.setTitle("記録エラー");
                    err.setHeaderText(ex.getMessage());
                    err.showAndWait();
                }
            });

            row.getChildren().addAll(
                    nameLabel, spacer, stockLabel, minus1Btn,
                    qtyCaption, qtyStepper, costCaption, costField, yenLabel, commitBtn);
            container.getChildren().add(row);
        }

        Label historyTitle = new Label("直近の材料補充・追加費用履歴：");
        historyTitle.setStyle("-fx-font-size: 13px; -fx-font-weight: bold;");
        container.getChildren().addAll(historyTitle, expenseHistoryList);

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
            row.setStyle(
                    "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

            Label nameLabel = new Label(item.name + "（" + item.price + "円）");
            nameLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            final boolean[] soldOut = { item.isSoldOut };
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
     * タブ3：レジ内現金の枚数修正・両替（10円〜1000円昇順・担当者記録付き）
     */
    private VBox createCashTabContent() {
        VBox container = new VBox(10);
        container.setPadding(new Insets(16));

        Label staffLabel = new Label("両替を行った人（必須）：");
        staffLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        TextField staffField = new TextField("");
        staffField.setPromptText("両替を行った人の氏名");
        staffField.setPrefWidth(220);

        HBox staffBox = new HBox(10, staffLabel, staffField);
        staffBox.setAlignment(Pos.CENTER_LEFT);

        Map<Integer, Integer> initialDrawer = DatabaseManager.getCashDrawer();
        Map<Integer, Integer> editingDrawer = new LinkedHashMap<>(initialDrawer);

        final int[] initialTotal = { calcTotal(initialDrawer) };
        Label beforeLabel = new Label("変更前のレジ内合計：" + initialTotal[0] + "円");
        beforeLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: bold;");

        Label afterLabel = new Label("変更後のレジ内合計：" + initialTotal[0] + "円（差額：0円）");
        afterLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #2E7D32;");

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);
        grid.setAlignment(Pos.CENTER_LEFT);

        int col = 0;
        for (int denom : EXCHANGE_DENOMINATIONS) {
            VBox cell = new VBox(6);
            cell.setAlignment(Pos.CENTER);
            cell.setPadding(new Insets(8, 12, 8, 12));
            cell.setStyle(
                    "-fx-background-color: white; -fx-border-color: #DCE1E7; -fx-border-radius: 6; -fx-background-radius: 6;");

            Label dLabel = new Label(denom + "円");
            dLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");

            int initialCount = editingDrawer.getOrDefault(denom, 0);
            HBox stepper = ModalOverlayManager.createNumberStepper(initialCount, 58, newCount -> {
                editingDrawer.put(denom, newCount);
                updateDiffLabel(initialTotal[0], editingDrawer, afterLabel);
            });

            cell.getChildren().addAll(dLabel, stepper);
            grid.add(cell, col, 0);
            col++;
        }

        Label historyTitle = new Label("直近の両替履歴：");
        historyTitle.setStyle("-fx-font-size: 13px; -fx-font-weight: bold;");
        ListView<String> historyList = new ListView<>();
        historyList.setPrefHeight(120);
        historyList.getItems().setAll(DatabaseManager.getExchangeLogs());

        Button saveBtn = new Button("この内容で両替・現金更新を確定する");
        saveBtn.setStyle(
                "-fx-background-color: #1E88E5; -fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold; -fx-padding: 8 18;");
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
                DatabaseManager.StaffMember execStaff = DatabaseManager.findOrCreateStaff(staffName);
                DatabaseManager.updateCashDrawer(editingDrawer, execStaff.staffId);

                initialTotal[0] = calcTotal(editingDrawer);
                beforeLabel.setText("変更前のレジ内合計：" + initialTotal[0] + "円");
                updateDiffLabel(initialTotal[0], editingDrawer, afterLabel);
                historyList.getItems().setAll(DatabaseManager.getExchangeLogs());

                Alert ok = new Alert(Alert.AlertType.INFORMATION);
                ok.setTitle("記録完了");
                ok.setHeaderText("担当者「" + execStaff.name + "」の両替記録を保存しました！");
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

    /**
     * タブ4：業務スプレッドシートからの初期値読み込み・システム初期化
     */
    private VBox createInitTabContent(Runnable onUpdated) {
        VBox container = new VBox(12);
        container.setPadding(new Insets(16));

        VBox warnBox = new VBox(6);
        warnBox.setPadding(new Insets(12, 16, 12, 16));
        warnBox.setStyle(
                "-fx-background-color: #FEF2F2; -fx-background-radius: 8; -fx-border-color: #FCA5A5; -fx-border-radius: 8;");

        Label warnTitle = new Label("【注意】業務スプレッドシートからの初期値読み込み・データ初期化");
        warnTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #B91C1C;");

        Label warnDesc = new Label(
                "・これまでの売上、入出金、両替、材料補充、シフト点検の各ログをすべて消去します。\n" +
                "・商品マスタ、初期材料在庫、初期準備金をスプレッドシートの初期値に戻します。\n" +
                "・初期化の実行履歴（init_log）は消去されずに残ります。");
        warnDesc.setStyle("-fx-font-size: 13px; -fx-text-fill: #7F1D1D;");
        warnBox.getChildren().addAll(warnTitle, warnDesc);

        // 担当者名・管理者パスワード入力フォーム
        GridPane formGrid = new GridPane();
        formGrid.setHgap(12);
        formGrid.setVgap(10);
        formGrid.setPadding(new Insets(12, 16, 12, 16));
        formGrid.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        Label staffLabel = new Label("初期化を行う担当者名（必須）：");
        staffLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");
        TextField staffField = new TextField("");
        staffField.setPromptText("例：山田 太郎");
        staffField.setPrefWidth(240);

        Label passLabel = new Label("管理者パスワード（必須）：");
        passLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");
        PasswordField passField = new PasswordField();
        passField.setPromptText("admin_password を入力");
        passField.setPrefWidth(240);

        formGrid.add(staffLabel, 0, 0);
        formGrid.add(staffField, 1, 0);
        formGrid.add(passLabel, 0, 1);
        formGrid.add(passField, 1, 1);

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(24, 24);
        Label loadingLabel = new Label("スプレッドシートとローカルDBを初期化中...");
        loadingLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #1E88E5;");
        HBox loadingBox = new HBox(10, spinner, loadingLabel);
        loadingBox.setAlignment(Pos.CENTER_LEFT);
        loadingBox.setVisible(false);
        loadingBox.setManaged(false);

        Label historyTitle = new Label("初期化実行ログ（消去対象外）：");
        historyTitle.setStyle("-fx-font-size: 13px; -fx-font-weight: bold;");
        ListView<String> initHistoryList = new ListView<>();
        initHistoryList.setPrefHeight(130);
        initHistoryList.getItems().setAll(DatabaseManager.getInitLogs());

        Button execInitBtn = new Button("初期値を読み込んでシステムを初期化する");
        execInitBtn.setStyle(
                "-fx-background-color: #DC2626; -fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold; -fx-padding: 10 20; -fx-cursor: hand;");

        execInitBtn.setOnAction(e -> {
            String execName = staffField.getText().trim();
            String inputPass = passField.getText().trim();

            if (execName.isEmpty()) {
                Alert warn = new Alert(Alert.AlertType.WARNING);
                warn.setTitle("入力不足");
                warn.setHeaderText("初期化を行う担当者名を入力してください");
                warn.showAndWait();
                return;
            }

            if (!DatabaseManager.verifyAdminPassword(inputPass)) {
                Alert warn = new Alert(Alert.AlertType.ERROR);
                warn.setTitle("認証エラー");
                warn.setHeaderText("管理者パスワードが正しくありません");
                warn.setContentText("config シートの admin_password を確認して再入力してください。");
                warn.showAndWait();
                return;
            }

            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
            confirm.setTitle("初期化の最終確認");
            confirm.setHeaderText("本当にすべての売上・入出金ログを消去して初期化しますか？");
            confirm.setContentText("実行担当者：" + execName + "\n※この操作は取り消せません。");

            Optional<ButtonType> res = confirm.showAndWait();
            if (res.isEmpty() || res.get() != ButtonType.OK) {
                return;
            }

            execInitBtn.setDisable(true);
            staffField.setDisable(true);
            passField.setDisable(true);
            loadingBox.setVisible(true);
            loadingBox.setManaged(true);

            CompletableFuture.runAsync(() -> {
                try {
                    DatabaseManager.executeSystemInitialization(execName);
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            }).whenComplete((v, ex) -> Platform.runLater(() -> {
                execInitBtn.setDisable(false);
                staffField.setDisable(false);
                passField.setDisable(false);
                loadingBox.setVisible(false);
                loadingBox.setManaged(false);

                if (ex != null) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    cause.printStackTrace();
                    Alert err = new Alert(Alert.AlertType.ERROR);
                    err.setTitle("初期化エラー");
                    err.setHeaderText("初期化処理に失敗しました");
                    err.setContentText(cause.getMessage());
                    err.showAndWait();
                    return;
                }

                passField.clear();
                initHistoryList.getItems().setAll(DatabaseManager.getInitLogs());

                if (onUpdated != null) {
                    onUpdated.run();
                }

                Alert ok = new Alert(Alert.AlertType.INFORMATION);
                ok.setTitle("初期化完了");
                ok.setHeaderText("スプレッドシートの初期値を読み込み、システムを初期化しました");
                ok.setContentText("初期化実行ログに「" + execName + "」の実行記録を保存しました。");
                ok.showAndWait();
            }));
        });

        container.getChildren().addAll(warnBox, formGrid, execInitBtn, loadingBox, historyTitle, initHistoryList);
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