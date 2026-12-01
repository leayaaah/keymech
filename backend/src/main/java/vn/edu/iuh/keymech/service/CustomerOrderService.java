package vn.edu.iuh.keymech.service;

import jakarta.servlet.http.HttpSession;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.keymech.dto.CustomerOrderResponse;
import vn.edu.iuh.keymech.dto.OrderLineResponse;
import vn.edu.iuh.keymech.dto.PageResponse;
import vn.edu.iuh.keymech.exception.BusinessException;
import vn.edu.iuh.keymech.exception.ResourceNotFoundException;
import vn.edu.iuh.keymech.model.CustomRequestComponent;
import vn.edu.iuh.keymech.model.Order;
import vn.edu.iuh.keymech.model.OrderItem;
import vn.edu.iuh.keymech.model.enums.OrderStatus;
import vn.edu.iuh.keymech.repository.OrderItemRepository;
import vn.edu.iuh.keymech.repository.OrderRepository;

@Service
public class CustomerOrderService {

    private static final Sort ORDER_SORT = Sort.by(Sort.Direction.DESC, "orderDate", "id");

    private final OrderRepository orders;
    private final OrderCancellationService cancellations;
    private final CartService cart;
    private final OrderItemRepository orderItems;

    public CustomerOrderService(OrderRepository orders, OrderCancellationService cancellations,
                                CartService cart, OrderItemRepository orderItems) {
        this.orders = orders;
        this.cancellations = cancellations;
        this.cart = cart;
        this.orderItems = orderItems;
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerOrderResponse.Summary> list(long userId, int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "Trang phải từ 0 và kích thước trang phải từ 1 đến 50");
        }
        PageRequest pageable = PageRequest.of(page, size, ORDER_SORT);
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            return PageResponse.of(new PageImpl<>(List.of(), pageable, orders.countByUserId(userId)));
        }
        Page<Order> orderPage = orders.findByUserId(userId, pageable);
        Map<Long, CustomerOrderResponse.PreviewItem> previews = new HashMap<>();
        if (orderPage.hasContent()) {
            var orderIds = orderPage.getContent().stream().map(Order::getId).toList();
            for (var item : orderItems.findOrderPreviews(orderIds)) {
                previews.put(item.getOrderId(), new CustomerOrderResponse.PreviewItem(item.getProductName(), item.getImageUrl()));
            }
        }
        return PageResponse.of(orderPage.map(order ->
            new CustomerOrderResponse.Summary(order.getId(), order.getOrderCode(), order.getOrderDate(),
                order.getStatus(), order.getPaymentMethod(), order.getPaymentStatus(), order.getTotalAmount(),
                previews.get(order.getId()))));
    }

    @Transactional(readOnly = true)
    public CustomerOrderResponse detail(long userId, long id) {
        return toDetail(ownedOrder(userId, id));
    }

    @Transactional(readOnly = true)
    public CustomerOrderResponse.Reorder reorder(long userId, long id, HttpSession session) {
        Order order = ownedOrder(userId, id);
        if (order.getStatus() != OrderStatus.COMPLETED) {
            throw new BusinessException("ORDER_NOT_REORDERABLE", "Chỉ có thể mua lại đơn đã hoàn thành.");
        }
        var custom = order.getCustomRequest();
        if (custom != null) {
            var parts = custom.getComponents().stream()
                .collect(Collectors.toMap(CustomRequestComponent::slot, CustomRequestComponent::productId));
            return new CustomerOrderResponse.Reorder(parts);
        }
        if (order.getItems().isEmpty()) {
            throw new BusinessException("ORDER_NOT_REORDERABLE", "Đơn này không có sản phẩm để mua lại.");
        }
        var quantities = order.getItems().stream()
            .collect(Collectors.toMap(item -> item.getProduct().getId(), OrderItem::getQuantity));
        cart.addOrderItems(quantities, session);
        return new CustomerOrderResponse.Reorder(null);
    }

    private Order ownedOrder(long userId, long id) {
        requirePositiveOrderId(id);
        return orders.findByIdAndUserId(id, userId).orElseThrow(() -> {
            if (orders.existsById(id)) {
                return new AccessDeniedException("Bạn không có quyền xem đơn hàng này");
            }
            return new ResourceNotFoundException("Không tìm thấy đơn hàng");
        });
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CustomerOrderResponse cancel(long userId, long id) {
        requirePositiveOrderId(id);
        Order order = orders.findLockedById(id)
            .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn hàng"));
        if (!order.getUser().getId().equals(userId)) {
            throw new AccessDeniedException("Bạn không có quyền hủy đơn hàng này");
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return toDetail(order);
        }
        if (!OrderCancellationService.canCustomerCancel(order)) {
            throw new BusinessException("ORDER_NOT_CANCELLABLE", "Chỉ có thể hủy đơn mới chưa thanh toán");
        }
        cancellations.cancelLocked(order);
        return toDetail(order);
    }

    private static void requirePositiveOrderId(long id) {
        if (id < 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Mã đơn hàng phải là số nguyên dương");
        }
    }

    private static CustomerOrderResponse toDetail(Order order) {
        return new CustomerOrderResponse(order.getId(), order.getOrderCode(), order.getOrderDate(),
            order.getReceiverName(), order.getReceiverPhone(), order.getShippingAddress(), order.getPaymentMethod(),
            order.getPaymentStatus(), order.getStatus(), order.getTotalAmount(),
            OrderLineResponse.fromItems(order.getItems()),
            OrderCancellationService.remainingPaymentSeconds(order, LocalDateTime.now()),
            OrderCancellationService.canCustomerCancel(order),
            order.getCustomRequest() == null ? null : order.getCustomRequest().getId(), order.getTrackingCode());
    }
}
