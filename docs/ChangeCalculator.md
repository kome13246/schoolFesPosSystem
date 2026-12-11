# ChangeCalculatorについて
おつりを計算する機能です。以下はクラスとメソッドについて書いています。

## 環境変数
DEMONIATIONS・・・紙幣・硬貨の金額を降順に格納したint型の配列(10000~10)

## クラス ChangeResult
isPossible・・・おつり可能ならtrue,不可ならfalseを格納する論理型<br>
returnMap・・・おつりを格納するMap。おつり可能な時はこれから返す枚数を出す。

## メソッド Calculate

### 使用する変数など
引数・・・現行の所持紙幣・硬貨枚数Map,受取硬貨・紙幣Map,返すおつりの量<br>
avaliable(使用可能)・・・現行の所持枚数と受け取り枚数を足したMap。おつり返却計算に用いる。<br>
remaining(残り)・・・まだ払いきれてないおつり額を格納（初期値は引数の返すおつりの量）<br>
stock・・・ループ処理時に参照する。avaliableの対象の部分の数値をその都度格納。　<br>
needed・・・残額÷紙幣・硬貨額で算出する理論上必要な枚数。<br>
useCount・・・実際に返せる枚数。neededとstockの小さいほうを格納。

### 処理の流れ

DEMONIATONの各金額（上から）useCountを算出していく<br>
↓<br>
各紙幣・硬貨においての計算終了後、残額が0円となっていればisPossibleにtrueを格納し、返却枚数を記したreturnMapとともに返り値として返す<br>
(isPossibleがfalseでもChangeResultクラスをかえすためreturnMapも返す)