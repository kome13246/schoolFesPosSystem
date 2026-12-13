package com.it1f26;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.function.IntConsumer;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;

public class ModalOverlayManager extends StackPane {

    private final StackPane modalBackdrop; // ポップアップ用の半透明暗幕
    private final StackPane lockBackdrop; // シフト交代ロック用の暗幕

    public ModalOverlayManager(Node mainContent) {
        // レイヤー1: 通常のレジメイン画面
        this.getChildren().add(mainContent);

        // レイヤー2: ポップアップ表示用レイヤー（初期状態は非表示）
        this.modalBackdrop = new StackPane();
        this.modalBackdrop.setStyle("-fx-background-color: rgba(0, 0, 0, 0.55);");
        this.modalBackdrop.setPadding(new Insets(30));
        this.modalBackdrop.setVisible(false);
        this.modalBackdrop.setManaged(false);
        // 暗幕クリックで背景のボタンが押されるのを防ぐ（誤操作防止のため暗幕クリックでは閉じない）
        this.modalBackdrop.setOnMouseClicked(e -> e.consume());

        // レイヤー3: シフト交代後の操作ロック用レイヤー（初期状態は非表示）
        this.lockBackdrop = new StackPane();
        this.lockBackdrop.setStyle("-fx-background-color: rgba(15, 23, 42, 0.85);");
        this.lockBackdrop.setPadding(new Insets(40));
        this.lockBackdrop.setVisible(false);
        this.lockBackdrop.setManaged(false);
        this.lockBackdrop.setOnMouseClicked(e -> e.consume());

        this.getChildren().addAll(modalBackdrop, lockBackdrop);
    }

    /**
     * 共通枠付きのポップアップを表示する（ボタン配置を左上:戻る / 右下:進む に統一）
     *
     * @param title       画面タイトル
     * @param bodyContent 中央に配置する各画面のコンテンツ
     * @param backText    左上ボタンの文言（nullの場合は非表示）
     * @param onBack      左上ボタン押下時の処理（nullの場合はcloseModal()）
     * @param nextText    右下ボタンの文言（nullの場合は非表示）
     * @param onNext      右下ボタン押下時の処理
     * @param maxWidth    ポップアップの最大幅（例: 800）
     * @param maxHeight   ポップアップの最大高さ（例: 600）
     */
    public void showModal(
            String title,
            Node bodyContent,
            String backText,
            Runnable onBack,
            String nextText,
            Runnable onNext,
            double maxWidth,
            double maxHeight) {

        BorderPane card = new BorderPane();
        card.setMaxWidth(maxWidth);
        card.setMaxHeight(maxHeight);
        card.setStyle(
                "-fx-background-color: #FFFFFF;" +
                        "-fx-background-radius: 16;" +
                        "-fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.35), 20, 0, 0, 8);");

        // --- 上部ヘッダー（左上: 戻るボタン / 中央: タイトル） ---
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(16, 24, 16, 24));
        header.setStyle("-fx-border-color: #E2E8F0; -fx-border-width: 0 0 1 0;");

        Button backBtn = new Button(backText != null ? "← " + backText : "← 戻る");
        backBtn.setStyle(
                "-fx-background-color: #F1F5F9; -fx-text-fill: #334155;" +
                        "-fx-font-size: 15px; -fx-font-weight: bold;" +
                        "-fx-padding: 10 18; -fx-background-radius: 8; -fx-cursor: hand;");
        if (backText == null && onBack == null) {
            backBtn.setVisible(false);
        } else {
            backBtn.setOnAction(e -> {
                if (onBack != null) {
                    onBack.run();
                } else {
                    closeModal();
                }
            });
        }

        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");

        Region leftSpacer = new Region();
        Region rightSpacer = new Region();
        HBox.setHgrow(leftSpacer, Priority.ALWAYS);
        HBox.setHgrow(rightSpacer, Priority.ALWAYS);

        // タイトルを完全中央に保つためのダミー領域（戻るボタンと同程度の幅を確保）
        Region balanceDummy = new Region();
        balanceDummy.setPrefWidth(110);

