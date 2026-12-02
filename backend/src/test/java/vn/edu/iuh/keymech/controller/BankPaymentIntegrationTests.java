package vn.edu.iuh.keymech.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.edu.iuh.keymech.model.BankTransaction.Result.*;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import vn.edu.iuh.keymech.exception.BusinessException;
import vn.edu.iuh.keymech.model.Category;
import vn.edu.iuh.keymech.model.Order;
import vn.edu.iuh.keymech.model.OrderItem;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.model.User;
import vn.edu.iuh.keymech.model.enums.OrderStatus;
import vn.edu.iuh.keymech.model.enums.PaymentMethod;
import vn.edu.iuh.keymech.model.enums.PaymentStatus;
import vn.edu.iuh.keymech.model.enums.Role;
import vn.edu.iuh.keymech.security.AppUserDetails;
import vn.edu.iuh.keymech.repository.OrderRepository;
import vn.edu.iuh.keymech.service.BankPaymentService;
import vn.edu.iuh.keymech.service.CustomerOrderService;
import vn.edu.iuh.keymech.service.OrderCancellationService;
import vn.edu.iuh.keymech.service.OrderPaymentExpiryJob;
import vn.edu.iuh.keymech.service.StaffOrderService;

@SpringBootTest(properties = {
    "payment.demo.enabled=true",
    "payment.expiry.job-enabled=false",
    "payment.vietqr.bank-bin=970415",
    "payment.vietqr.account-number=0012345678"
})
class BankPaymentIntegrationTests {

    private static final BigDecimal AMOUNT = BigDecimal.valueOf(250);
    private static final String CONFIG = "/api/config/payment-demo";
    private static final String SIMULATE = "/api/orders/my/{id}/simulate-bank-transfer";

    @Autowired WebApplicationContext context;
    @Autowired EntityManager entities;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;
    @Autowired BankPaymentService payments;
    @Autowired StaffOrderService staff;
    @Autowired OrderRepository orders;
    @Autowired OrderCancellationService cancellations;
    @Autowired CustomerOrderService customerOrders;

