package vn.edu.iuh.keymech.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.keymech.dto.OrderLineResponse;
import vn.edu.iuh.keymech.dto.PageResponse;
import vn.edu.iuh.keymech.dto.StaffOrderResponse;
import vn.edu.iuh.keymech.exception.BusinessException;
import vn.edu.iuh.keymech.exception.ResourceNotFoundException;
import vn.edu.iuh.keymech.model.Order;
import vn.edu.iuh.keymech.model.OrderItem;
import vn.edu.iuh.keymech.model.enums.OrderStatus;
import vn.edu.iuh.keymech.model.enums.PaymentStatus;
import vn.edu.iuh.keymech.repository.OrderRepository;
import vn.edu.iuh.keymech.repository.OrderStockRepository;

@Service
public class StaffOrderService {

    private static final BigDecimal MAX_ORDER_TOTAL = new BigDecimal("99999999999999");

    private final OrderRepository orders;
    private final OrderStockRepository stock;
    private final BankPaymentService payments;
    private final OrderCancellationService cancellations;
    private final CustomRequestService customRequests;

    public StaffOrderService(OrderRepository orders, OrderStockRepository stock, BankPaymentService payments,
                             OrderCancellationService cancellations, CustomRequestService customRequests) {
        this.orders = orders;
        this.stock = stock;
        this.payments = payments;
        this.cancellations = cancellations;
        this.customRequests = customRequests;
    }