        header.getChildren().addAll(backBtn, leftSpacer, titleLabel, rightSpacer, balanceDummy);
        card.setTop(header);

        // --- 中央ボディ ---
        StackPane bodyWrapper = new StackPane(bodyContent);
        bodyWrapper.setPadding(new Insets(20, 24, 20, 24));
        card.setCenter(bodyWrapper);

        // --- 下部フッター（右下: 進む・確定ボタン） ---
        if (nextText != null && onNext != null) {
            HBox footer = new HBox();
            footer.setAlignment(Pos.CENTER_RIGHT);
            footer.setPadding(new Insets(16, 24, 20, 24));
            footer.setStyle("-fx-border-color: #E2E8F0; -fx-border-width: 1 0 0 0;");

            Button nextBtn = new Button(nextText + " →");
            nextBtn.setStyle(
                    "-fx-background-color: #2563EB; -fx-text-fill: #FFFFFF;" +
                            "-fx-font-size: 16px; -fx-font-weight: bold;" +
                            "-fx-padding: 12 28; -fx-background-radius: 8; -fx-cursor: hand;");
            nextBtn.setOnAction(e -> onNext.run());

            footer.getChildren().add(nextBtn);
            card.setBottom(footer);
        }

        // ポップアップを表示（すでに開いている場合は中身が切り替わる）
        modalBackdrop.getChildren().setAll(card);
        modalBackdrop.setVisible(true);
        modalBackdrop.setManaged(true);
    }

    /**
     * ポップアップを閉じてメイン画面に戻る
     */
    public void closeModal() {
        modalBackdrop.getChildren().clear();
        modalBackdrop.setVisible(false);
        modalBackdrop.setManaged(false);
    }

    /**
     * シフト交代完了後の操作ロック画面を表示する（二重打刻・誤操作防止）
     *
     * @param previousStaffName 前任のレジ係名
     * @param nextStaffName     次のレジ係名（未定の場合はnull可）
     * @param onSyncAndStart    「シートから最新同期して開始」押下時の処理
     * @param onLocalStart      「このPCのデータのまま開始」押下時の処理
     */
