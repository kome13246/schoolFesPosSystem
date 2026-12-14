# ModalOverlayManagerについて
主にポップアップなどの制御を担当する機能です。<br>

## 変数一覧
modalBackdrop・・・背景を隠す用の半透明の幕<br>
lockBackdrop・・・シフト交代ロック用の暗幕<br>

## クラス　ModalOverlayManager
他機能がmodaloverlaymanagerを使うときに作る用のクラス<br>
nodeを引数として受け取る<br>

### 処理の流れ
受け取ったnodeをインスタンスのChildrenに入れる<br>
↓<br>
stackpane:modalBackdrop,lockBackdropにデザインを設定し、見えない状態にする<br>
↓<br>
インスタンスのChildrenにmodalBackdropとlockBackdropを入れる<br>


## メソッド　showModal
ポップアップを表示するためのメソッド<br>
引数としてポップアップのタイトル、表示する画面構成のnode、戻るボタンのテキスト、戻るボタンの処理、進むボタンのテキスト、進むボタンの処理、画面幅、画面高さをひいき数として受け取る<br>

### 処理の流れ
表示用のBorderPane:cardを作成し、受け取った画面幅、画面高さ、デザインを適用させる<br>
↓<br>
上部を構成するHbox:headerを作成し、デザインを適用する<br>
↓<br>
受け取ったテキストと押下時の処理を適用させた戻るボタンを作成する<br>
↓<br>
受け取ったタイトルを適用させたlabel:titleLabelを作成し、デザインを適用する<br>
↓<br>
レイアウトを整えるためのRegion:leftSpacer,rightSpaserを作成し、デザインを適用する<br>
↓<br>
headerのchilderenに戻るボタン、タイトルラベル、レイアウト調整用の物を入れる<br>
↓<br>
cardのTopにheaderをセットする<br>
↓<br>
中央部を構成するStackPane:bodyWrapperを作成し、受け取ったnodeを格納する<br>
↓<br>
パディングを設定後、cardのcenterにbodyWrapperをセットする<br>
↓<br>
受け取ったタイトルと押下時の処理を適用させた進むボタンjンを作成し、デザインを適用させ、footerに格納する<br>
↓<br>
cardのbottomにfooterをセットする<br>
↓<br>
cardをmodalBackdropのChildrenにいれ、modalBackdropを表示させる<br>


## メソッド closeModal
ポップアップを閉じるメソッド

### 処理の流れ
modalBackdropのChildrenをクリアする<br>
↓<br>
modalBackdropを非表示にする


## メソッド　lockForShiftHandover
シフト交代時の操作ロック付きポップアップを表示するためのメソッド<br>
交代前スタッフ名、交代後スタッフ名、同PCで継続時の処理、PCでの作業を終える時の処理を引数として受け取る

### 処理の流れ
closeModalを呼び出し残っているポップアップを非表示にする<br>
↓<br>
表示用のVBoxを作成し、デザインを適用する<br>
↓<br>
ロック中を示すlabel:badgeと点検完了を示すlabel:titleを作成<br>
↓<br>
交代前スタッフ名を適用させた案内ラベル:descを作成しデザインを適用する<br>
↓<br>
押下時に同PCで継続時の処理を実行させるよう設定したbutton:ContinueSamePcBtnを作成し、テキストを入れデザインを適用する<br>
↓<br>
押下時にPCでの作業を終える時の処理を実行させるよう設定したbutton:finishThisPcBtnを作成し、テキストを入れデザインを適用する<br>
↓<br>
表示用のVboxのchildrenにbadge,title,desc,継続ボタン,終了ボタンを入れる<br>
↓<br>
lockBackdropのchildrenに表示用のVBoxを入れる<br>
↓<br>
lockBackdropを表示させる<br>


## メソッド　unlock
シフト交代時の操作ロック付きポップアップを閉じるメソッド<br>

### 処理の流れ
lockBackdropのchildrenをクリアする<br>
↓<br>
lockBackdropを非表示にする<br>


## メソッド　createNumberStepper
±とテキストボックスがセットになったHBoxを生成する<br>
初期値,要素幅,文字型修正処理を引数として受け取る

### 処理の流れ
初期値を入れたテキストボックス:fieldを作成し、要素幅を適用させる<br>
↓<br>
テキストフォーマッターで半角数字5桁までの入力のみ受け付けるようにする<br>
↓<br>
入力を受け付ける処理、空の時は0を入れる処理を設定<br>
↓<br>
+/-ボタンをデザインと押されたときに0を下回らないかつ99999を超えないなら加算・見参する処理を設定して作成する<br>
↓<br>
返す用のHBoxに+/-ボタンとテキストボックスを入れ、中央ぞろえにしたのちHBoxを返す