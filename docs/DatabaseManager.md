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
一意のIDを生成するメソッド<br>
引数としてprefixを受け取る<br>
ランダムに生成されたUUIDとID_DT_FMT型にフォーマットした時刻情報を組み合わせることで実質的に一意になるようにしている<br>
＜prefix＞-＜時刻情報＞-＜ランダムUUID＞という形にして返す


## メソッド　nowString
現在時刻をDT_FMT型(=yyyy-MM-dd HH:mm:ss)にして返すメソッド


## メソッド　initTables
全テーブルを作成するメソッド<br>
テーブルについては別記の物を参照


## メソッド　enqueueSyncPayload
sync_queueテーブルに同期待ちのレコードを追加するメソッド<br>
引数としてpayloadJsonを受け取る<br>

sync_queueテーブルに(nowString,payloadJson,0)というレコードを挿入<br>


## メソッド　getPendingSyncQueue
実行待ちのSyncQueueitem一覧を返すメソッド<br>

### 処理の流れ
SyncQueueItemを格納する返り値用のList:listを作成する<br>
↓<br>
sql文を準備する(日時列の昇順に並べ替えることで、古い順に並べさせる)<br>
↓<br>
getConnectionを呼び出して返り値をconnに代入する<br>
↓<br>
connのstaement:stmtを作成<br>
↓<br>
用意していたsqlを実行し、取得した結果をResultSet:rsに格納<br>
↓<br>
rs内の各結果をlist用に成形したのち格納<br>
↓<br>
全ての要素の格納が終わったらlistを返す<br>


## メソッド　deleteSyncQueueItem
引数として受け取ったqueue_idを持つレコードを削除するメソッド<br>


## メソッド　incrementSyncRetry
引数として受け取ったqueue_idを持つレコードのretry_countを1増やすメソッド<br>


## メソッド　clearSyncQueue
sync_queueのレコードをすべて削除するメソッド<br>


## メソッド　getPendingSyncCount
sync_queueのレコード数を返すメソッド<br>


## メソッド　resetAndLoadFromCsv
ローカルdbのレコードをすべて削除したのちcsvから初期値を読み込むメソッド<br>
全テーブルをクリアしたのち、各csvファイルに対してreadCsvを呼び出して得たレコードをローカルdbに保存する流れ<br>


## メソッド　readCsv
csvファイルの中身を読むメソッド<br>
引数として読むcsvファイルのアドレスを受け取る<br>

### 処理の流れ
ファイル内容を保存するList:rowsを作成する<br>
↓<br>
引数が指すファイルをFileインスタンス:fileとして作成する<br>
↓<br>
もしfileが存在しなかったら空のrowsを返す<br>
↓<br>
fileを読むためのBufferedReader:brを作成する<br>
↓<br>
一行目は列タイトルの行なのでスキップする<br>
↓<br>ここからファイル終りまでループ
行String:lineの\uFEFFを""に置き換えたのち、lineの中身を","で区切ってできたStringの配列をrowsに入れる<br>
↓ここまで<br>
rowsを返す<br>


## メソッド　getConfigInt
引数として受け取ったkeyのconfigテーブル上の数値のvalueを返すメソッド<br>
引数としてkeyとdefaultValue(valueがnullだった時返す値)を受け取る<br>
getConfigStringで帰ってきたString型の数値をparseIntで数値型にしたのち返す流れ<br>


## メソッド　getConfigString
引数として受け取ったkeyのconfigテーブル上の文字列型のvalueを返すメソッド<br>
引数としてkeyとdefaultValue(valueがnullだった時返す値)を受け取る<br>
sqlで引数のkeyのレコードを探しそれのvalueを返り値とする流れ<br>


## メソッド　getStaffList
スタッフ一覧のリストを作成し返すメソッド<br>