public void lockForShiftHandover(
            String previousStaffName,
            String nextStaffName,
            Runnable onContinueSamePc,
            Runnable onFinishThisPc) {

        // 開いているポップアップがあれば先に閉じる
        closeModal();

        VBox lockCard = new VBox(18);
        lockCard.setMaxWidth(580);
        lockCard.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        lockCard.setAlignment(Pos.CENTER);
        lockCard.setPadding(new Insets(32, 36, 32, 36));
        lockCard.setStyle(
                "-fx-background-color: #FFFFFF;" +
                        "-fx-background-radius: 16;" +
                        "-fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.4), 24, 0, 0, 10);");

        Label badge = new Label("操作ロック中");
        badge.setStyle(
                "-fx-background-color: #FEF3C7; -fx-text-fill: #B45309;" +
                        "-fx-font-size: 14px; -fx-font-weight: bold;" +
                        "-fx-padding: 6 16; -fx-background-radius: 20;");

        Label title = new Label("シフト交代・レジ点検が完了しました");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");

        String infoText = "前任者: " + previousStaffName + "\n" +
                "誤操作防止のためレジ画面をロックしています。次の操作を選んでください。\n\n" +
                "【別のPCで会計を続ける場合】\n" +
                "下の「このPCでの会計を終了する」を押して画面を閉じたあと、\n" +
                "次のPCでアプリを起動し「シートから最新データを同期して開始」を押してください。";
        Label desc = new Label(infoText);
        desc.setStyle("-fx-font-size: 14px; -fx-text-fill: #475569; -fx-text-alignment: center; -fx-line-spacing: 3;");
        desc.setWrapText(true);

        // ① このPCのまま次の会計係と交代する（最新データを同期して開始画面へ）
        Button continueSamePcBtn = new Button("このPCのまま次の会計係と交代する");
        continueSamePcBtn.setMaxWidth(Double.MAX_VALUE);
        continueSamePcBtn.setStyle(
                "-fx-background-color: #2563EB; -fx-text-fill: #FFFFFF;" +
                        "-fx-font-size: 16px; -fx-font-weight: bold;" +
                        "-fx-padding: 14 20; -fx-background-radius: 8; -fx-cursor: hand;");
        continueSamePcBtn.setOnAction(e -> {
            desc.setText("スプレッドシートから最新データを同期しています...\nしばらくお待ちください。");
            if (onContinueSamePc != null)
                onContinueSamePc.run();
        });

        // ② このPCでの会計を終了する（全データ送信を確認してからウィンドウを閉じる）
        Button finishThisPcBtn = new Button("このPCでの会計を終了する");
        finishThisPcBtn.setMaxWidth(Double.MAX_VALUE);
        finishThisPcBtn.setStyle(
                "-fx-background-color: #334155; -fx-text-fill: #FFFFFF;" +
                        "-fx-font-size: 15px; -fx-font-weight: bold;" +
                        "-fx-padding: 13 20; -fx-background-radius: 8; -fx-cursor: hand;");
        finishThisPcBtn.setOnAction(e -> {
            desc.setText("未送信データの確認・送信を行っています...\n完了後、自動的に終了案内が表示されます。");
            if (onFinishThisPc != null)
                onFinishThisPc.run();
        });

        lockCard.getChildren().addAll(badge, title, desc, continueSamePcBtn, finishThisPcBtn);

        lockBackdrop.getChildren().setAll(lockCard);
        lockBackdrop.setVisible(true);
        lockBackdrop.setManaged(true);
    }
    
    /**
     * 操作ロックを解除してメイン画面を操作可能にする
     */
    public void unlock() {
        lockBackdrop.getChildren().clear();
        lockBackdrop.setVisible(false);
        lockBackdrop.setManaged(false);
    }

    public static HBox createNumberStepper(int initialValue, double fieldWidth, IntConsumer onValueChanged) {
        TextField field = new TextField(String.valueOf(initialValue));
        field.setMinWidth(fieldWidth);
        field.setPrefWidth(fieldWidth);
        field.setMaxWidth(fieldWidth);
        field.setAlignment(Pos.CENTER);
        field.setStyle("-fx-font-size: 32px; -fx-font-weight: bold; -fx-padding: 6 2;");

        // 半角数字かつ最大5桁（99,999まで）に制限して桁あふれを防止
        field.setTextFormatter(new TextFormatter<>(change -> {
            String newText = change.getControlNewText();
            return newText.matches("\\d{0,5}") ? change : null;
        }));

        // 直接入力されたときの連動（先頭に余分な0がついたら整形する）
        field.textProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal.isEmpty()) {
                onValueChanged.accept(0);
                return;
            }
            int val = Integer.parseInt(newVal);
            String normalized = String.valueOf(val);
            if (!newVal.equals(normalized)) {
                field.setText(normalized);
                return;
            }
            onValueChanged.accept(val);
        });

        // 空欄のままフォーカスが外れたら "0" に戻す
        field.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
            if (!isFocused && field.getText().isEmpty()) {
                field.setText("0");
            }
        });

        Button minusBtn = new Button("－");
        minusBtn.setMinWidth(34);
        minusBtn.setPrefWidth(34);
        minusBtn.setMinHeight(36);
        minusBtn.setOnAction(e -> {
            int curr = field.getText().isEmpty() ? 0 : Integer.parseInt(field.getText());
            if (curr > 0) {
                field.setText(String.valueOf(curr - 1));
            }
        });

        Button plusBtn = new Button("＋");
        plusBtn.setMinWidth(34);
        plusBtn.setPrefWidth(34);
        plusBtn.setMinHeight(36);
        plusBtn.setOnAction(e -> {
            int curr = field.getText().isEmpty() ? 0 : Integer.parseInt(field.getText());
            if (curr < 99999) {
                field.setText(String.valueOf(curr + 1));
            }
        });

        HBox box = new HBox(4, minusBtn, field, plusBtn);
        box.setAlignment(Pos.CENTER);
        return box;
    }
}