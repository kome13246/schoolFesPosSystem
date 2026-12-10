package com.it1f26;

import java.util.LinkedHashMap;
import java.util.Map;

public class ChangeCalculator {

    // お釣りとして返す候補の金種（大きい順）
    private static final int[] DENOMINATIONS = {5000, 1000, 500, 100, 50, 10};

    /**
     * 計算結果（お釣り可能か ＋ 返却する金種ごとの枚数）をひとまとめにして返すための箱
     */
    public static class ChangeResult {
        public final boolean isPossible;              // お釣り可能なら true
        public final Map<Integer, Integer> returnMap; // Key: 金種, Value: 返却枚数

        public ChangeResult(boolean isPossible, Map<Integer, Integer> returnMap) {
            this.isPossible = isPossible;
            this.returnMap = returnMap;
        }
    }

    /**
     * お釣り可能判断 ＆ 返却枚数計算
     * @param currentDrawer 今レジに入っているお金（金種 -> 枚数）
     * @param receivedCash  今回お客さんから受け取ったお金（金種 -> 枚数）
     * @param changeAmount  お釣り総額（受取合計 - 商品合計）
     */
    public static ChangeResult calculate(Map<Integer, Integer> currentDrawer,Map<Integer, Integer> receivedCash,int changeAmount) {

        Map<Integer, Integer> returnMap = new LinkedHashMap<>();
        for (int denom : DENOMINATIONS) {
            returnMap.put(denom, 0);
        }

        // 受取金額が足りない場合は即 NG
        if (changeAmount < 0) {
            return new ChangeResult(false, returnMap);
        }
        // お釣り0円（ぴったり）なら即 OK
        if (changeAmount == 0) {
            return new ChangeResult(true, returnMap);
        }

        // 1. 「今レジにある枚数 ＋ 今回受け取った枚数」の合計在庫を作る
        Map<Integer, Integer> available = new LinkedHashMap<>();
        for (int denom : DENOMINATIONS) {
            int inDrawer = currentDrawer.getOrDefault(denom, 0);
            int received = receivedCash.getOrDefault(denom, 0);
            available.put(denom, inDrawer + received);
        }

        // 2. 大きい金種から順に、お釣り金額を引き当てていく
        int remaining = changeAmount;
        for (int denom : DENOMINATIONS) {
            int stock = available.getOrDefault(denom, 0);
            if (stock > 0 && remaining >= denom) {
                int needed = remaining / denom;          // 理論上何枚欲しいか
                int useCount = Math.min(needed, stock);  // 実際に手元から出せる枚数

                returnMap.put(denom, useCount);
                remaining -= denom * useCount;
            }
        }

        // 3. 残り金額が 0円 になっていれば「お釣り可能」
        boolean isPossible = (remaining == 0);
        return new ChangeResult(isPossible, returnMap);
    }
}