package vn.edu.iuh.keymech.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.keymech.exception.BusinessException;
import vn.edu.iuh.keymech.model.Order;
import vn.edu.iuh.keymech.model.OrderItem;
import vn.edu.iuh.keymech.model.enums.OrderStatus;
import vn.edu.iuh.keymech.model.enums.PaymentMethod;
import vn.edu.iuh.keymech.model.enums.PaymentStatus;
import vn.edu.iuh.keymech.repository.OrderRepository;
import vn.edu.iuh.keymech.repository.OrderStockRepository;

@Service
public class OrderCancellationService {

    private final OrderRepository orders;
    private final OrderStockRepository stock;

    public OrderCancellationService(OrderRepository orders, OrderStockRepository stock) {
        this.orders = orders;
        this.stock = stock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void cancelIfPaymentExpired(long id, LocalDateTime now) {
        orders.findLockedById(id).filter(order -> isPaymentExpired(order, now)).ifPresent(this::cancelLocked);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelLocked(Order order) {
        if (order.getCustomRequest() != null) {
            throw new BusinessException("ORDER_NOT_CANCELLABLE", "Không thể hủy đơn Custom sau khi đã chốt báo giá");
        }
        if (order.getPaymentStatus() != PaymentStatus.UNPAID) {
            throw new BusinessException("PAYMENT_NOT_EDITABLE", "Không thể hủy đơn đã thanh toán");
        }
        if (order.getStatus() != OrderStatus.NEW && order.getStatus() != OrderStatus.CONFIRMED) {
            throw new BusinessException("INVALID_TRANSITION", "Trạng thái đơn không cho phép hủy");
        }
        // Khóa sản phẩm theo cùng thứ tự với checkout.
        var items = order.getItems().stream().sorted(Comparator.comparing(item -> item.getProduct().getId())).toList();
        for (OrderItem item : items) {
            if (stock.increaseStock(item.getProduct().getId(), item.getQuantity()) != 1) {
                throw new IllegalStateException("Không thể hoàn tồn khi hủy đơn");
            }
        }
        order.setStatus(OrderStatus.CANCELLED);
    }

    static boolean canCustomerCancel(Order order) {
        return order.getCustomRequest() == null && order.getStatus() == OrderStatus.NEW
            && order.getPaymentStatus() == PaymentStatus.UNPAID;
    }

    static boolean isAwaitingTimedPayment(Order order) {
        return canCustomerCancel(order) && order.getPaymentMethod() == PaymentMethod.BANK_TRANSFER
            && order.getPaymentExpiresAt() != null;
    }

    static boolean isPaymentExpired(Order order, LocalDateTime now) {
        return isAwaitingTimedPayment(order) && !order.getPaymentExpiresAt().isAfter(now);
    }

    static Long remainingPaymentSeconds(Order order, LocalDateTime now) {
        if (!isAwaitingTimedPayment(order)) {
            return null;
        }
        Duration remaining = Duration.between(now, order.getPaymentExpiresAt());
        return Math.max(0L, remaining.getSeconds() + (remaining.getNano() > 0 ? 1 : 0));
    }
}
