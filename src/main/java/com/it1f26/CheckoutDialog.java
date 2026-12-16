package com.it1f26;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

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
        cashlessBtn.setOnAction(e -> {
            var devices = CashlessBridgeServer.getInstance().getConnectedDevices();
            if (devices.isEmpty()) {
                showCashlessStep("", "");
            } else if (devices.size() == 1) {
                var device = devices.getFirst();
                showCashlessStep(device.deviceId(), device.deviceName());
            } else {
                showCashlessDeviceSelectStep();
            }
        });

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

    private void showCashlessDeviceSelectStep() {
        VBox list = new VBox(12);
        list.setPadding(new Insets(8));
        var devices = CashlessBridgeServer.getInstance().getConnectedDevices();
        if (devices.isEmpty()) {
            list.getChildren().add(new Label("iPhoneで連携画面を開いてから、端末一覧を更新してください。"));
        }
        for (var device : devices) {
            Button send = new Button(device.deviceName() + "　● 接続中");
            send.setMnemonicParsing(false);
            send.setMaxWidth(Double.MAX_VALUE);
            send.setMinHeight(66);
            send.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-background-color: #DCFCE7;"
                    + " -fx-text-fill: #166534; -fx-background-radius: 10; -fx-cursor: hand;");
            send.setOnAction(e -> showCashlessStep(device.deviceId(), device.deviceName()));
            list.getChildren().add(send);
        }
        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        overlayManager.showModal("決済の送信先を選択", scroll, "受取入力へ戻る", this::showPaymentStep,
                "端末一覧を更新", this::showCashlessDeviceSelectStep, 640, 500);
    }

    /**
     * 3枚目（分岐）：キャッシュレス決済（iPhoneへ自動送信 → Square Tap to Pay → コールバック自動確定）
     */
    private void showCashlessStep(String targetDeviceId, String targetDeviceName) {
        CashlessBridgeServer bridge = CashlessBridgeServer.getInstance();
        CashlessConfig cfg = bridge.getConfig();

        VBox root = new VBox(14);
        root.setPadding(new Insets(12));
        root.setStyle("-fx-background-color: #F4F6F9;");

        // --- 上段：合計金額 ＋ iPhone接続ステータスバッジ ---
        Label header = new Label("お支払い合計：" + currentTotalAmount + "円");
        header.setStyle("-fx-font-size: 26px; -fx-font-weight: bold; -fx-text-fill: #1E88E5;");

        Label phoneBadge = new Label();
        Runnable refreshBadge = () -> updatePhoneBadge(phoneBadge, bridge.getConnectedDevices().stream()
                .anyMatch(d -> targetDeviceId.isEmpty() || targetDeviceId.equals(d.deviceId())));
        refreshBadge.run();

        Region headerSpacer = new Region();
        HBox.setHgrow(headerSpacer, Priority.ALWAYS);
        HBox headerRow = new HBox(12, header, headerSpacer, phoneBadge);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        // --- 送信・決済ステータスカード ---
        VBox statusBox = new VBox(10);
        statusBox.setPadding(new Insets(16));
        statusBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(28, 28);

        Label statusTitle = new Label("iPhoneへ金額データを送信しました");
        statusTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");

        HBox statusHeader = new HBox(10, spinner, statusTitle);
        statusHeader.setAlignment(Pos.CENTER_LEFT);

        Label statusDetail = new Label("iPhoneの連携画面で「Square で Tap to Pay を開始」をタップし、お客さまのカード／スマホをタッチして決済してください。");
        statusDetail.setStyle("-fx-font-size: 14px; -fx-text-fill: #334155;");
        statusDetail.setWrapText(true);

        Label requestIdLabel = new Label();
        requestIdLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B;");

        Button resendBtn = new Button("iPhoneへ再送信");
        resendBtn.setStyle(
                "-fx-background-color: #EFF6FF; -fx-text-fill: #1D4ED8; -fx-font-size: 13px; -fx-font-weight: bold;"
                        + " -fx-padding: 7 14; -fx-border-color: #BFDBFE; -fx-border-radius: 6; -fx-background-radius: 6; -fx-cursor: hand;");

        HBox actionRow = new HBox(10, resendBtn, requestIdLabel);
        actionRow.setAlignment(Pos.CENTER_LEFT);

        Label target = new Label("送信先：" + (targetDeviceId.isEmpty() ? "接続された端末（指定なし）" : targetDeviceName));
        target.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        Button change = new Button("送信先を変更");
        change.setStyle(resendBtn.getStyle());
        change.setMinWidth(Region.USE_PREF_SIZE);
        HBox targetRow = new HBox(12, target, change);
        targetRow.setAlignment(Pos.CENTER_LEFT);
        statusBox.getChildren().addAll(targetRow, statusHeader, statusDetail, actionRow);

        // --- 設定未完了時の警告バナー ---
        if (!cfg.isSquareReady() || !bridge.isRunning()) {
            String warnText = !bridge.isRunning()
                    ? "※連携サーバーを起動できませんでした（" + bridge.getLastStartupError()
                            + "）。下の「手動で決済完了」ボタンで会計確定できます。"
                    : "※Square Application ID または Tailscale HTTPS URL が未設定です。「管理 → 5. キャッシュレス連携」で設定してください（未設定でも手動確定は可能です）。";
            Label configWarn = new Label(warnText);
            configWarn.setWrapText(true);
            configWarn.setPadding(new Insets(10, 12, 10, 12));
            configWarn.setStyle(
                    "-fx-background-color: #FFFBEB; -fx-text-fill: #92400E; -fx-font-size: 13px; -fx-font-weight: bold;"
                            + " -fx-background-radius: 8; -fx-border-color: #FCD34D; -fx-border-radius: 8;");
            root.getChildren().add(configWarn);
        }

        // --- 補足カード ---
        VBox noteBox = new VBox(6);
        noteBox.setPadding(new Insets(12, 16, 12, 16));
        noteBox.setStyle(
                "-fx-background-color: white; -fx-background-radius: 8; -fx-border-color: #DCE1E7; -fx-border-radius: 8;");

        Label note1 = new Label("・Squareで決済が完了すると、この画面は自動的に売上確定して閉じます。");
        note1.setStyle("-fx-font-size: 13px; -fx-text-fill: #374151;");

        Label note2 = new Label("※キャッシュレス売上はレジ内の現金残高（お釣り用硬貨・紙幣）には加算されません。");
        note2.setStyle("-fx-font-size: 13px; -fx-text-fill: #B45309;");

        noteBox.getChildren().addAll(note1, note2);

        root.getChildren().addAll(headerRow, statusBox, noteBox);

        // 現在のセッション参照とクリーンアップ管理
        AtomicReference<CashlessPaymentSession> activeRef = new AtomicReference<>();
        // この会計画面から発行した全リクエストID（再送信前の旧リクエストが決済完了した場合も拾う）
        Set<String> issuedRequestIds = ConcurrentHashMap.newKeySet();
        // この会計の売上を一度だけ記録するためのフラグ（自動確定・手動確定・再送信の競合を防止）
        AtomicBoolean saleFinalized = new AtomicBoolean(false);

        Timeline presenceTimer = new Timeline(new KeyFrame(Duration.seconds(1), ev ->
                refreshBadge.run()));
        presenceTimer.setCycleCount(Timeline.INDEFINITE);
        presenceTimer.play();

        AtomicReference<Consumer<CashlessPaymentSession>> listenerRef = new AtomicReference<>();

        Runnable cleanup = () -> {
            presenceTimer.stop();
            Consumer<CashlessPaymentSession> l = listenerRef.getAndSet(null);
            if (l != null) {
                bridge.clearSessionListener(l);
            }
        };

        // 決済確定の共通処理（自動コールバックと手動ボタンの競合・二重計上を防止）
        BiConsumer<CashlessPaymentSession, String> finalizeOnce = (s, txId) -> {
            if (!saleFinalized.compareAndSet(false, true)) {
                return; // この会計は既に記録済み
            }
            if (s != null && !s.markSaleRecordedOnce()) {
                return; // 同一決済が別経路で記録済み
            }
            try {
                DatabaseManager.completeCashlessSale(
                        currentCart,
                        currentTotalAmount,
                        currentStaffId,
                        txId);
            } catch (SQLException ex) {
                ex.printStackTrace();
                // 失敗時はフラグを戻し、待機を継続したまま再試行（手動確定）できるようにする
                saleFinalized.set(false);
                if (s != null) {
                    s.resetSaleRecorded();
                }
                spinner.setVisible(false);
                spinner.setManaged(false);
                statusTitle.setText("売上の保存に失敗しました");
                statusTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");
                statusDetail.setText("Squareの決済" + (txId == null || txId.isBlank() ? "" : "（取引ID: " + txId + "）")
                        + "は完了している可能性があります。原因を確認後、右下の「手動で決済完了・確定」で再度保存してください。");
                Alert err = new Alert(Alert.AlertType.ERROR);
                err.setTitle("保存エラー");
                err.setHeaderText("データベースの更新に失敗しました");
                err.setContentText(ex.getMessage() + "\n\n「手動で決済完了・確定」で再試行できます。");
                err.showAndWait();
                return;
            }

            cleanup.run();
            // iPhone側の待機中リクエストを片付ける（手動確定時など）
            CashlessPaymentSession current = activeRef.get();
            if (current != null) {
                if (current != s && !current.isTerminal()) {
                    current.markSaleRecordedOnce(); // 同じ会計の別リクエストが後から完了しても警告しない
                }
                bridge.clearActiveSession(current.requestId);
            }
            if (onSaleCompleted != null) {
                onSaleCompleted.run();
            }
            overlayManager.closeModal();
        };

        Consumer<CashlessPaymentSession> listener = updated -> Platform.runLater(() -> {
            boolean ownRequest = issuedRequestIds.contains(updated.requestId);
            boolean dialogVisible = root.getScene() != null;

            if (!ownRequest || !dialogVisible || saleFinalized.get()) {
                if (!dialogVisible) {
                    // シフト交代ロック等で会計画面が外部から閉じられた場合は購読を解除
                    cleanup.run();
                }
                if (updated.getStatus() == CashlessPaymentSession.Status.COMPLETED
                        && !(ownRequest && saleFinalized.get())) {
                    bridge.reportUnclaimedCompletion(updated);
                }
                return;
            }

            // 再送信前の旧リクエストが Square で完了した場合も、この会計の決済として確定する
            if (updated.getStatus() == CashlessPaymentSession.Status.COMPLETED) {
                spinner.setVisible(false);
                spinner.setManaged(false);
                statusTitle.setText("決済完了！売上を確定しています…");
                statusTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #15803D;");
                CashlessPaymentSession current = activeRef.get();
                if (current != null && current != updated && !current.isTerminal()) {
                    bridge.cancelSession(current.requestId, "別の送信分で決済が完了しました");
                }
                finalizeOnce.accept(updated, updated.getTransactionId());
                return;
            }

            CashlessPaymentSession current = activeRef.get();
            if (current == null || !current.requestId.equals(updated.requestId)) {
                return; // 置き換え済みの旧リクエストのキャンセル等は画面に反映しない
            }
            switch (updated.getStatus()) {
                case LAUNCHED -> {
                    spinner.setVisible(true);
                    spinner.setManaged(true);
                    statusTitle.setText("iPhone の Square アプリで決済中…");
                    statusTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1D4ED8;");
                    statusDetail.setText("お客さまがタッチ決済（Tap to Pay）を完了するのを待っています。完了後に自動で売上確定します。");
                }
                case CANCELED -> {
                    spinner.setVisible(false);
                    spinner.setManaged(false);
                    statusTitle.setText("決済がキャンセルされました");
                    statusTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #B45309;");
                    statusDetail.setText(updated.getErrorMessage()
                            + "\nやり直す場合は「iPhoneへ再送信」を押してください。現金払いに切り替える場合は「受取入力へ戻る」を押してください。");
                }
                case FAILED -> {
                    spinner.setVisible(false);
                    spinner.setManaged(false);
                    statusTitle.setText("決済エラーが発生しました");
                    statusTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #DC2626;");
                    statusDetail.setText(updated.getErrorMessage()
                            + "\nSquareアプリの状態を確認して「iPhoneへ再送信」を押すか、完了済みであれば右下の「手動で決済完了・確定」を押してください。");
                }
                default -> {
                }
            }
        });
        listenerRef.set(listener);
        bridge.setSessionListener(listener);

        Runnable sendToIphone = () -> {
            if (saleFinalized.get()) {
                return;
            }
            CashlessPaymentSession session = bridge.createPaymentRequest(
                    currentCart, currentMenuList, currentTotalAmount, currentStaffId, targetDeviceId, targetDeviceName);
            issuedRequestIds.add(session.requestId);
            activeRef.set(session);
            spinner.setVisible(true);
            spinner.setManaged(true);
            statusTitle.setText("iPhoneへ金額データを送信しました（待機中…）");
            statusTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1E293B;");
            statusDetail.setText("iPhoneで自動的にSquareアプリが起動します（確認ポップアップが出た場合は「開く」をタップ）。開かない場合はiPhone画面のボタンを押してください。");
            requestIdLabel.setText("送信ID: " + session.requestId);
        };

        change.setOnAction(e -> {
            CashlessPaymentSession s = activeRef.get();
            if (s.getStatus() == CashlessPaymentSession.Status.LAUNCHED) {
                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                confirm.setTitle("送信先の変更");
                confirm.setHeaderText("Squareで決済中です。送信先を変更しますか？");
                confirm.setContentText("二重決済を防ぐため、現在のiPhoneで決済を中止したことを確認してください。");
                if (confirm.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
                    return;
                }
            }
            if (saleFinalized.get() || s.getStatus() == CashlessPaymentSession.Status.COMPLETED) {
                return;
            }
            bridge.cancelSession(s.requestId, "送信先を変更しました");
            cleanup.run();
            showCashlessDeviceSelectStep();
        });

        resendBtn.setOnAction(e -> {
            CashlessPaymentSession s = activeRef.get();
            if (s != null && s.getStatus() == CashlessPaymentSession.Status.LAUNCHED) {
                Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                confirm.setTitle("再送信の確認");
                confirm.setHeaderText("iPhone の Square アプリで決済中の可能性があります");
                confirm.setContentText("決済が完了していないことを確認してから再送信してください。\n"
                        + "（前回分が後から完了した場合も、この会計の売上として1回だけ記録されます）");
                Optional<ButtonType> res = confirm.showAndWait();
                if (res.isEmpty() || res.get() != ButtonType.OK) {
                    return;
                }
            }
            sendToIphone.run();
        });

        // キャッシュレス決済ボタンを押した直後に自動でiPhoneへデータを飛ばす
        sendToIphone.run();

        overlayManager.showModal(
                "キャッシュレス決済（iPhone Tap to Pay）",
                root,
                "受取入力へ戻る", () -> {
                    CashlessPaymentSession s = activeRef.get();
                    if (s != null && s.getStatus() == CashlessPaymentSession.Status.LAUNCHED) {
                        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                        confirm.setTitle("キャッシュレス決済の中止");
                        confirm.setHeaderText("iPhone の Square アプリで決済中です。中止して戻りますか？");
                        confirm.setContentText("Square側で決済を完了させた場合は、戻らずに完了をお待ちください。\n"
                                + "戻った後に決済完了を受信した場合は、PC画面に警告が表示されます。");
                        Optional<ButtonType> res = confirm.showAndWait();
                        if (res.isEmpty() || res.get() != ButtonType.OK) {
                            return;
                        }
                    }
                    cleanup.run();
                    for (String id : issuedRequestIds) {
                        CashlessPaymentSession issued = bridge.findSession(id);
                        if (issued != null && !issued.isTerminal()) {
                            bridge.cancelSession(id, "レジPC側で受取入力へ戻りました");
                        }
                    }
                    showPaymentStep();
                },
                "手動で決済完了・確定", () -> {
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                    confirm.setTitle("手動確定の確認");
                    confirm.setHeaderText("Square アプリで " + currentTotalAmount + "円 の決済完了を確認しましたか？");
                    confirm.setContentText("自動連携が使えない場合のみ使用してください。売上（キャッシュレス）として記録します。");
                    Optional<ButtonType> res = confirm.showAndWait();
                    if (res.isEmpty() || res.get() != ButtonType.OK) {
                        return;
                    }
                    CashlessPaymentSession s = activeRef.get();
                    String txId = (s != null && s.getStatus() == CashlessPaymentSession.Status.COMPLETED)
                            ? s.getTransactionId() : "";
                    finalizeOnce.accept(s, txId);
                },
                700, 620);
    }

    private void updatePhoneBadge(Label badge, boolean connected) {
        if (connected) {
            badge.setText("● iPhone 接続中");
            badge.setStyle(
                    "-fx-background-color: #DCFCE7; -fx-text-fill: #166534; -fx-font-size: 13px; -fx-font-weight: bold;"
                            + " -fx-padding: 6 12; -fx-background-radius: 16;");
        } else {
            badge.setText("● iPhone 未接続（Safari待機画面を開いてください）");
            badge.setStyle(
                    "-fx-background-color: #FEF3C7; -fx-text-fill: #92400E; -fx-font-size: 12px; -fx-font-weight: bold;"
                            + " -fx-padding: 6 12; -fx-background-radius: 16;");
        }
    }
}