    private MockMvc mvc;
    private String prefix;
    private User customer;
    private Order order;
    private long productId;
    private long categoryId;
    private static final int STOCK_BEFORE = 5;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity())
            .defaultRequest(get("/").with(csrf()))
            .build();
        prefix = "ORD-" + UUID.randomUUID().toString().substring(0, 12);
        tx.executeWithoutResult(transaction -> {
            customer = new User();
            customer.setFullName("QR Buyer");
            customer.setEmail(prefix + "@example.test");
            customer.setPassword("test-only");
            customer.setRole(Role.CUSTOMER);
            entities.persist(customer);
            order = order("BANK", PaymentMethod.BANK_TRANSFER, OrderStatus.NEW);
            Category category = new Category();
            category.setName(prefix);
            category.setSlug(prefix);
            entities.persist(category);
            categoryId = category.getId();
            Product product = new Product();
            product.setCategory(category);
            product.setName(prefix);
            product.setPrice(AMOUNT);
            product.setStockQuantity(STOCK_BEFORE);
            entities.persist(product);
            productId = product.getId();
            OrderItem item = new OrderItem();
            item.setOrder(order);
            item.setProduct(product);
            item.setQuantity(1);
            item.setUnitPrice(AMOUNT);
            order.getItems().add(item);
            entities.persist(item);
        });
    }

    @AfterEach
    void cleanFixtures() {
        tx.executeWithoutResult(transaction -> {
            jdbc.update("DELETE FROM bank_transaction WHERE received_order_code LIKE ?", prefix + "%");
            jdbc.update("DELETE FROM order_items WHERE order_id = ?", order.getId());
            jdbc.update("DELETE FROM orders WHERE user_id = ?", customer.getId());
            jdbc.update("DELETE FROM users WHERE id = ?", customer.getId());
            jdbc.update("DELETE FROM products WHERE id = ?", productId);
            jdbc.update("DELETE FROM categories WHERE id = ?", categoryId);
        });
    }

    @Test
    void orderHistoryShowsImageForPreviouslyPurchasedHiddenProduct() throws Exception {
        String imageUrl = "/uploads/order-preview.webp";
        jdbc.update("UPDATE products SET image_url = ?, status = 'HIDDEN' WHERE id = ?", imageUrl, productId);
        var owner = user(new AppUserDetails(customer));

        mvc.perform(get("/api/orders/my").with(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].previewItem.productName").value(prefix))
            .andExpect(jsonPath("$.content[0].previewItem.imageUrl").value(imageUrl));
        mvc.perform(get("/api/orders/my/{id}", order.getId()).with(owner))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].imageUrl").value(imageUrl));
        mvc.perform(get("/api/staff/orders/{id}", order.getId()).with(user("staff").roles("STAFF")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].imageUrl").value(imageUrl));
    }

    @Test
    void tcVietQr01_rejectedEventsAreCommitted() {
        Order cod = tx.execute(transaction -> order("COD", PaymentMethod.COD, OrderStatus.NEW));
        Order cancelled = tx.execute(transaction -> order("CANCEL", PaymentMethod.BANK_TRANSFER, OrderStatus.CANCELLED));
        var unknown = payments.handleBankWebhook(prefix + "-unknown", prefix + "-missing", AMOUNT);
        assertThat(unknown.result()).isEqualTo(ORDER_NOT_FOUND);
        assertThat(unknown.orderId()).isNull();
        assertThat(payments.handleBankWebhook(prefix + "-cod", cod.getOrderCode(), AMOUNT).result())
            .isEqualTo(WRONG_PAYMENT_METHOD);
        assertThat(payments.handleBankWebhook(prefix + "-cancel", cancelled.getOrderCode(), AMOUNT).result())
            .isEqualTo(ORDER_CANCELLED);
        assertThat(payments.handleBankWebhook(prefix + "-wrong", order.getOrderCode(), BigDecimal.ONE).result())
            .isEqualTo(AMOUNT_MISMATCH);

        staff.updateQuantity(order.getId(), order.getItems().getFirst().getId(), 2);
        assertThat(payments.handleBankWebhook(prefix + "-stale", order.getOrderCode(), AMOUNT).result())
            .isEqualTo(AMOUNT_MISMATCH);
        assertThat(jdbc.queryForList("SELECT result FROM bank_transaction WHERE received_order_code LIKE ?", String.class,
            prefix + "%")).containsExactlyInAnyOrder("ORDER_NOT_FOUND", "WRONG_PAYMENT_METHOD", "ORDER_CANCELLED",
                "AMOUNT_MISMATCH", "AMOUNT_MISMATCH");
        assertThat(paymentStatus()).isEqualTo("UNPAID");
        assertThat(jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId))
            .isEqualTo(STOCK_BEFORE - 1);
    }

    @Test
    void tcVietQr02_sameReferenceReturnsOriginalResultAndDifferentPayloadConflicts() {
        String ref = prefix + "-repeat";
        var receipt = payments.handleBankWebhook(ref, order.getOrderCode(), AMOUNT);
        assertThat(receipt.result()).isEqualTo(APPLIED);
        assertThat(payments.handleBankWebhook(ref, order.getOrderCode(), new BigDecimal("250.00"))).isEqualTo(receipt);
        assertThatThrownBy(() -> payments.handleBankWebhook(ref, order.getOrderCode(), BigDecimal.ONE))
            .isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("BANK_REFERENCE_CONFLICT"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bank_transaction WHERE reference = ?", Long.class, ref))
            .isEqualTo(1L);
        assertThat(paymentStatus()).isEqualTo("PAID");
        assertThat(jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId))
            .isEqualTo(STOCK_BEFORE);
        assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, order.getId()))
            .isEqualTo("NEW");
    }

    @Test
    void tcVietQr03_competingEventsApplyOnlyOnce() throws Exception {
        var results = race(
            () -> payments.handleBankWebhook(prefix + "-race1", order.getOrderCode(), AMOUNT).result().name(),
            () -> payments.handleBankWebhook(prefix + "-race2", order.getOrderCode(), AMOUNT).result().name());
        assertThat(results).containsExactlyInAnyOrder("APPLIED", "ALREADY_PAID");
        assertThat(paymentStatus()).isEqualTo("PAID");
        assertThat(appliedSources()).containsExactly("SIMULATED");
    }

    @Test
    void tcVietQr04_staffAndHandlerShareTheTransition() throws Exception {
        var results = race(() -> {
            try {
                staff.updatePayment(order.getId(), PaymentStatus.PAID);
                return "APPLIED";
            } catch (BusinessException error) {
                return error.getCode();
            }
        }, () -> payments.handleBankWebhook(prefix + "-race-staff", order.getOrderCode(), AMOUNT).result().name());
        assertThat(results).contains("APPLIED").containsAnyOf("ALREADY_PAID", "PAYMENT_NOT_EDITABLE");
        assertThat(paymentStatus()).isEqualTo("PAID");
        assertThat(appliedSources()).containsExactly(results.getFirst().equals("APPLIED") ? "STAFF" : "SIMULATED");
    }

    @Test
    void tcVietQr05_concurrentRetryOfUnknownOrderUsesOneReceipt() throws Exception {
        String ref = prefix + "-race-unknown";
        Callable<String> event = () -> payments.handleBankWebhook(ref, prefix + "-missing", AMOUNT).id();
        var receipts = race(event, event);
        assertThat(receipts.getFirst()).isEqualTo(receipts.getLast());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM bank_transaction WHERE reference = ?", Long.class, ref))
            .isEqualTo(1L);
    }

    @Test
    void tcVietQr06_requiresOwnerAndDerivesEventFromOrder() throws Exception {
        User other = new User();
        other.setId(customer.getId() + 1);
        other.setRole(Role.CUSTOMER);
        other.setEmail("other@example.test");
        mvc.perform(get(CONFIG)).andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
        mvc.perform(post(SIMULATE, order.getId())).andExpect(status().isUnauthorized());
        mvc.perform(post(SIMULATE, order.getId()).with(user("staff").roles("STAFF"))).andExpect(status().isForbidden());
        mvc.perform(post(SIMULATE, order.getId()).with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(post(SIMULATE, order.getId()).with(user(new AppUserDetails(other)))).andExpect(status().isForbidden());
        assertThat(appliedSources()).isEmpty();
        mvc.perform(post(SIMULATE, order.getId()).with(user(new AppUserDetails(customer))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("APPLIED"))
            .andExpect(jsonPath("$.reference").value("DEMO:" + order.getId()));
        mvc.perform(post(SIMULATE, order.getId()).with(user(new AppUserDetails(customer))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.reference").value("DEMO:" + order.getId()));
        assertThat(appliedSources()).containsExactly("SIMULATED");
        assertThat(paymentStatus()).isEqualTo("PAID");
    }

    @Test
    void paymentRecipientUsesConfiguredValuesAndRequiresCustomer() throws Exception {
        String endpoint = "/api/orders/payment-recipient";
        mvc.perform(get(endpoint)).andExpect(status().isUnauthorized());
        mvc.perform(get(endpoint).with(user("staff").roles("STAFF"))).andExpect(status().isForbidden());
        mvc.perform(get(endpoint).with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(get(endpoint).with(user(new AppUserDetails(customer))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.bankBin").value("970415"))
            .andExpect(jsonPath("$.accountNumber").value("0012345678"));
    }

    @Test
    void tcVietQr08_orderAndReceiptRollBackTogether() {
        tx.executeWithoutResult(transaction -> {
            assertThat(payments.handleBankWebhook(prefix + "-rollback", order.getOrderCode(), AMOUNT).result())
                .isEqualTo(APPLIED);
            transaction.setRollbackOnly();
        });
        assertThat(paymentStatus()).isEqualTo("UNPAID");
        assertThat(appliedSources()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"VIETQR", "VIETQR_DEMO"})
    void tcVietQr09_legacyOrdersReadAsBankTransfer(String legacyMethod) throws Exception {
        jdbc.update("UPDATE orders SET payment_method = ? WHERE id = ?", legacyMethod, order.getId());
        var owner = user(new AppUserDetails(customer));
        mvc.perform(get("/api/orders/my").with(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].paymentMethod").value("BANK_TRANSFER"));
        mvc.perform(get("/api/orders/my/{id}", order.getId()).with(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.paymentMethod").value("BANK_TRANSFER"));
        mvc.perform(get("/api/staff/orders/{id}", order.getId()).with(user("staff").roles("STAFF")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.paymentMethod").value("BANK_TRANSFER"));
        assertThat(jdbc.queryForObject("SELECT payment_method FROM orders WHERE id = ?", String.class, order.getId()))
            .isEqualTo(legacyMethod);

        mvc.perform(post(SIMULATE, order.getId()).with(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.result").value("APPLIED"));
        assertThat(paymentStatus()).isEqualTo("PAID");
    }

    @Test
    void paymentDeadlineRejectsLatePaymentsAndJobRestoresStockOnce() throws Exception {
        var owner = user(new AppUserDetails(customer));
        var job = new OrderPaymentExpiryJob(orders, cancellations);
        setPaymentDeadline(LocalDateTime.now().plusMinutes(5));
        job.cancelExpiredOrders();
        assertThat(orderStatus()).isEqualTo("NEW");
        assertThat(stockQuantity()).isEqualTo(STOCK_BEFORE);
        assertThatThrownBy(() -> staff.updateStatus(order.getId(), OrderStatus.CONFIRMED, null, 0L))
            .isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("PAYMENT_REQUIRED"));

        setPaymentDeadline(LocalDateTime.now().minusSeconds(1));
        mvc.perform(get("/api/orders/my/{id}", order.getId()).with(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.paymentRemainingSeconds").value(0));
        mvc.perform(post(SIMULATE, order.getId()).with(owner))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("PAYMENT_EXPIRED"));
        assertThat(payments.handleBankWebhook(prefix + "-late", order.getOrderCode(), AMOUNT).result())
            .isEqualTo(PAYMENT_EXPIRED);
        assertThatThrownBy(() -> staff.updatePayment(order.getId(), PaymentStatus.PAID))
            .isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getCode()).isEqualTo("PAYMENT_EXPIRED"));

        job.cancelExpiredOrders();
        job.cancelExpiredOrders();
        assertThat(orderStatus()).isEqualTo("CANCELLED");
        assertThat(paymentStatus()).isEqualTo("UNPAID");
        assertThat(stockQuantity()).isEqualTo(STOCK_BEFORE + 1);
    }

    @Test
    void ownerCanCancelOnceAndPaidOrderSurvivesExpiryJob() throws Exception {
        String cancelEndpoint = "/api/orders/my/{id}/cancel";
        var owner = user(new AppUserDetails(customer));
        User other = new User();
        other.setId(customer.getId() + 1);
        other.setRole(Role.CUSTOMER);
        other.setEmail("other@example.test");
        mvc.perform(put(cancelEndpoint, order.getId())).andExpect(status().isUnauthorized());
        mvc.perform(put(cancelEndpoint, order.getId()).with(user("staff").roles("STAFF")))
            .andExpect(status().isForbidden());
        mvc.perform(put(cancelEndpoint, order.getId()).with(user(new AppUserDetails(other))))
            .andExpect(status().isForbidden());
        assertThat(stockQuantity()).isEqualTo(STOCK_BEFORE);

        Order paid = tx.execute(transaction -> order("PAID", PaymentMethod.BANK_TRANSFER, OrderStatus.NEW));
        staff.updatePayment(paid.getId(), PaymentStatus.PAID);
        jdbc.update("UPDATE orders SET payment_expires_at = ? WHERE id = ?", LocalDateTime.now().minusMinutes(1), paid.getId());
        mvc.perform(put(cancelEndpoint, paid.getId()).with(owner))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("ORDER_NOT_CANCELLABLE"));

        setPaymentDeadline(LocalDateTime.now().plusMinutes(5));
        mvc.perform(put(cancelEndpoint, order.getId()).with(owner))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
            .andExpect(jsonPath("$.canCancel").value(false));
        setPaymentDeadline(LocalDateTime.now().minusMinutes(1));
        new OrderPaymentExpiryJob(orders, cancellations).cancelExpiredOrders();
        mvc.perform(put(cancelEndpoint, order.getId()).with(owner)).andExpect(status().isOk());
        assertThat(stockQuantity()).isEqualTo(STOCK_BEFORE + 1);
        assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, paid.getId()))
            .isEqualTo("NEW");
    }

    @Test
    void expiryAndCustomerCancellationCannotRestoreStockTwice() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        setPaymentDeadline(now.minusSeconds(1));
        var outcomes = race(
            () -> {
                cancellations.cancelIfPaymentExpired(order.getId(), now);
                return "CANCELLED";
            },
            () -> customerOrders.cancel(customer.getId(), order.getId()).status().name());
        assertThat(outcomes).containsExactly("CANCELLED", "CANCELLED");
        assertThat(orderStatus()).isEqualTo("CANCELLED");
        assertThat(stockQuantity()).isEqualTo(STOCK_BEFORE + 1);
    }

    private void setPaymentDeadline(LocalDateTime deadline) {
        jdbc.update("UPDATE orders SET payment_expires_at = ? WHERE id = ?", deadline, order.getId());
    }

    private String orderStatus() {
        return jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, order.getId());
    }

    private int stockQuantity() {
        return jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId);
    }

    private Order order(String suffix, PaymentMethod method, OrderStatus status) {
        Order fixture = new Order();
        fixture.setUser(customer);
        fixture.setOrderCode(prefix + "-" + suffix);
        fixture.setReceiverName("QR Buyer");
        fixture.setReceiverPhone("0900000000");
        fixture.setShippingAddress("Test");
        fixture.setPaymentMethod(method);
        fixture.setStatus(status);
        fixture.setTotalAmount(AMOUNT);
        entities.persist(fixture);
        return fixture;
    }

    private String paymentStatus() {
        return jdbc.queryForObject("SELECT payment_status FROM orders WHERE id = ?", String.class, order.getId());
    }

    private List<String> appliedSources() {
        return jdbc.queryForList("SELECT source FROM bank_transaction WHERE order_id = ? AND result = 'APPLIED'",
            String.class, order.getId());
    }

    private static List<String> race(Callable<String> first, Callable<String> second) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var results = executor.invokeAll(List.of(waitForOther(ready, first), waitForOther(ready, second)), 12, TimeUnit.SECONDS);
            return List.of(results.getFirst().get(), results.getLast().get());
        }
    }

    private static Callable<String> waitForOther(CountDownLatch ready, Callable<String> task) {
        return () -> {
            ready.countDown();
            if (!ready.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Không đủ giao dịch kiểm thử");
            return task.call();
        };
    }
}
