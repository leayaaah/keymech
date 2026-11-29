package vn.edu.iuh.keymech.model;

import java.math.BigDecimal;

public record BankTransaction(String id, String reference, Source source, String orderCode, BigDecimal amount,
                              Long orderId, Result result) {
    public enum Source { SIMULATED, STAFF }

    public enum Result { APPLIED, ORDER_NOT_FOUND, WRONG_PAYMENT_METHOD, ORDER_CANCELLED, PAYMENT_EXPIRED, AMOUNT_MISMATCH, ALREADY_PAID }
}
