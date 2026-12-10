package com.it1f26;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class App extends Application {
    @Override
    public void start(Stage stage) {
        // TODO: Implement the start method
// アプリ起動時にDBを準備する
        DatabaseManager.initializeDatabase();

        MainView mainView = new MainView();
        
        Scene scene = new Scene(mainView.createView()   , 1000,700);

        stage.setTitle("学園祭　レジシステム　売上管理君");
        stage.setScene(scene);
        stage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