### 処理の流れ
返り値用のStaffMemberのList:listを作成する<br>
↓<br>
staff_idと名前の一覧をstaff_idの昇順で取得するsql文を準備する<br>
↓<br>
参照先テーブルがない事態を避けるためにinitTablesを呼び出しておく<br>
↓<br>
準備しておいたsql文を実行し、各取得した結果をlistに入れる<br>
↓<br>
listを返す


## メソッド　getStaffNameById
引数として受け取ったstaffIdを持つスタッフ名を返すメソッド


## メソッド　findOrCreateStaff
引数として受け取った担当者名のレコードがあればそれを、なければ新しく作成したレコードをまとめたStaffMemberを返すメソッド<br>

## メソッド　addIngredientStock
材料の在庫を補充するためのメソッド<br>
引数として材料id,追加量,担当者名を受け取る<br>
追加費用ありで在庫を補充するメソッド:addIngredientStockWithExpenseを受け取った引数に加え、追加費用を0として呼び出すながれ<br>


## メソッド　incertCashTransaction
金の入出ログにレコードを追加するメソッド<br>
引数としてdbへの接続:conn,入出の起きた日時:createdAt,入出種類:txType,変更後のレジ内内訳Map:deltaMapを受け取る<br>
prefixをTXとしてIDを生成したのち、deltaMapの値を各c金種に受取、その情報から総額を計算して、まとめた情報をcash_transactionsに挿入したのち、同じ情報をまとめたCashTxResultインスタンスを返す流れ<br>

## メソッド　recculateCashDrawerFromLogs
レジの初期残額と入出ログからレジの現残額を計算しなおすメソッド<br>


## メソッド　recalculateIngredientsFromLogs
材料の初期在庫と売上・補充ログから現在庫量を計算しなおすメソッド<br>


## メソッド　applySyncedData
GASで取得したデータをローカルDBに反映させるメソッド<br>
引数としてスプレッドシートの情報をまとめたMap:Sheetsを受け取る<br>
initTablesでテーブルが存在しないことを回避したのち、各テーブルのレコードを全削除し、sheets内の情報を各テーブルに反映させていく流れ<br>
上の処理終了後にrecalculateCashDrawerFromLogsとrecalculateIngredientsFromLogsを呼び出す<br>


## メソッド　execInsert
複数のプレースホルダに１メソッドで情報を埋めきるって実行するのメソッド<br>
dbへの接続:conn,プレースホルダがあるsql文:sql,埋めるための任意数（プレースホルダの数）の情報:paramsを受け取る<br>


## メソッド　parseIntSafe
引数の文字型が空又は空白ではないなら数値化した数値型を、空又は空白なら0を返すメソッド<br>


## メソッド　getCashDrawer
db上の現在のレジ内内訳を取得して返すメソッド<br>


## メソッド　completeSale(ルーティング用)
１.カート内情報、カート内総額、受取総額、おつり総額、受取内訳、おつり内訳を引数として受け取り、メイン処理のcompleteSaleに受け取ったそれらに加え、staffId:"S00"とisCashless:falseを引数としてセットして呼び出す<br>
２.カート内情報、カート内総額、受取総額、おつり総額、受取内訳、おつり内訳、スタッフIDを引数として受け取り、メイン処理のcompleteSaleに受け取ったそれらに加え、isCashless:falseを引数としてセットして呼び出す<br>


## メソッド　completeCashlessSale(ルーティング用)
１.カート内情報、カート内総額を引数として受け取り、メイン処理のcompleteSaleに受け取ったそれらに加え、受取総額:0,おつり総額:0,受取内訳:null,おつり内訳:null,スタッフID:"S00",isCashless:trueをセットして呼び出す<br>
２.カート内情報、カート内総額、スタッフIDを引数として受け取り、メイン処理のcompleteSaleに受け取ったそれらに加え、受取総額:0,おつり総額:0,受取内訳:null,おつり内訳:null,isCashless:trueをセットして呼び出す<br>


