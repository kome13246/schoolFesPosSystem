# Appについて
開始処理を行うシステム。

## 処理内容
DatabaseManager.initializeDatabaseを呼び出す(DBの初期化処理)<br>
↓<br>
mainViewをインスタンスを作成(MainView.javaファイルのクラスから作成)。<br>
↓<br>
sceneとしてmainViewから呼び出したcreateViewの返り値と画面幅・高さの設定を格納する。<br>
↓<br>
ウィンドウ名、sceneをstageに設定後、stageの表示を行う。