    @Transactional(readOnly = true)
    public PageResponse<StaffOrderResponse.Summary> list(String keyword, LocalDate fromDate,
            LocalDate toDate, OrderStatus status, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw invalid("Trang phải từ 0 và kích thước trang phải từ 1 đến 50");
        }
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw invalid("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
        }
        String term = keyword == null || keyword.isBlank() ? null : keyword.strip();
        LocalDateTime fromTime = fromDate == null ? null : fromDate.atStartOfDay();
        // orders.order_date có độ chính xác đến giây và lưu theo giờ nghiệp vụ.
        LocalDateTime toTime = toDate == null ? null : toDate.atTime(23, 59, 59);
        PageRequest pageable = PageRequest.of(page, size);
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            long total = orders.countStaffOrders(term, fromTime, toTime, status);
            return PageResponse.of(new PageImpl<>(List.of(), pageable, total));
        }
        return PageResponse.of(orders.findStaffOrders(term, fromTime, toTime, status, pageable)
            .map(this::toSummary));
    }

    @Transactional(readOnly = true)
    public StaffOrderResponse detail(long id) {
        return toDetail(orders.findStaffDetailById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng")));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StaffOrderResponse updateQuantity(long id, long itemId, int quantity) {
        if (quantity < 1) {
            throw invalid("Số lượng phải là số nguyên dương");
        }
        Order order = lockedOrder(id);
        if (order.getCustomRequest() != null) {
            throw new BusinessException("ORDER_NOT_EDITABLE", "Không thể sửa cấu hình của đơn Custom đã chốt báo giá");
        }
        OrderItem line = order.getItems().stream()
            .filter(item -> item.getId().equals(itemId))
            .findFirst()
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dòng hàng trong đơn"));
        if (order.getStatus() != OrderStatus.NEW && order.getStatus() != OrderStatus.CONFIRMED) {
            throw new BusinessException("ORDER_NOT_EDITABLE", "Trạng thái đơn không cho phép sửa số lượng");
        }

        if (order.getPaymentStatus() == PaymentStatus.PAID) {
            throw new BusinessException("PAYMENT_NOT_EDITABLE", "Không thể sửa số lượng của đơn đã thanh toán");
        }

        int delta = quantity - line.getQuantity();
        Long productId = line.getProduct().getId();
        // Kiểm tra tồn bằng UPDATE có điều kiện trước. Nếu tổng tiền sai, transaction hoàn lại phần đã trừ.
        if (delta > 0 && stock.decreaseStock(productId, delta) != 1) {
            throw new BusinessException("OUT_OF_STOCK", "Sản phẩm không còn đủ hàng");
        }

        BigDecimal total = order.getItems().stream()
            .map(item -> lineTotal(item, item == line ? quantity : item.getQuantity()))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(MAX_ORDER_TOTAL) > 0) {
            throw invalid("Số lượng làm tổng tiền đơn hàng vượt giới hạn");
        }
        if (delta < 0 && stock.increaseStock(productId, -delta) != 1) {
            throw new BusinessException("OUT_OF_STOCK", "Không thể hoàn tồn cho sản phẩm");
        }
        line.setQuantity(quantity);
        order.setTotalAmount(total);
        return toDetail(order);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StaffOrderResponse updateStatus(long id, OrderStatus next, String trackingCode, long actorId) {
        Order order = lockedOrder(id);
        if (!permitsTransition(order.getStatus(), next)) {
            throw new BusinessException("INVALID_TRANSITION", "Không thể chuyển đơn sang trạng thái yêu cầu");
        }
        if (next == OrderStatus.CANCELLED) {
            cancellations.cancelLocked(order);
            return toDetail(order);
        }
        if (OrderCancellationService.isAwaitingTimedPayment(order)) {
            throw new BusinessException("PAYMENT_REQUIRED", "Vui lòng xác nhận thanh toán trước khi xác nhận đơn");
        }
        boolean customOrder = order.getCustomRequest() != null;
        if (trackingCode != null && (!customOrder || next != OrderStatus.SHIPPING)) {
            throw invalid("Mã vận đơn chỉ được nhập khi chuyển đơn Custom sang đang giao");
        }
        if (customOrder) {
            if (next == OrderStatus.COMPLETED && order.getPaymentStatus() != PaymentStatus.PAID) {
                throw new BusinessException("PAYMENT_REQUIRED", "Vui lòng xác nhận đã thu COD trước khi hoàn thành đơn");
            }
            customRequests.updateDelivery(order, next, actorId);
            if (trackingCode != null && !trackingCode.isBlank()) order.setTrackingCode(trackingCode.strip());
        }
        order.setStatus(next);
        return toDetail(order);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StaffOrderResponse updatePayment(long id, PaymentStatus next) {
        Order order = lockedOrder(id);
        if (order.getCustomRequest() != null && order.getStatus() != OrderStatus.SHIPPING) {
            throw new BusinessException("PAYMENT_NOT_EDITABLE", "Chỉ xác nhận đã thu COD khi đơn Custom đang giao");
        }
        payments.confirmFromStaff(order, next);
        return toDetail(order);
    }

    private Order lockedOrder(long id) {
        return orders.findLockedById(id).orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));
    }

    private static boolean permitsTransition(OrderStatus current, OrderStatus next) {
        return switch (current) {
            case NEW -> next == OrderStatus.CONFIRMED || next == OrderStatus.CANCELLED;
            case CONFIRMED -> next == OrderStatus.SHIPPING || next == OrderStatus.CANCELLED;
            case SHIPPING -> next == OrderStatus.COMPLETED;
            case COMPLETED, CANCELLED -> false;
        };
    }

    private StaffOrderResponse.Summary toSummary(Order order) {
        var customer = order.getUser();
        var customRequest = order.getCustomRequest();
        return new StaffOrderResponse.Summary(order.getId(), order.getOrderCode(), customer.getId(),
            customer.getFullName(), customer.getEmail(), order.getOrderDate(), order.getStatus(),
            order.getPaymentStatus(), order.getTotalAmount(), customRequest == null ? null : customRequest.getId());
    }

    private StaffOrderResponse toDetail(Order order) {
        var customer = order.getUser();
        var customRequest = order.getCustomRequest();
        return new StaffOrderResponse(order.getId(), order.getOrderCode(), customer.getId(), customer.getFullName(),
            customer.getEmail(), order.getOrderDate(), order.getReceiverName(), order.getReceiverPhone(),
            order.getShippingAddress(), order.getPaymentMethod(), order.getPaymentStatus(),
            order.getStatus(), order.getTotalAmount(), OrderLineResponse.fromItems(order.getItems()),
            customRequest == null ? null : customRequest.getId(), customRequest == null ? null : customRequest.getStatus(),
            order.getTrackingCode());
    }

    private static BigDecimal lineTotal(OrderItem item, int quantity) {
        return item.getUnitPrice().multiply(BigDecimal.valueOf(quantity));
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }
}
