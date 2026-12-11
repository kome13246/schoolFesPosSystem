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