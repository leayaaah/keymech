package vn.edu.iuh.keymech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.keymech.dto.DashboardResponse;
import vn.edu.iuh.keymech.dto.RevenueReportResponse.Period;
import vn.edu.iuh.keymech.model.Category;
import vn.edu.iuh.keymech.model.CustomRequest;
import vn.edu.iuh.keymech.model.Order;
import vn.edu.iuh.keymech.model.OrderItem;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.model.User;
import vn.edu.iuh.keymech.model.enums.CustomStatus;
import vn.edu.iuh.keymech.model.enums.OrderStatus;
import vn.edu.iuh.keymech.model.enums.PaymentMethod;
import vn.edu.iuh.keymech.model.enums.PaymentStatus;
import vn.edu.iuh.keymech.model.enums.Role;
import vn.edu.iuh.keymech.repository.CategoryRepository;
import vn.edu.iuh.keymech.repository.CustomRequestRepository;
import vn.edu.iuh.keymech.repository.OrderRepository;
import vn.edu.iuh.keymech.repository.ProductRepository;
import vn.edu.iuh.keymech.repository.UserRepository;

/**
 * A-08: kiểm tra Dashboard bằng cách đối chiếu số đếm và doanh thu với dữ liệu
 * xác định trước. Cách đối chiếu: snapshot tổng trước khi tạo dữ liệu cố định,
 * rồi kiểm tra hiệu tăng (delta) sau khi thêm — không phụ thuộc seed data.
 */
@SpringBootTest
@Transactional
class DashboardServiceTest {

    @Autowired DashboardService dashboardService;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;
    @Autowired ProductRepository products;
    @Autowired OrderRepository orders;
    @Autowired CustomRequestRepository customRequests;

    @Test
    @DisplayName("TC-REPORT-DATA-01: doanh thu PAID và tiền dòng đơn theo hai danh mục")
    void revenueReportUsesOrderDatePaymentStateAndPurchasePrices() {
        var baseline = dashboardService.getRevenueReport(Period.TODAY).daily().getFirst();
        var customer = createCustomer();
        var firstProduct = createProduct(5, 9_000_000);
        var secondProduct = createProduct(5, 8_000_000);

        var paid = createOrder(customer, BigDecimal.valueOf(700), OrderStatus.SHIPPING, PaymentStatus.PAID);
        addItem(paid, firstProduct, 2, 200);
        addItem(paid, secondProduct, 1, 300);
        var unpaid = createOrder(customer, BigDecimal.valueOf(900), OrderStatus.NEW, PaymentStatus.UNPAID);
        addItem(unpaid, firstProduct, 1, 900);
        var cancelled = createOrder(customer, BigDecimal.valueOf(950), OrderStatus.CANCELLED, PaymentStatus.PAID);
        addItem(cancelled, secondProduct, 1, 950);
        var outOfPeriod = createOrder(customer, BigDecimal.valueOf(1000), OrderStatus.SHIPPING, PaymentStatus.PAID);
        outOfPeriod.setOrderDate(LocalDate.now().withDayOfMonth(1).minusDays(1).atTime(23, 59));
        addItem(outOfPeriod, firstProduct, 1, 1000);

        var today = dashboardService.getRevenueReport(Period.TODAY);
        assertEquals(today.startDate(), today.endDate());
        assertEquals(baseline.orderCount() + 3, today.daily().getFirst().orderCount());
        assertEquals(baseline.revenue().add(BigDecimal.valueOf(700)), today.daily().getFirst().revenue());
        assertEquals(BigDecimal.valueOf(400), today.categories().stream()
                .filter(row -> row.categoryId().equals(firstProduct.getCategory().getId()))
                .findFirst().orElseThrow().revenue());
        assertEquals(BigDecimal.valueOf(300), today.categories().stream()
                .filter(row -> row.categoryId().equals(secondProduct.getCategory().getId()))
                .findFirst().orElseThrow().revenue());

        var month = dashboardService.getRevenueReport(Period.MONTH);
        assertEquals(month.endDate().withDayOfMonth(1), month.startDate());
        assertEquals(month.endDate().getDayOfMonth(), month.daily().size());
        assertEquals(today.daily().getFirst(), month.daily().getLast());
        assertEquals(today.categories().stream().filter(row -> row.categoryId().equals(firstProduct.getCategory().getId())).findFirst(),
                month.categories().stream().filter(row -> row.categoryId().equals(firstProduct.getCategory().getId())).findFirst());
    }

    private void addItem(Order order, Product product, int quantity, long unitPrice) {
        OrderItem item = new OrderItem();
        item.setOrder(order);
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setUnitPrice(BigDecimal.valueOf(unitPrice));
        order.getItems().add(item);
    }