## メソッド　completeSale(メイン処理)
売上を確定させ、各情報を登録・更新していくメソッド<br>
引数としてカート内情報,カート内総額、受取総額、おつり総額、受取内訳、おつり内訳、スタッフID、キャッシュレスであるかを受け取る<br>

### 処理の流れ
時刻文字列、売上ID、担当スタッフID、受取ID、おつりID、入出ログ、売上ログを作成しておく<br>
↓<br>
autocommitを切っておく<br>
↓<br>
＜現金支払いなら＞<br>
insertCashTransactionに接続、時刻文字列、処理種:"売上受取",受取総額を引数として呼び出し、返り値を受け取り処理として格納する。その後受取処理の処理IDを受け取りIDとする。そして、受取処理を入出ログに入れる<br>
おつりがあればinsertCashTransactionに接続、時刻文字列、処理種:"お釣り",受取総額を引数として呼び出し、返り値をお釣り処理として格納する。その後お釣り処理の処理IDをお釣りIDとする。そして、おつり処理を入出ログに入れる<br>
＜キャッシュレスなら＞<br>
受取Idとお釣りIdに"CASHLESS"を代入する<br>
↓<br>
salesテーブルに売上ID、時刻文字列、受取総額、受取ID、お釣りID、担当者IDを適用したレコード登録する　<br>
↓<br>
sale_itemsテーブルに売上ID、商品ID、数量、合計額を適用させたレコードを商品ごとに登録<br>
↓<br>
売上logに上の処理で追加し売上情報のリストを登録<br>
↓<br>
売上量に応じた在庫量の減少をingredientsテーブルに反映<br>
↓<br>
＜現金支払いなら＞<br>
各金種の枚数情報を受け取り内訳、おつり内訳から計算し更新<br>
↓<br>
ここでcommit（＝変更の確定）を行う<br>
↓<br>
会計情報List:SaleRowを作成し、売上ID、時刻文字列、カート内総額、受取ID、お釣りID、担当者IDを入れる<br>
↓<br>
GasSyncManagerのsendSaleAsyncを入出ログ、売上ログ、会計情報を引数に呼び出す<br>


## メソッド　getMenuPrice
受け取った引数のitemIdを持つ商品の価格を返す<br>
引数としてdbへの接続とitemIdを受け取る<br>


## メソッド　updateCashDrawer
レジ内残高情報を更新するメソッド<br>
引数として更新後のレジ内内訳とスタッフ名を受け取る<br>

### 処理の流れ
時刻文字列、処理ID、増加フラグ、減少フラグ、増加値Map、減少値Map、差額:0を作成　また、getCashDrawerを呼び出し返り値の現在のレジ内内訳を作成<br>
↓<br>
各金種ごとに差額を加算していく<br>
その中で増加があったら増加フラグ、減少があったら減少フラグをセットする<br>
↓<br>
増加フラグ減少フラグがともに立っていなかったら変動がないと判断し処理を終了する<br>
↓<br>
空の増加ID,減少ID,処理情報listを作成しておく<br>
↓<br>
＜増加フラグが立っている＞<br>
insertCashTransactionを接続、時刻文字列、処理種:両替入、増加総額を引数として実行し、返り値をinTxに格納したのち、inTxの処理IDを増加IDに入れ、inTxのGAS用のROWを処理情報リストに入れておく<br>
＜減少フラグが立っている＞<br>
insertCashTransactionを接続、時刻文字列、処理種:両替出、減少総額を引数として実行し、返り値をoutTxに格納したのち、outTxの処理IDを減少IDに入れ、outTxのGAS用のROWを処理情報リストに入れておく<br>
↓<br>
exchange_logテーブルに処理ID、時刻文字列、増加ID、減少ID、差額、スタッフ名を反映させたレコードを登録<br>
↓<br>
cash_drawerの情報を引数のもので更新する<br>
↓<br>
ここでcommit(=変更の確定)を行う<br>
↓<br>
両替情報List:exchangeRowを作成し、処理ID、時刻文字列、増加ID、減少ID、差額、スタッフ名を入れる<br>
↓<br>
GasSyncManagerのsendExchangeLogsを処理情報リスト、両替情報リストを引数に呼び出す<Br>


