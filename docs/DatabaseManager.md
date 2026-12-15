# DatabaseManagerについて
データベースの作成・編集・更新等アクセスをするための機能です。<br>


## 変数一覧
DB_URL・・・データベースのリンクを格納<br>
INIT_DIR・・・初期化用データが格納されたフォルダのリンクを格納<br>
DENOMINATIONS・・・金種を格納<br>
DT_FMT・・・時刻データをyyyy-MM-dd HH:mm:ss型にするフォーマッター<br>
ID_DT_FMT・・・時刻データをID用にMMdd-HHmmss型にするフォーマッター<br>

## クラス　MenuItem
商品の情報を格納するためのクラスです。<br>
変数一覧・・・itemId,name,price,isSoldOut,isLowStock<br>

### コンストラクタ
itemId,name,price,isSoldOut,isLowStockを引数として受け取り、対応するインスタンスの変数に格納

## クラス　IngredientItem
材料の情報を格納するためのクラスです。<br>
変数一覧・・・ingId,name,stock,lowStockThreshold<br>

### コンストラクタ
ingId,name,stock,lowStockThresholdを引数として受け取り、対応するインスタンスの変数に格納


## クラス　StaffMember
担当者の情報を格納するためのクラスです。<br>
変数一覧・・・staffId,name<br>

### コンストラクタ
staffId,nameを引数として受け取り、対応するインスタンスの変数に格納<br>
### メソッド toString
「staffId:name」という形で返す


## クラス　SyncQueueItem
同期待ちアイテムの情報を格納するためのクラスです。<br>
変数一覧・・・queueId,payloadJson<br>

### コンストラクタ
queueId,payloadJsonを引数として受け取り、対応するインスタンスの変数に格納


## クラス　CashTxResult
金の入出情報を格納するためのクラスです。<br>
変数一覧・・・txId,gasRow<br>

### コンストラクタ
txId,gasRowを引数として受け取り、対応するインスタンスの変数に格納


## メソッド　getConnection
DB_URLの先のdbへ接続を試みるメソッド<br>
5秒以上処理に時間がかかるとタイムアウトする設定を課してconnectionを返す

## メソッド　generateId
一意のIDを生成する<br>


## メソッド　nowString


## メソッド　initTables


## メソッド　enqueueSyncPayload


## メソッド　getPendingSyncQueue


## メソッド　deleteSyncQueueItem


## メソッド　incrementSyncRetry


## メソッド　clearSyncQueue


## メソッド　getPendingSyncCount


## メソッド　resetAndLoadFromCsv


## メソッド　readCsv


## メソッド　getConfigInt


## メソッド　getConfigString


## メソッド　getStaffList


## メソッド　getStaffNameById


## メソッド　findOrCreateStaff


## メソッド　addIngredientStock


## メソッド　incertCashTransaction


## メソッド　recculateCashDrawerFromLogs


## メソッド　recalculateIngredientsFromLogs


## メソッド　applySyncedData


## メソッド　execInsert


## メソッド　parseIntSafe


## メソッド　getCashDrawer


## メソッド　completeSale


## メソッド　completeSale


## メソッド　getMenuPrice


## メソッド　updateCashDrawer


## メソッド　getExcangeLogs


## メソッド　addIngredientStock


## メソッド　addIngredientStockWithExpense


## メソッド　getTotalAdditionalExpense


## メソッド　getTotalCost


## メソッド　getExpenseLogs


## メソッド　getTotalSalesAmount


## メソッド　recordShiftCheck


## メソッド　getMenuList


## メソッド　checkMenuLowStock


## メソッド　getIngredientList


## メソッド　markSoldOut


## メソッド　canselSoldOut


## メソッド　updateSoldOutStatus


## メソッド　getMenuSalesCountMao


## メソッド　getMenuMaxServingsMap


## メソッド　verifyAdminPassword


## メソッド　executeSystemInitialization


## メソッド　getInitLogs