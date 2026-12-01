package vn.edu.iuh.keymech.service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.keymech.dto.CustomRequestInput;
import vn.edu.iuh.keymech.dto.CustomRequestResponse;
import vn.edu.iuh.keymech.dto.PageResponse;
import vn.edu.iuh.keymech.exception.BusinessException;
import vn.edu.iuh.keymech.exception.ResourceNotFoundException;
import vn.edu.iuh.keymech.model.CustomRequest;
import vn.edu.iuh.keymech.model.CustomRequestComponent;
import vn.edu.iuh.keymech.model.CustomRequestHistory;
import vn.edu.iuh.keymech.model.Order;
import vn.edu.iuh.keymech.model.OrderItem;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.model.enums.CustomStatus;
import vn.edu.iuh.keymech.model.enums.OrderStatus;
import vn.edu.iuh.keymech.model.enums.PaymentMethod;
import vn.edu.iuh.keymech.model.enums.VisibilityStatus;
import vn.edu.iuh.keymech.repository.CustomRequestHistoryRepository;
import vn.edu.iuh.keymech.repository.CustomRequestRepository;
import vn.edu.iuh.keymech.repository.OrderRepository;
import vn.edu.iuh.keymech.repository.OrderStockRepository;
import vn.edu.iuh.keymech.repository.ProductRepository;
import vn.edu.iuh.keymech.repository.UserRepository;
import vn.edu.iuh.keymech.util.CodeGenerator;