## メソッド　getExcangeLogs
直近３０件の両替ログのリストを返すメソッド<br>

## メソッド　addIngredientStock
材料の在庫を補充するためのメソッド<br>
引数として材料id,追加量を受け取る<br>
追加費用ありで在庫を補充するメソッド:addIngredientStockWithExpenseを受け取った引数に加え、追加費用を0,staffIdを"S00"として呼び出す流れ<br>


## メソッド　addIngredientStockWithExpense
商品を補充し、追加費用を登録するためのメソッド<br>
引数として商品id、追加量、追加費用、スタッフIDを受け取る<br>

### 処理の流れ
時刻情報、補充ID、空の材料名を作成<br>
↓<br>
引数の商品idから探し、材料名をからの材料名に入れる<br>
↓<br>
指定の追加量をingredientsテーブルのstockに足す<br>
↓<br>
＜追加量と追加費用のいずれかが０より大きければ＞<br>
expense_logに補充ID、時刻情報、材料ID、材料名、追加量、追加費用、スタッフ名を反映させたレコードを登録<br>
↓<br>
ここでcommit(=変更の確定)する<br>
↓<br>
＜追加量と追加費用のいずれかが０より大きければ＞<br>
GasSyncManagerのappendRowAsyncを"expense_log"、補充ID、時刻情報、材料ID、材料名、追加費用、スタッフ名をまとめたリストを入れたリストを引数として呼び出す<br>


## メソッド　getTotalAdditionalExpense
追加費用の総額を返すメソッド<br>


## メソッド　getTotalCost
初期値の総費用とgetTotalAdditionalExpenseの返り値の合計を返すメソッド<br>


## メソッド　getExpenseLogs
直近３０件の補充ログのlistを返すメソッド<br>


## メソッド　getTotalSalesAmount
売上総数を返すメソッド<br>


## メソッド　recordShiftCheck
シフト交代時の点検を保存するためのメソッド<br>
引数として旧スタッフid,新スタッフid,計算合計レジ残額,実合計レジ残額,備考を引数として受け取る<br>
点検IDと時刻文字列と差額を生成し、各情報をまとめたレコードをshift_check_logテーブルに挿入したのちGasSyncManagerのappendRowAsyncを"shift_check_log"と各情報をまとめたlistをまとめたlistを引数に呼び出す<br>


## メソッド　getMenuList
メニュー情報をまとめたListを生成し返すメソッド<br>


## メソッド　checkMenuLowStock
各材料の在庫が注意在庫量を下回っているかを返すメソッド<br>
引数としてdbへの接続と材料idを受けとる<br>


## メソッド　getIngredientList
材料情報をまとめたListを生成し返すメソッド<br>


## メソッド　markSoldOut
受けとった引数の商品idを持つ商品を売切れ状態に設定するメソッド<br>


## メソッド　canselSoldOut
受け取った引数の商品idを持つ商品の売切れ状態を解除するメソッド<br>


## メソッド　updateSoldOutStatus
受け取った引数の商品idの売切れ状態を受け取った引数で上書きするメソッド<br>


## メソッド　getMenuSalesCountMap
商品単位の総売り上げをまとめたMapを返すメソッド<br>


## メソッド　getMenuMaxServingsMap
商品単位の現時点での提供可能食数とボトルネックになっている材料をまとめたMapを返すメソッド<br>


## メソッド　verifyAdminPassword
入力されたパスワードが設定したものと合致しているかを返すメソッド<br>


## メソッド　executeSystemInitialization
スプレッドシートから初期化を行い、初期化記録をログに残すメソッド<br>


## メソッド　getInitLogs
初期化実行ログを直近３０個まとめて取得して返すメソッド<br>

