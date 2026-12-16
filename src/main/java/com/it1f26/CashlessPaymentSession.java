package com.it1f26;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 1回のキャッシュレス決済リクエスト（PC → iPhone → Square POS → PC）の状態を保持するクラス。
 */
public class CashlessPaymentSession {

    public enum Status {
        PENDING,    // PCから送信済み・iPhone側でのタップ待ち
        LAUNCHED,   // iPhone側でSquare POSアプリを起動済み・Tap to Pay決済中
        COMPLETED,  // Squareから決済完了コールバックを受信
        CANCELED,   // PC側またはiPhone/Square側でキャンセル
        FAILED      // Square側エラー
    }

    public static class LineItem {
        public final String name;
        public final int quantity;
        public final int subtotal;

        public LineItem(String name, int quantity, int subtotal) {
            this.name = name;
            this.quantity = quantity;
            this.subtotal = subtotal;
        }
    }

    public final String requestId;
    public final int amountYen;
    public final String notes;
    public final List<LineItem> items;
    public final String staffId;
    public final String targetDeviceId;
    public final String targetDeviceName;
    public final long createdAtEpochMs;

    private volatile Status status = Status.PENDING;
    private volatile String transactionId = "";
    private volatile String errorCode = "";
    private volatile String errorMessage = "";
    private volatile long updatedAtEpochMs;
    private volatile boolean completedAfterCancel = false;

    // 同一決済の二重計上を防ぐ冪等性フラグ（自動確定と手動確定の競合を防止）
    private final AtomicBoolean saleRecorded = new AtomicBoolean(false);

    public CashlessPaymentSession(
            String requestId,
            int amountYen,
            String notes,
            List<LineItem> items,
            String staffId) {
        this(requestId, amountYen, notes, items, staffId, "", "");
    }

    public CashlessPaymentSession(String requestId, int amountYen, String notes, List<LineItem> items,
            String staffId, String targetDeviceId, String targetDeviceName) {
        this.targetDeviceId = targetDeviceId == null ? "" : targetDeviceId.trim();
        this.targetDeviceName = targetDeviceName == null ? "" : targetDeviceName.trim();
        this.requestId = requestId;
        this.amountYen = amountYen;
        this.notes = notes == null ? "" : notes;
        this.items = items == null ? List.of() : Collections.unmodifiableList(items);
        this.staffId = staffId == null ? "" : staffId;
        long now = System.currentTimeMillis();
        this.createdAtEpochMs = now;
        this.updatedAtEpochMs = now;
    }

    public Status getStatus() {
        return status;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public long getUpdatedAtEpochMs() {
        return updatedAtEpochMs;
    }

    public boolean isTerminal() {
        Status s = this.status;
        return s == Status.COMPLETED || s == Status.CANCELED || s == Status.FAILED;
    }

    public boolean markSaleRecordedOnce() {
        return saleRecorded.compareAndSet(false, true);
    }

    public boolean isSaleRecorded() {
        return saleRecorded.get();
    }

    /**
     * DB保存に失敗した場合など、売上記録フラグを元に戻して再試行できるようにする。
     */
    public void resetSaleRecorded() {
        saleRecorded.set(false);
    }

    /**
     * PC側でキャンセル（または置き換え）された後に、Square側で決済完了した場合 true。
     */
    public boolean isCompletedAfterCancel() {
        return completedAfterCancel;
    }

    public synchronized boolean markLaunched() {
        if (isTerminal()) {
            return false;
        }
        this.status = Status.LAUNCHED;
        this.updatedAtEpochMs = System.currentTimeMillis();
        return true;
    }

    public synchronized boolean markCompleted(String txId) {
        if (this.status == Status.COMPLETED) {
            return false;
        }
        // 実際にお金が動いた（Square決済完了）事実を優先し、キャンセル後でも COMPLETED へ遷移させる
        this.completedAfterCancel = (this.status == Status.CANCELED || this.status == Status.FAILED);
        this.status = Status.COMPLETED;
        this.transactionId = txId == null ? "" : txId.trim();
        this.errorCode = "";
        this.errorMessage = "";
        this.updatedAtEpochMs = System.currentTimeMillis();
        return true;
    }

    public synchronized boolean markCanceled(String reason) {
        if (isTerminal()) {
            return false;
        }
        this.status = Status.CANCELED;
        this.errorCode = "payment_canceled";
        this.errorMessage = (reason == null || reason.isBlank()) ? "決済がキャンセルされました" : reason;
        this.updatedAtEpochMs = System.currentTimeMillis();
        return true;
    }

    public synchronized boolean markFailed(String code, String message) {
        if (isTerminal()) {
            return false;
        }
        this.status = Status.FAILED;
        this.errorCode = (code == null || code.isBlank()) ? "unknown_error" : code;
        this.errorMessage = (message == null || message.isBlank()) ? "Square決済でエラーが発生しました" : message;
        this.updatedAtEpochMs = System.currentTimeMillis();
        return true;
    }
}
