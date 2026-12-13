package com.it1f26;

import javafx.application.Application;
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

    public static void main(String[] args) {
        System.setProperty("java.net.preferIPv4Stack", "true");
        launch(args);
    }
}