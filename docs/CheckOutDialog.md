# CheckOutDialogについて
会計処理ポップアップ(受け取り金額入力画面、おつり表示画面)を表示するためのクラスです。以下はクラス、メソッドについてです。

## 変数一覧
ALL_DENOMINATIONS・・・全紙幣・硬貨種をいれた配列<br>
ACCEPTED_DENOMINATIONS・・・計算対象の物のみを入れた配列<br>
receivedCash・・・受取金額の内訳を格納<br>
receivedTotalLabel・・・受取金額の総額<br>
changeStatusLabel・・・おつり状態の文面<br>
latestResult・・・おつりの可否と、返すおつりの内訳<br>
latestReceivedTotal・・・直近の受取金額総計<br>
canProceed・・・3枚目への進行可能フラグ<br>
overlayManager・・・<br>
currentCart・・・選択された商品一覧<br>
currentMenuList・・・直近のメニュー情報<br>
currentTotalAmount・・・直近の総額<br>
currentStaffId・・・現在の担当者id<br>
onSaleComplete・・・会計処理完了フラグ<br>


## メソッド　show
最初のポップアップ表示の準備をするためのメソッドです。<br>

### 処理の流れ
引数としてoverlayManager、選択商品情報:cart、メニュー:menuList、総額:totalAmount、担当者Id:staffId 、runnable(onComplete)を受け取り、各情報をインスタンスのoverlayManager,currentCart,currentMenuList,currentTotalAmount,currentStaffId,onSaleCompletedに格納する。<br>
↓<br>
受け取値内訳を格納するMap:receivedCashに、10~10000の各紙幣・硬貨と0(=現在受取枚数)を格納する<br>
↓<br>
受取金額合計:latestReceivedTotalに0をセットし、３枚目への進行可能フラグ:canProceedにfalseをセットする<br>
↓<br>
受取金額入力画面を開くメソッド:showPaymentStepを呼び出す


## メソッド　showPaymentStep
受取金額入力画面を構成する。<br>

### 処理の流れ
大元となるVBox:rootを作成し、デザインを設定<br>
↓<br>
購入明細の大元となるVBox:summaryBoxと明細部分のタイトル:titleLabelを作成し、titleLabelをsummaryBoxに入れる<br>
↓<br>
DatabaseManagerのMenuItemクラスから商品一覧を取得し、注文量が1以上の商品注文の明細を(・<商品名> * <量>　個　＝　<商品単位の総額>円)と表示させるlabelを作成し、summaryBoxのchildrenに入れる<br>
↓<br>
支払金額合計labelを作成し、summaryBoxのChildrenに入れる<br>
↓<br>
入力エリアの大元となるinputBoxと入力案内labelを作成作成<br>
↓<br>
DatabaseManagerのgetCashDrawerを呼び出し、返り値の現在のレジ内残高情報をcurrentDrawerに格納する<br>
↓<br>
受取対象となっている各紙幣・硬貨についてスタイルを設定したVBox:cellを作成<br>
↓<br>
タイトルラベル、金種名ラベルを準備<br>
↓<br>
initialCountに確認中の金種の受取枚数を保存<br>
↓<br>
ModalOverlayManagerのcreateNumberStepperメソッドをinitialCount,要素の幅,カウント変動時の処理を引数として呼び出し、返り値のHBoxをstepperに格納する。<br>
(カウント変動時の処理・・・receivedCashの該当する部分に受取枚数を足し、updateJudgementを呼び出す)<br>
↓<br>
cellのChildrenにラベルとstepperを入れる<br>
↓<br>
inputBoxのChildrenにタイトルとcellのまとまり:gridを入れる<br>
↓<br>
おつり判定エリアの大元となるVBox:judgeBoxをを作成し、デザインを設定。<br>
↓<br>
受取金額とおつり状態を表示するラベルを作成し、judgeBoxのchildrenに入れる<br>
↓<br>
updateJudgementをcurrentDrawerとcurrentTotalAmountを引数に呼び出す。<br>
↓<br>
キャッシュレス決済時用のボタン:cashlessBtnを作成し、デザイン等を整え、押下時にshowCashlessStepを呼び出すよう設定する<br>
↓<br>
キャッシュレス決済時用HBox:cashlessBoxにcashlessBtnを入れる
↓<br>
最初に作成した全体の大元:rootのChildrenにsummaryBoxとinputBoxとjudgeBox,cashlessBoxを入れる<br>
↓<br>
overlayManagerのshowModalをタイトル、root、戻るボタンのテキストと戻る処理、進むボタンのテキストと進む処理を引数として与えて呼び出す。<br>

