# AdminDialogについて
管理処理ポップアップを表示するための機能です<br>

## 変数一覧
EXCHANGE_DENOMINATIONS・・・両替に対応した金種を格納した配列<br>
currentStaffName・・・現在の担当スタッフの名前<br>
currentStaffId・・・現在の担当スタッフのスタッフid

## メソッド　show
各メソッドを呼び出し画面を構成するためのメソッド<br>
pverlayManager,スタッフid,スタッフ名,onUpdated処理を引数として受け取る<br>

### 処理の流れ
インスタンスのcurrentStaffIdに引数のスタッフidがnullか空値なら"S00"を、引数にちゃんと入っているならスタッフidを格納し、currentStaffNameにスタッフ名がnullなら空値を、null出ないならスタッフ名を格納する<br>
↓<br>
タブをまとめる要素tabPaneを作成し、タブに閉じるボタンを表示しないよう設定する<br>
↓<br>
createStockTabContentを呼び出し、返り値をタイトルとともにまとめて在庫補充用タブ:stockTabとして作成する<br>
↓<br>
createSoldOutTabContentを呼び出し、返り値をタイトルとともにまとめて売切状態管理用タブ:soldOutTabとして作成する<br>
↓<br>
createCashTabContentを呼び出し、返り値をタイトルとともにまとめて両替用タブ:cashTabとして作成する<br>
↓<br>
createInitTabContentをonUpdated処理を引数として呼び出し、返り値をタイトルとともにまとめて初期化用タブ:initTabとして作成する<br>
↓<br>
tabPaneのtabsにstockTab,soldOutTab,cashTab,initTabを入れる<br>
↓<br>
overlayManagerのshowModalをタイトル,tabPane,戻るボタンのテキストと戻る処理,画面幅・高さを引数として呼び出す<br>

・戻る処理<br>
onUpdatedがnull出ないなら実行したのちcloseModalを実行する<br>


## メソッド　createStockTabContent
在庫補充タブを構成するためのメソッド<br>

### 処理の流れ
返り値となる大元VBox:containerと案内label:descを作成し、デザインを適用する<br>
↓<br>
databaseManageのgetTotalAdditionalExpenseを呼び出し、現在の総追加費用を取得して、それらを適用した総追加費用label:totalExpenseLabelを作成し、デザインを適用する<br>
↓<br>
containerのChildrenにdescとtotalExpenseLabelを入れる<br>
↓<br>
新しいlistview:expenseHistoryListを作成し、デザインを適用後、DatabaseManagerのgetExpenseLogsの返り値をすべてItemに入れる<br>
↓<br>
DatabaseManagerのgetIngredientListを呼び出し返り値を材料リスト:listに入れる<br>
↓<br>
各商品ごとにHbox:rowを作成し、材料名label,在庫量label,マイナス１ボタン,案内label,追加量打ち込み用テキストボックス,追加費用打ち込み用テキストボックス,補充確定ボタン,補充確定ボタン押下時の処理を設定する<br>
↓<br>
containerのChildrenにrowを入れる<br>
↓<br>
補充履歴のタイトルlabel:historyTitleを作成しデザインを適用する<br>
↓<br>
containerのChildrenにhistorytitleとexpenseHistoryListを入れる<br>
↓<br>
containerを返す<br>

・補充確定ボタン押下時の処理<br>
＜補充量と費用がともに0以下＞<br>
<br>
入力不足を示すalertを作成し表示<br>
<br>
＜上でない＞<br>
<br>
→DatabaseManagerのaddIngredientStockWithExpenseを商品id,数量,費用,担当者名を引数として呼び出したのち、在庫量に数量を足す<br>
↓<br>
残り在庫量labelを更新<br>
↓<br>
総追加費用labalを更新<br>
↓<br>
補充ログを再度取得し表示を新しいものに差し替える<br>
↓<br>
補充完了を表すalertを表示させる<br>


## メソッド　createCashTabContent
両替タブを構成するメソッド<br>

