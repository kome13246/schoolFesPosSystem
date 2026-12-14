# Mainviewについて
基本画面を構成する機能です。以下はクラスとメソッドについて書いています。


## 変数一覧
currentProfitLabel・・・現状の収支<br>
currentSalesLabel・・・現状の売上合計<br>
overlayManager・・・画面構成を格納するパッケージ内の独自クラス<br>
currentStaffName・・・担当中スタッフの名前<br>
currentStaffId・・・担当中スタッフのstaffId<br>
cart・・・選択中の商品情報を保持<br>
cachedMenuList・・・DBから受け取ったメニュー情報を格納する<br>
menuContainer・・・メニューカード一覧を格納するHbox<br>
cashGrid・・・残金表<br>
catTotalLabel・・・カート内商品の合計金額


## メソッド createView
外部から呼び出して画面を構成させるためのメソッド。<br>
返り値としてoveralayManagerを返す。
### 処理の流れ
あたらしいBorderPaneをrootとして登録し、パディングと背景色を設定<br>
↓<br>
createTopAreaを呼び出し、返り値をroot.setTopに格納<br>
↓<br>
menuContainerを新しくHboxとして定義、パディング等配置・引き伸ばしの有無を設定<br>
↓<br>
root.setCenterに格納。（現状は空だが、のちのrebuild~メソッドで中身をセットする）<br>
↓<br>
createBottomAreaを呼び出し、返り値をroot.setBottomに格納<br>
↓<br>
refreshDataを呼び出し、最新のデータを画面に反映させる。<br>
↓<br>
rootをModalOverlayManagerの引数にし、画面内overlayに対応できるようにする<br>
↓<br>
openShiftModalを呼び出して、初期画面（会計係入力画面）をセット<br>
↓<br>
this.overlayManagerを返り値とする


## メソッド createTopArea
画面上部の要素を設定するためのメソッド。現在の売り上げや目標売上まであと何個かを右上に、現在の担当者とシフト交代ボタンを左上に表示させる


## メソッド createBottomArea
画面下部の要素を設定するためのメソッド。残金表、管理ボタン、初期化ボタン、合計額表示、清算に進むボタンを表示させる


## メソッド handleResetFromCsv
db内容をcsvに設定した初期値にリセットするまでの経路をナビする。<br>

### 処理の流れ
パスワード用テキストボックスと進むボタンを表示したModal(=ウィンドウ内ポップアップ)を表示<br>
↓user<パスワード入力後進むボタンを押す><br>
DatabaseManagerのgetConfigStringから現行のパスワードを取得<br>
↓<br>
パスワードと入力内容を照合<br>
→違う<br>
.　　違うと表示し、テキストボックスをクリア <br> 
→合致する<br>
.　　DatabaseManagerのresetAndLoadFromCsvを実行<br>
.　　　　→初期化成功<br>
.　　　　　　成功メッセージを表示<br>
.　　　　→初期化失敗<br>
.　　　　　　読み込みエラーが起きた旨を伝えるメッセージを表示


## メソッド rebuilldCashGrid
残額表を更新するためのメソッド。<br>

### 処理の流れ
cashGrid(現在の表内容)をクリアする。<br>
↓<br>
DatabaseManagerのgetCashDrawerを呼び出して現在の残額をdrawerに格納<br>
↓<br>
各硬貨・紙幣の金額・枚数(drawerから取得)をlabel化してcashGridに適用。<br>
(現在5000円以上はif文で弾いている)


## メソッド updateCartTotal
calculateCartTotalを呼び出し、返り値をカート内の合計金額としてtotalに格納。<br>
totalの内容を表示中のcartTotalLabelに適用させる。


## メソッド calculateCartTotal
現在選択中の商品の金額を加算して合計額を返り値として返す。


## メソッド handleCheckout
精算処理への移行をナビゲートするメソッド。<br>
calcurateCartTotalで計算した現在の合計金額をtotalとして格納。<br>

### 処理の流れ
もしtotalが<br>
→0(=商品未選択)なら<br>
.　　商品が選択されていない旨を伝えるalertを作成し表示<br>
→0ではない<br>
.　　CheckoutDialogクラスからインスタンス:dialogを作成。<br>
.　　画面表示と選択商品一覧、商品一覧、合計金額、担当者id、完了後の処理を引数に現在のdialogのshowメソッドを呼び出す


## メソッド rebuildMenuCards
メニューカードを更新するためのメソッド<br>

### 処理の流れ
menuContainer(現在のメニュー一覧表示)をクリア<br>
↓<br>
DatabaseManagertのgetMenuListを呼び出し、現在のメニュー情報をcachedMenuListに格納<br>
↓<br>
各メニューごとにメニューを引数にcreateMenuCardを呼び出して返り値をcardというVboxに格納<br>
↓<br>
カードの幅を設定後、menuContainerにcardを格納


## メソッド createMenuCard
各メニューカードを構成するためのメソッド<br>
DatabaseManagerのMenuItemクラスのインスタンスを引数:itemとして受け取る<br>

### 処理の流れ
あたらしいVBox:cardを作成し、幅やパディングを設定<br>
↓<br>
作成中のitemが売り切れなら背景色をグレーに売り切れでないなら白に設定<br>
↓<br>
引数itemから商品名、価格を受け取り情報を反映させたlabelを作成する<br>
↓<br>
label:warningLabelには在庫量に問題があれば"＊在庫に注意"を問題がなければ空文字を格納<br>
↓<br>
作成した要素をcardに入れて作成されたcardを返す<br>