import static vn.edu.iuh.keymech.model.enums.CustomStatus.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomRequestService {
    private static final Map<CustomStatus, Set<CustomStatus>> TRANSITIONS = Map.of(
            PENDING, Set.of(QUOTED, REJECTED, CANCELLED),
            QUOTED, Set.of(ACCEPTED, CANCELLED),
            ACCEPTED, Set.of(IN_PROGRESS),
            IN_PROGRESS, Set.of(READY_TO_SHIP, COMPLETED),
            READY_TO_SHIP, Set.of(COMPLETED));

    private final CustomRequestRepository requests;
    private final CustomRequestHistoryRepository history;
    private final UserRepository users;
    private final ProductRepository products;
    private final CustomCatalogService catalog;
    private final OrderRepository orders;
    private final OrderStockRepository stock;
    private final ApplicationEventPublisher events;

    @Transactional
    public CustomRequestResponse create(long actorId, CustomRequestInput input) {
        var selection = catalog.select(input);
        CustomRequest request = new CustomRequest();
        String code = UUID.randomUUID().toString().replace("-", "");
        request.setRequestCode("CUS-" + code.substring(0, 26));
        request.setUser(users.getReferenceById(actorId));
        request.setLayout(selection.layout());
        String switchPrefix = selection.switchType() + CustomRequestResponse.SWITCH_SEPARATOR;
        request.setSwitchType(switchPrefix + truncate(selection.switchName(), 80 - switchPrefix.length()));
        if (!selection.caseMaterial().isBlank())
            request.setCaseMaterial(truncate(selection.caseMaterial(), 20));
        request.setKeycapSet(truncate(selection.keycapName(), 120));
        request.setHotSwap(selection.hotSwap());
        request.getComponents().addAll(selection.components());
        request.setBudget(input.budget());
        request.setNote(input.note());
        requests.save(request);
        record(request, null, "Đã gửi yêu cầu Custom.", actorId);
        return detail(request, false);
    }

    public PageResponse<CustomRequestResponse> listMine(long userId, int page, int size) {
        return summarize(requests.findByUserId(userId, pagination(page, size)), false);
    }

    public PageResponse<CustomRequestResponse> listForStaff(CustomStatus status, int page, int size) {
        var pageable = pagination(page, size);
        return summarize(status == null ? requests.findAll(pageable) : requests.findByStatus(status, pageable), true);
    }

    public CustomRequestResponse getMine(long userId, long id) {
        return detail(requests.findByIdAndUserId(id, userId).orElseThrow(this::notFound), false);
    }

    public CustomRequestResponse getForStaff(long id) {
        return detail(requests.findById(id).orElseThrow(this::notFound), true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CustomRequestResponse accept(long userId, long id, CustomRequestInput.Accept input) {
        CustomRequest request = lockMine(id, userId);
        Order existingOrder = orders.findByCustomRequestId(id).orElse(null);
        if (request.getStatus() != QUOTED && existingOrder == null) throw invalidTransition();
        if (request.getQuotedPrice() == null || request.getQuotedPrice().compareTo(input.quotedPrice()) != 0) {
            throw new BusinessException("QUOTE_CHANGED", "Báo giá đã thay đổi. Vui lòng tải lại.");
        }
        if (existingOrder != null) return detail(request, false, existingOrder);

        Order order = createOrder(request, input);
        transition(request, ACCEPTED, "Khách đồng ý báo giá.", userId);
        return detail(request, false, order);
    }

    private Order createOrder(CustomRequest request, CustomRequestInput.Accept input) {
        if (request.getComponents().isEmpty()) {
            throw new BusinessException("CUSTOM_COMPONENT_UNAVAILABLE",
                    "Yêu cầu cũ chưa có danh sách linh kiện. Vui lòng tạo yêu cầu Custom mới.");
        }

        Order order = new Order();
        order.setOrderCode(CodeGenerator.orderCode());
        order.setUser(request.getUser());
        order.setCustomRequest(request);
        order.setReceiverName(input.receiverName().strip());
        order.setReceiverPhone(input.receiverPhone().strip());
        order.setShippingAddress(input.shippingAddress().strip());
        order.setPaymentMethod(PaymentMethod.COD);
        order.setStatus(OrderStatus.CONFIRMED);
        order.setTotalAmount(request.getQuotedPrice());

        // Cùng thứ tự khóa sản phẩm với checkout để tránh tranh chấp giữa các đơn.
        var components = request.getComponents().stream()
                .sorted(Comparator.comparing(CustomRequestComponent::productId)).toList();
        for (var component : components) {
            var product = stock.findForCheckout(component.productId())
                    .filter(part -> part.getCategory().getStatus() == VisibilityStatus.ACTIVE)
                    .orElseThrow(this::outOfStock);
            if (stock.decreaseStock(component.productId(), component.quantity()) != 1) throw outOfStock();

            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setProduct(product);
            item.setQuantity(component.quantity());
            item.setUnitPrice(component.unitPrice());
            order.getItems().add(item);
        }
        return orders.save(order);
    }

    @Transactional
    public CustomRequestResponse decline(long userId, long id, String note) {
        CustomRequest request = lockMine(id, userId);
        CustomStatus status = request.getStatus();
        if (status != PENDING && status != QUOTED)
            throw invalidTransition();
        if (note == null || note.isBlank()) {
            note = status == QUOTED ? "Khách từ chối báo giá." : "Khách hủy yêu cầu.";
        }
        transition(request, CANCELLED, note, userId);
        return detail(request, false);
    }

    @Transactional
    public CustomRequestResponse quote(long id, long actorId, CustomRequestInput.Quote input) {
        CustomRequest request = requests.lockById(id).orElseThrow(this::notFound);
        CustomStatus status = request.getStatus();
        if (status != PENDING && status != QUOTED)
            throw invalidTransition();
        request.setQuotedPrice(input.quotedPrice());
        // Ghi lần lưu báo giá vào lịch sử hiện có, giữ nguyên trạng thái.
        record(request, status, input.quoteNote(), actorId);
        return detail(request, true);
    }

    @Transactional
    public CustomRequestResponse changeStatus(long id, long actorId, CustomRequestInput.Transition input) {
        if (input.status() == ACCEPTED) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Chỉ khách hàng được đồng ý báo giá.");
        }
        CustomRequest request = requests.lockById(id).orElseThrow(this::notFound);
        Order order = orders.findByCustomRequestId(id).orElse(null);
        if ((input.status() == COMPLETED && order != null) || (input.status() == READY_TO_SHIP && order == null)) {
            throw invalidTransition();
        }
        transition(request, input.status(), input.note(), actorId);
        return detail(request, true, order);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void updateDelivery(Order order, OrderStatus next, long actorId) {
        CustomRequest request = requests.lockById(order.getCustomRequest().getId()).orElseThrow(this::notFound);
        if (request.getStatus() != READY_TO_SHIP) {
            throw new BusinessException("CUSTOM_NOT_READY", "Bàn phím Custom chưa hoàn tất lắp ráp.");
        }
        if (next == OrderStatus.COMPLETED) {
            transition(request, COMPLETED, "Đơn hàng đã giao thành công.", actorId);
        }
    }

    private void transition(CustomRequest request, CustomStatus next, String note, long actorId) {
        CustomStatus current = request.getStatus();
        if (!TRANSITIONS.getOrDefault(current, Set.of()).contains(next))
            throw invalidTransition();
        if (next == QUOTED && request.getQuotedPrice() == null) {
            throw new BusinessException("QUOTE_REQUIRED", "Vui lòng nhập báo giá trước khi gửi cho khách hàng.");
        }
        if (next == REJECTED && (note == null || note.isBlank())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Vui lòng nhập lý do từ chối.");
        }
        request.setStatus(next);
        record(request, current, note, actorId);
        String staffNote = request.getUser().getId().equals(actorId) ? null : note;
        events.publishEvent(new EmailService.CustomStatusNotice(
                request.getUser().getEmail(), request.getRequestCode(), next, staffNote));
    }

    private void record(CustomRequest request, CustomStatus previous, String note, long actorId) {
        CustomRequestHistory entry = new CustomRequestHistory();
        entry.setCustomRequest(request);
        entry.setOldStatus(previous);
        entry.setNewStatus(request.getStatus());
        entry.setNote(note);
        entry.setChangedBy(users.getReferenceById(actorId));
        history.save(entry);
    }

    private CustomRequest lockMine(long id, long userId) {
        return requests.lockByIdAndUserId(id, userId).orElseThrow(this::notFound);
    }

    private CustomRequestResponse detail(CustomRequest request, boolean staffView) {
        return detail(request, staffView, orders.findByCustomRequestId(request.getId()).orElse(null));
    }

    private CustomRequestResponse detail(CustomRequest request, boolean staffView, Order order) {
        List<Long> ids = request.getComponents().stream()
                .map(CustomRequestComponent::productId)
                .distinct()
                .toList();
        Map<Long, String> imageUrls = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Product product : products.findAllById(ids)) {
                if (product.getImageUrl() != null && !product.getImageUrl().isBlank()) {
                    imageUrls.put(product.getId(), product.getImageUrl());
                }
            }
        }
        return CustomRequestResponse.from(request,
                history.findByCustomRequestIdOrderByChangedAtDescIdDesc(request.getId()),
                staffView, true, imageUrls, order);
    }

    private PageResponse<CustomRequestResponse> summarize(Page<CustomRequest> page, boolean staffView) {
        return PageResponse.of(page.map(request ->
                CustomRequestResponse.from(request, List.of(), staffView, false, Map.of(), null)));
    }

    private static String truncate(String value, int length) {
        int limit = Math.min(length, value.codePointCount(0, value.length()));
        return value.substring(0, value.offsetByCodePoints(0, limit));
    }

    private PageRequest pagination(int page, int size) {
        return PageRequest.of(Math.max(0, page), Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
    }

    private BusinessException invalidTransition() {
        return new BusinessException("INVALID_TRANSITION", "Không thể thực hiện thao tác ở trạng thái hiện tại.");
    }

    private BusinessException outOfStock() {
        return new BusinessException("OUT_OF_STOCK", "Một hoặc nhiều linh kiện không còn đủ hàng để chốt báo giá.");
    }

    private ResourceNotFoundException notFound() {
        return new ResourceNotFoundException("Không tìm thấy yêu cầu Custom.");
    }
}