・進む処理<br>
もしcanProceedがfalseなら精算ができないという旨のalertを設定して表示する。<br>
もしcanProceedがtrueならshowReturnChangeStep(おつり金額表示画面)を呼び出す

## メソッド　updateJudgement
現時点での受取総計やおつり総計、おつりの可不可を計算してインスタンスの情報を更新するメソッド。<br>
現在のレジ内残高、選択商品の総額を引数として受け取る

### 処理の流れ
受取金額の総計を0として作成する<br>
↓<br>
receivedCashの情報から硬貨ごとに受け取り合計を加算する<br>
↓<br>
最終的な受け取り合計をlatestReceivedTotalに代入する<br>
↓<br>
受け取り合計labelを更新する。<br>
↓<br>
おつり量をchangeAmountを受け取り合計-選択商品総額で計算し格納<br>
↓　　　　↓おつり額が0より小さい(=足りない)<br>
↓　　　　changeStatusLabelの金額部を更新し、canProceedをfalseにする。<br>
↓<br>
ChangeCalculatorのcalculateをcurrentDrawer、receivedCash、changeAmountを引数として呼び出し、返り値をlatestResultに格納する<br>
↓　　　　↓latestResultのisPossibleがtrue<br>
↓　　　　おつり可能（おつり：＜おつり額＞円）とchangeStatusLabelを書き換え、canProceedをtrueとする<br>
↓<br>
レジ内残高の都合でおつりが払えないという旨のテキストでchangeStatusLabelを書き換え、canProceedをfalseとする<br>

## メソッド　showReturnChangeStep
返すおつりの内訳の指示を出すメソッド<br>

### 処理の流れ
latestReceivedTotalからcurrentTotalAmountを引いたおつりの総額をchangeAmountとして作成<br>
↓<br>
全体の大元となるVBox:rootとおつり合計を示すラベル:headerを作成<br>
↓<br>
おつり内訳を表示するための領域VBox:listBoxと案内文label:guideを作成<br>
↓　　　　↓おつりが０円なら<br>
↓　　　　おつりなしという情報が書かれたnoneLabelを作成し、listBoxのchildrenに入れる<br>
↓おつりがある<br>
latestResultのreturnMapから返す金額を取得し、各紙幣・硬貨ごとに行labelを作りlistBoxのchildrenに入れる<br>
↓<br>
rootのChildrenにheaderとlistBoxを入れる<br>
↓<br>
overlayManagerのshowModalをタイトル,root,戻るボタンのテキストと戻る処理,進むボタンのテキストと進む処理を引数にして呼び出す
<br>
・戻る処理<br>
showPaymentStepを呼び出す<br>
・進む処理<br>
DatabaseManagerのcompleteSaleメソッドをカート内情報、カート内総額、受取金額合計、おつり総額、受取金額リスト、おつりリスト、担当者Idを引数として呼び出す。<br>
↓<br>
onSaleCompletedがnullじゃなければonSaleCompletedをrunする<br>
↓<br>
ポップアップを閉じる<br>
<br>
＊ここでエラーが出たらエラーのalertを作って表示する。


## メソッド　showCashlessStep
キャッシュレス時処理用のポップアップを構成するメソッド

### 処理の流れ
全体の大元となるVBox:rootと支払合計額を表示するlabel:headerを作成し、デザインを適用する<br>
↓<br>
案内部を構成するVBox:guideBoxを作成し、デザインを適用する<br>
↓<br>
各種案内label:guide,note1,note2を作成しデザインを適用する<br>
↓<br>
guideBoxのChildrenにguide,note1,note2を入れる<br>
↓<br>
rootのChildrenにheader,guideBoxを入れる<br>
↓<br>
overlayManagerのshowModalをタイトル,root,戻るボタンのテキストと戻る処理,進むボタンのテキストと進む処理を引数にして呼び出す
<br>
・戻る処理<br>
showPaymentStepを呼び出す<br>
・進む処理<br>
DatabaseManagerのcompleteCashlessSaleメソッドをカート内情報、カート内総額、受取金額合計、担当者Idを引数として呼び出す。<br>
↓<br>
onSaleCompletedがnullじゃなければonSaleCompletedをrunする<br>
↓<br>
ポップアップを閉じる<br>
<br>
＊ここでエラーが出たらエラーのalertを作って表示する。