## メソッド　refreshData
各情報を更新する。<br>

### 処理の流れ
更新系のメソッド(rebuildMenuCards,rebuildCashGrid,updateCartTotal)を呼び出す。<br>
↓<br>
databaseManagerから得る情報などから総売り上げ、総売上個数、現在収支を計算しlabelの情報を置き換える


## メソッド　openStartShiftModal
起動時画面を開かせるメソッド。

### 処理の流れ
案内表示、テキストボックス、読み込み中メッセージを作成してVBox:bodyに入れておく。<br>
↓<br>
overlayManagerのshowModalメソッドをタイトル、body、次に進むボタンのメッセージ、ボタンが押された際の挙動を引数として呼び出す。<br>

#### ボタンが押されたときの挙動<br>
もう情報をロード中<br>
→空値をretrurn<br>

テキストボックスが空<br>
→テキストボックスの入力を促すエラーメッセージを表示<br>

上記二つに該当しない<br>
→テキストボックスを無効化、読み込み中表示を表示させる<br>
↓<br>
「completableFuture.supplyAsync」を実行する処理と完了時処理を引数として与えて実行<br>

##### completableFuture.supplyAsyncの引数とする処理
・実行する処理<br>
gasSyncManagerのfetchAllFromGasを呼び出す。返り値として返すデータを取得できたかの論理型をsyncedに格納<br>
↓<br>
DataBaseManagerのfindOrCreateStaffをテキストボックスに入力された値を引数として呼び出す。返り値としである既存のstaffmemberインスタンスまたは新規staffmemberインスタンスをstaffに格納<br>
↓<br>
syncedとstaffを格納したObject[]を新しく生成し、返り値とする。<br>

・完了時処理<br>
Platform.runLaterから以下を呼び出す<br>

読み込み中表示の非表示化、テキストボックスの無効化を切る<br>
↓<br>
もし、exが空でなければ、exをエラーとしてprintStackTraceを呼び出し、errorLabelの文面をセットしたのち空値を返す
↓<br>
syncedにres[0](実行する処理のsynced)を格納、staffにres[1](実行する処理のstaff)を格納<br>
↓<br>
もしsyncedがfalse(=データ同期に失敗した)なら、Alertとして接続失敗した故オフラインで開始することを表示し、オフラインで開始する<br>
↓<br>
staffのstaffIdとnameをインスタンスのCurrentStaffIdとcurrentStaffNameとして格納し、スタッフ名Labelが空値でなければstaff.nameを表示する文面に適用させる<br>
↓<br>
refreshDataを呼び出す<br>
↓<br>
このポップアップを閉じる<br>


## メソッド　openShiftHandoverModal
シフト交代ポップアップを表示する<br>

### 処理の流れ
DatabaseManagerのgetCashDrawerを呼び出し、返り値のレジ内残高情報をexpectedDrawerに格納<br>
↓<br>
確認した後の実値入力用Map:actualDrawerにexpectedDrawerの内容を格納しておく。<br>
↓<br>
理論残高(=db情報から計算した残高)と実測合計(=actualDrawerから計算した残高)のlabelを準備<br>
↓<br>
actualDrawerのgetOrDefaultを呼び出して、各紙幣・硬貨のカードを構成<br>
↓<br>
備考用のテキストボックスを準備<br>
↓<br>
bodyに各情報を格納する<br>
↓<br>
overlayManagerのshowModalをタイトル、body（画面情報）、レジに戻るボタンとポップアップを閉じる処理のセット、次に進むボタンと次の処理のセットを引数として行う

##### showModalの引数とする次の処理
確認されたレジ内残高の合計と、備考をint:actSum,string:noteTextとして格納<br>
↓<br>
DatabaseManagerのrecordShiftCheckを現在のstaffId,次のstaffId"NEXT",理論残高,actSum(実残高),備考を引数として呼び出す<br>
↓<br>
overlayManagerのlockForShiftHandoverを現在の担当者名、次の担当者名:"次の担当者",処理1(同PC継続),処理2(同PC処理終了)を引数として呼び出す

##### lockForShiftHandoverの引数となる処理
・同PC継続時の処理
CompletableFutureのsupplyAsyncにGasSyncManagerのfetchAllFromGasを設定して呼び出す。
↓上の処理が終わる<br>
エラー値が空値じゃないまたはsyncedがtrueでない時は同期失敗の警告と、ローカルのデータのまま次の担当者に移行することを表示<br>
↓<br>
上のifの結果にかかわらず、refreshData(データの更新処理),overlayManager.unlock,openShiftModal(起動時画面の表示処理)を呼び出す。

・別PCに移行するまたは、会計処理を終わる場合

・同PC継続時の処理
CompletableFutureのsupplyAsyncにGasSyncManagerのfetchAllFromGasを設定して呼び出す。
↓上の処理が終わる<br>
エラー値が空値かつはsyncedがtrueの時は送信完了の通知と、ウィンドウを閉じるためのボタンを表示<br>
↓上の処理のifがfalseの時<br>
失敗したことを示すalert:failに送信に失敗して、Wi-Fi接続環境のもと再試行するように促すメッセージをセットしたのち、failを表示
