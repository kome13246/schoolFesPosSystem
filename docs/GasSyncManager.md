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


## メソッド　apeendRowAsync


## メソッド　updateSoldOutAsync


## メソッド　enqueueAndSendAsync


## メソッド　toJsonRows


## メソッド　toJsonRow


## メソッド　postJsonWithRetry


## メソッド　escapeJson


## メソッド　parseFetchResponse


## メソッド　skipWhitespace


## メソッド　readJsonString


## メソッド　readJsonValueAsString


## メソッド　resetLogsOnGas


## メソッド　flushQueueAsync


## メソッド　fetchAllFromGasAsync