package com.it1f26;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.beans.value.ChangeListener;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.transform.Scale;
import javafx.stage.Stage;

public class App extends Application {

    private static final double BASE_WIDTH = 1280.0;
    private static final double BASE_HEIGHT = 800.0;

    @Override
    public void start(Stage primaryStage) {
        // ※既存のApp.javaでDB初期化メソッドを呼んでいる場合はここに記述してください
        DatabaseManager.initializeDatabase();
        CashlessBridgeServer bridge = CashlessBridgeServer.getInstance();
        // 会計画面のキャンセル後などに Square 決済完了を受信した場合、売上の取りこぼしを防ぐため警告する
        bridge.setUnclaimedCompletionHandler(session -> Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("Square 決済完了（売上未記録）");
            alert.setHeaderText("会計画面で確定されていない Square 決済の完了を受信しました");
            String tx = session.getTransactionId();
            alert.setContentText("金額：" + session.amountYen + "円\n"
                    + "内容：" + session.notes + "\n"
                    + "Square取引ID：" + (tx == null || tx.isBlank() ? "（不明）" : tx) + "\n\n"
                    + "お客さまから代金を受け取っている状態です。次のどちらかで対応してください：\n"
                    + "・同じ商品を選び「キャッシュレス決済へ」→「手動で決済完了・確定」で売上を記録する\n"
                    + "・Square アプリから返金する");
            alert.show();
        }));
        bridge.start();

        MainView mainView = new MainView();
        StackPane contentRoot = mainView.createView();
        contentRoot.setPrefSize(BASE_WIDTH, BASE_HEIGHT);
        contentRoot.setMinSize(BASE_WIDTH, BASE_HEIGHT);
        contentRoot.setMaxSize(BASE_WIDTH, BASE_HEIGHT);

        // スケーリング用のラッパー構成
        Group scaleGroup = new Group(contentRoot);
        StackPane outerRoot = new StackPane(scaleGroup);
        outerRoot.setStyle("-fx-background-color: #E9EEF4;");

        Scene scene = new Scene(outerRoot, BASE_WIDTH, BASE_HEIGHT);

        // ウィンドウサイズに合わせて縦横比を維持したまま拡大・縮小する
        Scale scaleTransform = new Scale(1.0, 1.0, 0, 0);
        contentRoot.getTransforms().add(scaleTransform);

        ChangeListener<Number> resizeListener = (obs, oldVal, newVal) -> {
            double sceneW = scene.getWidth();
            double sceneH = scene.getHeight();
            if (sceneW <= 0 || sceneH <= 0) return;

            double scale = Math.min(sceneW / BASE_WIDTH, sceneH / BASE_HEIGHT);
            scaleTransform.setX(scale);
            scaleTransform.setY(scale);
        };

        scene.widthProperty().addListener(resizeListener);
        scene.heightProperty().addListener(resizeListener);

        primaryStage.setTitle("学園祭たこ焼き POSレジシステム");
        primaryStage.setScene(scene);
        primaryStage.setMaximized(true); // 起動時にウィンドウ最大化
        primaryStage.show();
    }

    @Override
    public void stop() {
        CashlessBridgeServer.getInstance().stop();
    }

    public static void main(String[] args) {
        System.setProperty("java.net.preferIPv4Stack", "true");
        launch(args);
    }
}