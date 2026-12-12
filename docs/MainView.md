# Mainviewについて
基本画面を構成する機能です。以下はクラスとメソッドについて書いています。


## 環境変数
targetRemainLabel・・・<br>
profitRemainLabel・・・<br>
currentProfitLabel・・・<br>
currentSalesLabel・・・<br>
overlayManager・・・<br>
currentStaffName・・・<br>
currentStaffId・・・<br>
currentStaffLabel・・・<br>
cart・・・<br>
cachedMenuList・・・<br>
menuContainer・・・<br>
cashGrid・・・<br>
catTotalLabel・・・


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