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
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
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
        Tab cashlessTab = new Tab("5. キャッシュレス連携", createCashlessTabContent());

        tabPane.getTabs().addAll(stockTab, soldOutTab, cashTab, initTab, cashlessTab);

        overlayManager.showModal(
                "店舗管理（売切・在庫補充・両替・初期化・キャッシュレス）",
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

    /**
     * タブ5：キャッシュレス連携（Square POS API ＋ Tailscale Serve ＋ iPhone Tap to Pay）
     */
    private ScrollPane createCashlessTabContent() {
        CashlessBridgeServer bridge = CashlessBridgeServer.getInstance();
        CashlessConfig cfg = CashlessConfig.load();

        VBox container = new VBox(12);
        container.setPadding(new Insets(16));

        String cardStyle = "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;";

        // --- 1. 稼働状態 ---
        VBox statusCard = new VBox(8);
        statusCard.setPadding(new Insets(12, 16, 12, 16));
        statusCard.setStyle(cardStyle);

        Label statusTitle = new Label("連携サーバーの状態");
        statusTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");

        Label serverStatusLabel = new Label();
        Label phoneStatusLabel = new Label();
        Label configFileLabel = new Label("設定ファイル：" + CashlessConfig.getConfigFilePath());
        configFileLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        configFileLabel.setWrapText(true);

        Runnable refreshStatus = () -> {
            if (bridge.isRunning()) {
                serverStatusLabel.setText("● 連携サーバー稼働中（http://127.0.0.1:" + bridge.getConfig().bridgePort + "）");
                serverStatusLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #15803D;");
            } else {
                String reason = bridge.getLastStartupError();
                serverStatusLabel.setText("● 連携サーバー停止中" + (reason == null || reason.isBlank() ? "" : "（理由：" + reason + "）"));
                serverStatusLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");
            }
            var devices = bridge.getConnectedDevices();
            phoneStatusLabel.setWrapText(true);
            if (!devices.isEmpty()) {
                String names = String.join(", ", devices.stream().map(CashlessBridgeServer.ConnectedDevice::deviceName).toList());
                phoneStatusLabel.setText("● iPhone 接続中（" + devices.size() + "台：" + names + "）");
                phoneStatusLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #15803D;");
            } else {
                phoneStatusLabel.setText("● iPhone 未接続（0台） （iPhone の Safari で下記③の連携URLを開いてください）");
                phoneStatusLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #B45309;");
            }
        };
        refreshStatus.run();

        Button refreshBtn = new Button("状態を更新");
        refreshBtn.setStyle("-fx-font-size: 12px; -fx-font-weight: bold;");
        refreshBtn.setOnAction(e -> refreshStatus.run());

        Region statusSpacer = new Region();
        HBox.setHgrow(statusSpacer, Priority.ALWAYS);
        HBox statusHeader = new HBox(10, statusTitle, statusSpacer, refreshBtn);
        statusHeader.setAlignment(Pos.CENTER_LEFT);

        statusCard.getChildren().addAll(statusHeader, serverStatusLabel, phoneStatusLabel, configFileLabel);

        // --- 2. 設定フォーム ---
        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(10);
        form.setPadding(new Insets(12, 16, 12, 16));
        form.setStyle(cardStyle);
        ColumnConstraints labelCol = new ColumnConstraints();
        labelCol.setMinWidth(210);
        ColumnConstraints fieldCol = new ColumnConstraints();
        fieldCol.setHgrow(Priority.ALWAYS);
        form.getColumnConstraints().addAll(labelCol, fieldCol);

        Label formTitle = new Label("Square / Tailscale 設定");
        formTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        form.add(formTitle, 0, 0, 2, 1);

        TextField appIdField = new TextField(cfg.squareApplicationId);
        appIdField.setPromptText("sq0idp-xxxxxxxxxxxxxxxxxxxxxx");
        form.add(formLabel("Square Application ID"), 0, 1);
        form.add(appIdField, 1, 1);

        TextField urlField = new TextField(cfg.publicBaseUrl);
        urlField.setPromptText("https://my-pc.tailxxxx.ts.net");
        HBox.setHgrow(urlField, Priority.ALWAYS);
        Button detectBtn = new Button("Tailscale URL 自動取得");
        detectBtn.setStyle("-fx-font-size: 12px; -fx-font-weight: bold;");
        ProgressIndicator detectSpinner = new ProgressIndicator();
        detectSpinner.setPrefSize(20, 20);
        detectSpinner.setVisible(false);
        detectSpinner.setManaged(false);
        HBox urlRow = new HBox(8, urlField, detectBtn, detectSpinner);
        urlRow.setAlignment(Pos.CENTER_LEFT);
        form.add(formLabel("Tailscale HTTPS URL"), 0, 2);
        form.add(urlRow, 1, 2);

        TextField portField = new TextField(String.valueOf(cfg.bridgePort));
        portField.setPrefWidth(100);
        portField.setMaxWidth(100);
        portField.setTextFormatter(new TextFormatter<>(change ->
                change.getControlNewText().matches("\\d{0,5}") ? change : null));
        form.add(formLabel("待ち受けポート（既定 8765）"), 0, 3);
        form.add(portField, 1, 3);

        TextField tenderField = new TextField(cfg.tenderTypes);
        tenderField.setPromptText("CREDIT_CARD（複数はカンマ区切り 例：CREDIT_CARD,PAYPAY）");
        form.add(formLabel("対応決済種別"), 0, 4);
        form.add(tenderField, 1, 4);

        CheckBox skipReceiptCheck = new CheckBox("レシート選択画面をスキップ (skip_receipt)");
        skipReceiptCheck.setSelected(cfg.skipReceipt);
        CheckBox autoReturnCheck = new CheckBox("決済後に自動でSafariへ戻る (auto_return)");
        autoReturnCheck.setSelected(cfg.autoReturn);
        VBox optionBox = new VBox(6, skipReceiptCheck, autoReturnCheck);
        form.add(formLabel("オプション"), 0, 5);
        form.add(optionBox, 1, 5);

        Button saveBtn = new Button("設定を保存して連携サーバーを再起動");
        saveBtn.setStyle(
                "-fx-background-color: #1E88E5; -fx-text-fill: white; -fx-font-size: 14px; -fx-font-weight: bold; -fx-padding: 8 18; -fx-cursor: hand;");
        form.add(saveBtn, 1, 6);

        // --- 3. セットアップ補助 ---
        VBox setupCard = new VBox(8);
        setupCard.setPadding(new Insets(12, 16, 12, 16));
        setupCard.setStyle(cardStyle);

        Label setupTitle = new Label("セットアップ補助（コピーして使用）");
        setupTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");

        TextField serveCmdField = readOnlyField();
        TextField callbackField = readOnlyField();
        TextField mobileUrlField = readOnlyField();

        // 現在の保存済み設定を保持（トークン再発行時に参照）
        CashlessConfig[] savedCfg = { cfg };

        Runnable refreshSetupTexts = () -> {
            CashlessConfig c = savedCfg[0];
            serveCmdField.setText(c.getTailscaleServeCommand());
            callbackField.setText(c.getCallbackUrl().isEmpty()
                    ? "（Tailscale HTTPS URL を保存すると表示されます）"
                    : c.getCallbackUrl());
            mobileUrlField.setText(c.getMobileBridgeUrl());
        };
        refreshSetupTexts.run();

        Button regenTokenBtn = new Button("トークン再発行");
        regenTokenBtn.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #B91C1C;");
        regenTokenBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
            confirm.setTitle("トークン再発行の確認");
            confirm.setHeaderText("iPhone 連携用トークンを再発行しますか？");
            confirm.setContentText("再発行すると、現在接続中の iPhone は新しい連携URLを開き直すまで接続できなくなります。");
            Optional<ButtonType> res = confirm.showAndWait();
            if (res.isEmpty() || res.get() != ButtonType.OK) {
                return;
            }
            try {
                CashlessConfig c = CashlessConfig.load();
                c.bridgeToken = CashlessConfig.generateToken(16);
                c.save();
                bridge.reloadAndRestart();
                savedCfg[0] = c;
                refreshSetupTexts.run();
                refreshStatus.run();
                showInfo("トークン再発行完了", "新しい iPhone 連携URLを発行しました", "iPhone の Safari で③のURLを開き直してください。");
            } catch (Exception ex) {
                ex.printStackTrace();
                showError("保存エラー", "トークンの保存に失敗しました", ex.getMessage());
            }
        });

        setupCard.getChildren().addAll(
                setupTitle,
                setupRow("① PC側 Tailscale Serve コマンド（PCのターミナルで1回実行・設定は再起動後も保持）", serveCmdField),
                setupRow("② Square Developer Console に登録する Web Callback URL", callbackField),
                setupRow("③ iPhone Safari で開く連携URL（ホーム画面に追加推奨）", mobileUrlField, regenTokenBtn));

        Label note = new Label("※Square Developer Console → Point of Sale API で iOS の Web Callback URL に②を登録してください。"
                + "\n※Tailscale Serve は Tailnet 内（同じ Tailscale アカウントの端末）だけに公開されます。iPhone にも Tailscale を入れて接続してください。"
                + "\n※Tailscale 管理画面で MagicDNS と HTTPS Certificates を有効にしておく必要があります。");
        note.setWrapText(true);
        note.setStyle("-fx-font-size: 12px; -fx-text-fill: #475569;");
        setupCard.getChildren().add(note);

        // --- イベント ---
        detectBtn.setOnAction(e -> {
            detectBtn.setDisable(true);
            detectSpinner.setVisible(true);
            detectSpinner.setManaged(true);
            CompletableFuture.supplyAsync(CashlessConfig::detectTailscaleHttpsUrl)
                    .whenComplete((url, ex) -> Platform.runLater(() -> {
                        detectBtn.setDisable(false);
                        detectSpinner.setVisible(false);
                        detectSpinner.setManaged(false);
                        if (ex == null && url != null && !url.isBlank()) {
                            urlField.setText(url);
                            showInfo("自動取得完了", "Tailscale HTTPS URL を取得しました", url
                                    + "\n\n「設定を保存して連携サーバーを再起動」で保存してください。");
                        } else {
                            showError("自動取得失敗", "Tailscale の URL を取得できませんでした",
                                    "Tailscale がインストール・ログイン済みで起動しているか確認してください。"
                                            + "\n（tailscale status --json の Self.DNSName を参照しています）");
                        }
                    }));
        });

        saveBtn.setOnAction(e -> {
            String appId = appIdField.getText() == null ? "" : appIdField.getText().trim();
            String url = CashlessConfig.normalizeBaseUrl(urlField.getText());
            String portText = portField.getText() == null ? "" : portField.getText().trim();
            String tenders = tenderField.getText() == null ? "" : tenderField.getText().trim();

            List<String> errors = new java.util.ArrayList<>();
            if (!appId.isEmpty() && !appId.startsWith("sq0idp-") && !appId.startsWith("sandbox-sq0idb-")) {
                errors.add("・Square Application ID は「sq0idp-」で始まる値を入力してください。");
            }
            if (!url.isEmpty() && !url.matches("https://[A-Za-z0-9.-]+(:\\d+)?")) {
                errors.add("・Tailscale HTTPS URL は「https://ホスト名」の形式で入力してください（末尾のパスは不要です）。");
            }
            int port = -1;
            try {
                port = Integer.parseInt(portText);
            } catch (NumberFormatException ex) {
                // 下でエラー表示
            }
            if (port < 1024 || port > 65535) {
                errors.add("・待ち受けポートは 1024〜65535 の数値を入力してください。");
            }
            if (!tenders.isEmpty() && !tenders.matches("[A-Za-z_]+(\\s*,\\s*[A-Za-z_]+)*")) {
                errors.add("・対応決済種別は英大文字のカンマ区切りで入力してください（例：CREDIT_CARD）。");
            }
            if (!errors.isEmpty()) {
                showError("入力エラー", "設定内容を確認してください", String.join("\n", errors));
                return;
            }

            try {
                CashlessConfig c = CashlessConfig.load();
                c.squareApplicationId = appId;
                c.publicBaseUrl = url;
                c.bridgePort = port;
                c.tenderTypes = tenders.isEmpty() ? "CREDIT_CARD" : tenders.toUpperCase().replaceAll("\\s+", "");
                c.skipReceipt = skipReceiptCheck.isSelected();
                c.autoReturn = autoReturnCheck.isSelected();
                c.save();
                bridge.reloadAndRestart();
                savedCfg[0] = c;
                tenderField.setText(c.tenderTypes);
                urlField.setText(c.publicBaseUrl);
                refreshSetupTexts.run();
                refreshStatus.run();

                if (bridge.isRunning()) {
                    String warn = c.isSquareReady() ? ""
                            : "\n\n※Square Application ID と Tailscale HTTPS URL の両方を設定すると iPhone から決済できます。";
                    showInfo("保存完了", "設定を保存し、連携サーバーを再起動しました",
                            "待ち受け：http://127.0.0.1:" + c.bridgePort
                                    + "\nポートを変更した場合は①の Tailscale Serve コマンドを再実行してください。" + warn);
                } else {
                    showError("起動エラー", "設定は保存しましたが、連携サーバーを起動できませんでした",
                            bridge.getLastStartupError() + "\n別のポート番号を指定してください。");
                }
            } catch (Exception ex) {
                ex.printStackTrace();
                showError("保存エラー", "設定の保存に失敗しました", ex.getMessage());
            }
        });

        container.getChildren().addAll(statusCard, form, setupCard);

        ScrollPane scroll = new ScrollPane(container);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: #F4F6F9;");
        return scroll;
    }

    private static Label formLabel(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-size: 13px; -fx-font-weight: bold;");
        return l;
    }

    private static TextField readOnlyField() {
        TextField f = new TextField();
        f.setEditable(false);
        f.setStyle("-fx-font-family: 'Consolas', 'Menlo', monospace; -fx-font-size: 12px; -fx-background-color: #F8FAFC;");
        HBox.setHgrow(f, Priority.ALWAYS);
        return f;
    }

    private static VBox setupRow(String caption, TextField field, Button... extraButtons) {
        Label cap = new Label(caption);
        cap.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #334155;");
        Button copyBtn = new Button("コピー");
        copyBtn.setStyle("-fx-font-size: 12px;");
        copyBtn.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(field.getText());
            Clipboard.getSystemClipboard().setContent(content);
            copyBtn.setText("コピー済み");
        });
        field.textProperty().addListener((obs, o, n) -> copyBtn.setText("コピー"));
        HBox row = new HBox(8, field, copyBtn);
        row.getChildren().addAll(extraButtons);
        row.setAlignment(Pos.CENTER_LEFT);
        return new VBox(4, cap, row);
    }

    private static void showInfo(String title, String header, String content) {
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setTitle(title);
        a.setHeaderText(header);
        a.setContentText(content);
        a.showAndWait();
    }

    private static void showError(String title, String header, String content) {
        Alert a = new Alert(Alert.AlertType.ERROR);
        a.setTitle(title);
        a.setHeaderText(header);
        a.setContentText(content);
        a.showAndWait();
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