### 処理の流れ
返り値となる大元VBox:container、テキストボックスの説明staffLabelを作成し、デザインを設定する<br>
↓<br>
両替者名を入力するためのテキストボックス:staffFieldを作成し、幅とガイド文を設定する<br>
↓<br>
staffLabelとstaffFIeldを入れたHBox:staffBoxを作成し、中央ぞろえに設定する<br>
↓<br>
DatabaseManagerのgetCashDrawerを呼び出し返り値をレジ内残高内訳の変更前値Map:initialDrawerを作成し、それのコピーを変更後のレジ内残高内訳Map:editingDrawerとして作成する<br>
↓<br>
calcTotalをinitialDrawerを引数として呼び出し、返り値をint型の配列:initialTotalに格納する<br>
↓<br>
initialTotalを参照して変更前の残高と変更後の残高を表示するlabel:beforeLabel,afterLabelを作成する<br>
↓<br>
金種ごとの残高追加カードゾーンをまとめるGridPane:gridを作成し、デザインを適用する<br>
↓<br>
列番号を作成し、初期値0を入れておく<br>
↓ここから各金種ごとに<br>
追加用カードVBox:cellを作成し、デザインを適用する<br>
↓<br>
金種label:dLabelを作成し、デザインを適用する<br>
↓<br>
ModalOverlayManagerのcreateNumberStepperを初期値,要素幅,カウント変動時の処理を引数にして呼び出し、返り値の+/-付きテキストボックスをHBox:stepperとして作成する<br>
↓<br>
gridのcol列にdLabelとstepperを入れたcellを入れ、列番号を1足す<br>
↓ループここまで<br>
ログ部のタイトルlabel:historyTitleを作成しデザインを適用<br>
↓<br>
DatabaseManagerのgetExchangeLogsを呼び出し返り値を作成してデザインの適用をしておいたログ表示用ListView:historyListのItemに入れる<br>
↓<br>
確定ボタンを作成し、デザインと押下時の処理を適用する<br>
↓<br>
containerのChildrenに各要素を入れる<br>
↓<br>
containerを返す<br>
<br>
・確定ボタン押下時の処理<br>
staff名入力用テキストボックスの内容をstaffNameとして格納<br>
↓<br>
staffNameが空なら入力不足を示すalertを作成・表示して処理を終える<br>
↓<br>
DatabaseManagerのfindOrCreateStaffをstaffNameを引数として呼び出し、返り値として帰ってくる既存又は新規StaffMemberインスタンスをexecStaffに格納する<br>
↓<br>
DatabaseManagerのupdateCashDrawerを変更後のレジ内残高内訳とexacStaffのstaffIdを引数として呼び出す<br>
↓<br>
変更前合計labelと変更後合計labelの数値を新しいものに適用する<br>
↓<br>
担当者による両替の記録が完了した旨のalertを作成して表示する<br>


## メソッド　createInitTabContent
スプレッドシートから初期値を読み込みシステムを初期化するためのタブを構成するためのメソッド<br>
引数としてrunnable:onUpdatedを受け取る

### 処理の流れ
返り値となる大元VBox:containerを作成し、デザインを適用する<br>
↓<br>
注意表示を入れるVBox:warnBox,注意表示文label:warnTitle,注意案内:warnDescを作成し、デザインを適用する<br>
↓<br>
warnBoxのChildrenにwarnTitleとwarnDescを入れる<br>
↓<br>
担当者名・パスワード入力フォームをまとめるGridPane:formGridを作成し、デザインを整える<br>
↓<br>
担当者名用テキストボックス:staffField,パスワード用のテキストボックス:passField,各テキストボックスの説明ラベルを作成しデザインを整える<br>
↓<br>
formGridの0行目に担当者テキストボックス説明labelとstaffFieldを、1行目にパスワード用テキストボックス説明とpassFieldを入れる<br>
↓<br>
読み込み待ちをあらわすぐるぐる表示:spinner,label;loadingLabelを作成し、デザインを適用させたのち、loading中HBox:loadingBoxに入れる<br>
↓<br>
ログゾーンを作成し、DatabaseManagerのgetInitLogsを適用させたlist:intiHistoryListを作成する<Br>
↓<br>
初期化ボタンを作成し、タイトル・デザイン・押下時処理を適用する<br>
↓<br>
containerのChildrenに各要素を入れる<br>
↓<br>
containerを返す<br>
<br>
・初期化ボタン押下時の処理
staffFieldの入力内容をexecName,passFieldの入力内容をinputPassとして格納する<br>
↓<br>
staffFieldが空なら入力不足を示すalertを表示したのち処理を終了する<br>
↓<br>
DatabaseManagerのverifyAdminPasswordをinputPassを引数として呼び出したときの帰り値がfalse(=入力パスワードが間違っている)ならパスワードが正しくない旨のalertを作成し、表示したのち処理を終了する<br>
↓<br>
初期化前の最終確認alert:confirmを作成し、表示する<br>
↓<br>
もし確認alertで押されたボタンがOKボタンでない又は何も押されていないなら処理を終了する<br>
↓<br>
初期化ボタン、テキストボックスの表示を止め、loadingBoxを表示させる<br>
↓<br>
CompletbleFutureのrunAsyncでDatabaseManagerのexecuteSystemInitializationを担当者名を引数に呼び出す<br>
↓処理が完了する<br>
初期化ボタン、テキストボックスの表示し、loadingBoxを非表示にさせる<br>
↓
もしエラーが出ていたらエラーが出た旨のalertを作成し表示したのち処理を終了する<br>
↓<br>
パスワードのテキストボックスをクリアする<br>
↓<br>
初期化実行ログを更新する<br>
↓<br>
onUpdatedがあるならonUpdatedを実行する<br>
↓<br>
初期化成功の旨を表示するalertを作成し、表示する<br>


## メソッド　calcTotal
レジ内残高の合計値を計算するメソッド<br>
引数としてレジ内残高情報Mapを受け取る<br>
各要素のキー＊バリューを加算していき合計を返す<br>


## メソッド　updateDiffLabel
変更後総額labelの情報を更新するためのメソッド<br>
変更前総額,変更後レジ内訳,変更後総額labelを引数として受け取る<br>

### 処理の流れ
calcTotalを変更後レジ内訳を引数に呼び出し返り値となる変更後総額をcurrentTotalに格納する<Br>
↓<bt>
変更前総額との差額を計算しdiffに格納する<br>
↓<br>
diffTextとして+/-＜diff＞円を格納するため、diff>0なら+を文頭に足し、文末に円を入れた文を作成する<br>
例(+200円)<br>
↓<br>
変更後labelの情報とデザインを更新する