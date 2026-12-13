package com.it1f26;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;

public class LoadingOverlay extends VBox {
    private final Label messageLabel;

    public LoadingOverlay() {
        super(12);
        setAlignment(Pos.CENTER);
        // 半透明の黒背景で背面のボタンクリックを完全にブロックする
        setStyle("-fx-background-color: rgba(0, 0, 0, 0.55);");

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setPrefSize(56, 56);

        messageLabel = new Label("スプレッドシートと同期中...");
        messageLabel.setStyle("-fx-text-fill: white; -fx-font-size: 18px; -fx-font-weight: bold;");

        getChildren().addAll(spinner, messageLabel);
        setVisible(false);
        setManaged(false);
    }

    public void show(String message) {
        messageLabel.setText(message);
        setManaged(true);
        setVisible(true);
        toFront();
    }

    public void hide() {
        setVisible(false);
        setManaged(false);
    }
}