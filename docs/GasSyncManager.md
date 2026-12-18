# GasSyncManagerについて
ローカルでの変更内容をGAS経由でスプレッドシートに反映させるための機能です<br>


## 変数一覧
CLIENT・・・<br>
SYNC_EXECUTOR・・・<br>
QUEUE_LOCK・・・<br>


## メソッド　getGauUrl
DatabaseManagerのgetConfigStringを"gas_url"を引数に呼び出し、返り値のGASアクセス用のurlを返すメソッド


## メソッド　flushQueueSync
同期待機列に並んでいる各未同期のタスクの同期を試みるメソッド

### 処理の流れ
synchronized(QUEUE_LOCK)でロックをかけておく<br>
↓<br>
DatabaseManagerのgetPendingSyncQueueを呼び出し、返り値の同期待ち待機列listをList:pendingに格納する<br>
↓<br>
もしpendingが空であればtrueを返し処理を終了する<br>
↓<br>
getGasUrlで接続先を取得し、urlが空であればfalseを返し処理を終了する<br>
↓<br>
pending内の各itemごとにpostJsonWithRetryをurl,item.payloadJsonを引数に呼び出し返り値をresponseに格納する<br>
↓<br>
＜responseが空でないかつ、中身にokまたはsuccessがふくまれていたら＞<br>
DatabaseManagerのdeleteSyncQueueItemをitem.queueIdを引数に呼び出しitemを待機列から削除する<br>
＜上ではない＞<br>
DatabaseManagerのIncrementSyncRetryをitem.queueIdを引数に呼び出しitemの再試行回数を１増やしたのちfalseを返し処理を終了する<br>
↓<br>
ここまでたどり着く(=すべてのitemの送信が成功した)場合trueを返す<br>



## メソッド　fetchAllFromGas
スプレッドシートのデータをローカルdbに反映させるためのメソッド<br>
gasにfetch_allでアクセスし、返り値のJSONをparseして、まとめたMAPsheetsとして受け取ったのちapplySyncedDataをsheetsを引数に呼び出す流れ<br>

## メソッド　sendSaleAsync
金銭の入出、売上記録、売上明細を１メソッドでスプレッドシートの登録するためのメソッド<br>
引数として登録したい各データを受け取る<br>
gas側にセットされてるcomplete_saleをJSON化した各データをつけて叩く流れ<br>


## メソッド　sendExchangeAsync
金銭の入出、両替記録を１メソッドでスプレッドシートの登録するためのメソッド<br>
引数として登録したい各データを受け取る<br>
gas側にセットされてるrecord_exchangeをJSON化した各データをつけて叩く流れ<br>



## メソッド　apeendRowAsync
受け取った登録用のレコードを指定されたsheetに追加するためのメソッド。<br>
情報をアクセス用にpayloadとしてまとめたのち、enqueueAndSendSyncをpaylpadを引数として呼び出す流れ<br>


## メソッド　updateSoldOutAsync
受け取ったitemIdを持つ商品の売切れ状態の更新をスプレッドシートに適用させるためのメソッド<br>
情報をアクセス用にpayloadとしてまとめたのち、enqueueAndSendSyncをpaylpadを引数として呼び出す流れ<br>


## メソッド　enqueueAndSendAsync
同期待機列に呼び出し分を保存したのち、同期を試みるメソッド<br>
DatabasemanagerのenqueueSyncPayloadを受け取ったpayloadを引数に呼び出したのち、SYNC_EXECUTORからflushQueueSyncを呼び出させる流れ<br>


## メソッド　toJsonRows
受け取った記録ListをJSON形式にまとめた文字列型にするメソッド<br>
受け取った各記録を引数にtoJsonRowを呼び出し、都度StringBuilderにappendする流れ<br>


## メソッド　toJsonRow
受け取った記録をJSON形式にまとめた文字列として返すメソッド<br>

## メソッド　postJsonWithRetry
リトライ付きでJSON POST送信を試みるメソッド<br>
引数として接続用URL,登録するJSON,タイムアウト時間,最大再試行回数を受け取る<br>
HttpRequestインスタンス:requestを受け取ったurl,timeout,JSONから構築し、それを送って帰ってきた返答をresponseに格納。responseの値が問題なければresponse.bodyを返し、問題があれば再試行に写る<br>


## メソッド　escapeJson
文字列型を受け取り、バックスラッシュがJSONに誤解されないようエスケープ文字として変換してから返すメソッド<br>


## メソッド　parseFetchResponse
受け取ったJSON文字列をタイトルとレコード一覧を格納したMapとして返すメソッド<br>


## メソッド　skipWhitespace
～後で書きます～<br>


## メソッド　readJsonString
JSON文字列を普通の文字列に編集して返すメソッド


## メソッド　readJsonValueAsString
JSON形式の文字列から値を取得して返すメソッド


## メソッド　resetLogsOnGas
スプレッドシート上のログをリセットしたのちinit_logに記録するメソッド


## メソッド　flushQueueAsync
非同期処理のためにflushQueueSyncをCompletableFutureのsuppulyAsyncから呼び出すメソッド


## メソッド　fetchAllFromGasAsync
非同期処理のためにfetchAllFromGasをCompletableFutureのsuppulyAsyncから呼び出すメソッド