    @Test
    void summaryCountsAndRevenueReflectFixedData() {
        DashboardResponse before = dashboardService.getSummary();

        // Dữ liệu cố định tạo trong cùng transaction (rollback sau test)
        User customer = createCustomer();
        Product dashProduct = createProduct(5, 1_000_000);
        createProduct(0, 2_000_000);

        Order paid = createOrder(customer, BigDecimal.valueOf(3_000_000),
                OrderStatus.SHIPPING, PaymentStatus.PAID);
        createOrder(customer, BigDecimal.valueOf(1_000_000), OrderStatus.NEW, PaymentStatus.UNPAID);

        // Item thuộc đơn paid (1 × 3.000.000) để tổng đơn khớp totalAmount
        OrderItem item = new OrderItem();
        item.setOrder(paid);
        item.setProduct(dashProduct);
        item.setQuantity(1);
        item.setUnitPrice(BigDecimal.valueOf(3_000_000));
        paid.getItems().add(item);

        createCustomRequest(customer, CustomStatus.PENDING);
        createCustomRequest(customer, CustomStatus.IN_PROGRESS);

        DashboardResponse after = dashboardService.getSummary();

        // Số đếm tăng đúng bằng dữ liệu cố định
        assertEquals(before.totalOrders() + 2, after.totalOrders());
        assertEquals(before.pendingOrders() + 1, after.pendingOrders());
        assertEquals(before.totalProducts() + 2, after.totalProducts());
        assertEquals(before.totalUsers() + 1, after.totalUsers());
        assertEquals(before.customRequestsByStatus().get(CustomStatus.PENDING) + 1,
                after.customRequestsByStatus().get(CustomStatus.PENDING));
        assertEquals(before.customRequestsByStatus().get(CustomStatus.IN_PROGRESS) + 1,
                after.customRequestsByStatus().get(CustomStatus.IN_PROGRESS));
        assertEquals(before.customRequestsByStatus().get(CustomStatus.COMPLETED),
                after.customRequestsByStatus().get(CustomStatus.COMPLETED));

        // Số liệu "hôm nay" / "tháng này": đơn và khách đều tạo tại thời điểm chạy
        assertEquals(before.ordersToday() + 2, after.ordersToday());
        assertEquals(before.ordersThisMonth() + 2, after.ordersThisMonth());
        assertEquals(before.newUsersToday() + 1, after.newUsersToday());
        assertEquals(before.newUsersThisMonth() + 1, after.newUsersThisMonth());

        // Doanh thu: chỉ đơn PAID và chưa CANCELLED (đơn paid: 3.000.000)
        assertEquals(before.revenueToday().add(BigDecimal.valueOf(3_000_000)), after.revenueToday());
        assertEquals(before.revenueThisMonth().add(BigDecimal.valueOf(3_000_000)), after.revenueThisMonth());

        // Đối chiếu nội bộ: item của đơn paid khớp sản phẩm, số lượng và đơn giá
        assertEquals(dashProduct.getId(), item.getProduct().getId());
        assertEquals(1, item.getQuantity());
        assertEquals(paid.getTotalAmount(), item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
    }

    private User createCustomer() {
        String suffix = UUID.randomUUID().toString();
        User user = new User();
        user.setFullName("Dashboard test " + suffix);
        user.setEmail("dashboard-" + suffix + "@example.test");
        user.setPassword("test-only");
        user.setRole(Role.CUSTOMER);
        return users.save(user);
    }

    private Product createProduct(int stock, long price) {
        String suffix = UUID.randomUUID().toString();
        Category category = new Category();
        category.setName("Dashboard test " + suffix);
        category.setSlug("dashboard-test-" + suffix);
        categories.save(category);

        Product product = new Product();
        product.setCategory(category);
        product.setName("Dashboard product " + suffix);
        product.setPrice(BigDecimal.valueOf(price));
        product.setStockQuantity(stock);
        return products.save(product);
    }

    private Order createOrder(User user, BigDecimal total, OrderStatus status, PaymentStatus payment) {
        String suffix = UUID.randomUUID().toString().substring(0, 16);
        Order order = new Order();
        order.setOrderCode("DASH-" + suffix);
        order.setUser(user);
        order.setReceiverName("Dashboard receiver");
        order.setReceiverPhone("0901234567");
        order.setShippingAddress("Test address");
        order.setPaymentMethod(PaymentMethod.COD);
        order.setPaymentStatus(payment);
        order.setStatus(status);
        order.setTotalAmount(total);
        return orders.save(order);
    }

    private CustomRequest createCustomRequest(User user, CustomStatus status) {
        String suffix = UUID.randomUUID().toString().substring(0, 16);
        CustomRequest request = new CustomRequest();
        request.setRequestCode("DASH-CR-" + suffix);
        request.setUser(user);
        request.setLayout("75%");
        request.setSwitchType("Linear");
        request.setStatus(status);
        return customRequests.save(request);
    }
}
