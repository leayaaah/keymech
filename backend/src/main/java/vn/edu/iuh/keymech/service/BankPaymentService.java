package vn.edu.iuh.keymech.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.keymech.exception.BusinessException;
import vn.edu.iuh.keymech.exception.ResourceNotFoundException;
import vn.edu.iuh.keymech.model.BankTransaction;
import vn.edu.iuh.keymech.model.BankTransaction.Result;
import vn.edu.iuh.keymech.model.BankTransaction.Source;
import vn.edu.iuh.keymech.model.Order;
import vn.edu.iuh.keymech.model.enums.OrderStatus;
import vn.edu.iuh.keymech.model.enums.PaymentMethod;
import vn.edu.iuh.keymech.model.enums.PaymentStatus;
import vn.edu.iuh.keymech.repository.BankTransactionRepository;
import vn.edu.iuh.keymech.repository.OrderRepository;

@Service
public class BankPaymentService {

    private static final String DEMO_PREFIX = "DEMO:";
    private static final String STAFF_PREFIX = "STAFF:";
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999999999");

    private final OrderRepository orders;
    private final BankTransactionRepository transactions;

    public BankPaymentService(OrderRepository orders, BankTransactionRepository transactions) {
        this.orders = orders;
        this.transactions = transactions;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BankTransaction handleBankWebhook(String reference, String orderCode, BigDecimal amount) {
        if (reference == null || reference.isBlank() || reference.length() > 128
                || !reference.equals(reference.strip()) || reference.startsWith(DEMO_PREFIX)
                || reference.startsWith(STAFF_PREFIX) || orderCode == null || orderCode.length() > 128
                || amount == null || amount.stripTrailingZeros().scale() > 0 || amount.abs().compareTo(MAX_AMOUNT) > 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Dữ liệu chuyển khoản không hợp lệ");
        }
        return transactions.findByReference(reference)
            .map(saved -> requireSameEvent(saved, orderCode, amount))
            .orElseGet(() -> {
                Order order = orders.findIdByOrderCode(orderCode).flatMap(orders::findLockedById)
                    .filter(found -> found.getOrderCode().equals(orderCode)).orElse(null);
                return applyBankEvent(reference, orderCode, amount, order);
            });
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public BankTransaction simulateTransfer(long customerId, long orderId) {
        if (orderId < 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Mã đơn hàng phải là số nguyên dương");
        }
        Order order = orders.findLockedById(orderId)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));
        if (!order.getUser().getId().equals(customerId)) {
            throw new AccessDeniedException("Bạn không có quyền thanh toán đơn hàng này");
        }
        String reference = DEMO_PREFIX + orderId;
        return transactions.findByReference(reference)
            .orElseGet(() -> applyBankEvent(reference, order.getOrderCode(), order.getTotalAmount(), order));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void confirmFromStaff(Order lockedOrder, PaymentStatus next) {
        if (next != PaymentStatus.PAID || lockedOrder.getStatus() == OrderStatus.CANCELLED
                || lockedOrder.getPaymentStatus() != PaymentStatus.UNPAID) {
            throw new BusinessException("PAYMENT_NOT_EDITABLE", "Không thể cập nhật thanh toán cho đơn hàng này");
        }
        if (OrderCancellationService.isPaymentExpired(lockedOrder, LocalDateTime.now())) {
            throw new BusinessException("PAYMENT_EXPIRED", "Đơn hàng đã hết thời hạn thanh toán");
        }
        settle(lockedOrder, STAFF_PREFIX + UUID.randomUUID(), Source.STAFF,
            lockedOrder.getOrderCode(), lockedOrder.getTotalAmount(), Result.APPLIED);
    }

    private BankTransaction applyBankEvent(String reference, String orderCode, BigDecimal amount, Order order) {
        return requireSameEvent(settle(order, reference, Source.SIMULATED, orderCode, amount,
            evaluate(order, amount)), orderCode, amount);
    }

    private BankTransaction settle(Order order, String reference, Source source, String orderCode,
                                   BigDecimal amount, Result result) {
        String id = UUID.randomUUID().toString();
        Long orderId = order == null ? null : order.getId();
        BankTransaction saved = transactions.saveOnce(new BankTransaction(id, reference, source, orderCode,
            amount, orderId, result));
        if (saved.id().equals(id) && result == Result.APPLIED) {
            order.setPaymentStatus(PaymentStatus.PAID);
        }
        return saved;
    }

    private static Result evaluate(Order order, BigDecimal amount) {
        if (order == null) return Result.ORDER_NOT_FOUND;
        if (order.getPaymentMethod() != PaymentMethod.BANK_TRANSFER) return Result.WRONG_PAYMENT_METHOD;
        if (order.getStatus() == OrderStatus.CANCELLED) return Result.ORDER_CANCELLED;
        if (OrderCancellationService.isPaymentExpired(order, LocalDateTime.now())) return Result.PAYMENT_EXPIRED;
        if (order.getTotalAmount().compareTo(amount) != 0) return Result.AMOUNT_MISMATCH;
        if (order.getPaymentStatus() != PaymentStatus.UNPAID) return Result.ALREADY_PAID;
        return Result.APPLIED;
    }

    private static BankTransaction requireSameEvent(BankTransaction saved, String orderCode, BigDecimal amount) {
        if (!saved.orderCode().equals(orderCode) || saved.amount().compareTo(amount) != 0) {
            throw new BusinessException("BANK_REFERENCE_CONFLICT", "Mã tham chiếu đã được dùng cho giao dịch khác");
        }
        return saved;
    }
}
