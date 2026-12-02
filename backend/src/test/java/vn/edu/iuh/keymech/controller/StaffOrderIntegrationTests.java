package vn.edu.iuh.keymech.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import vn.edu.iuh.keymech.model.Category;
import vn.edu.iuh.keymech.model.Order;
import vn.edu.iuh.keymech.model.OrderItem;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.model.User;
import vn.edu.iuh.keymech.model.enums.OrderStatus;
import vn.edu.iuh.keymech.model.enums.PaymentMethod;
import vn.edu.iuh.keymech.model.enums.Role;
import vn.edu.iuh.keymech.model.enums.VisibilityStatus;
import vn.edu.iuh.keymech.security.AppUserDetails;

@SpringBootTest
@Transactional
class StaffOrderIntegrationTests {

    @Autowired WebApplicationContext context;
    @Autowired EntityManager entityManager;

    private MockMvc mvc;
    private User customer;
    private AppUserDetails staff;
    private Product product;
    private String unique;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity())
            .defaultRequest(get("/").with(csrf()))
            .build();
        unique = UUID.randomUUID().toString().substring(0, 12);
        customer = new User();
        customer.setFullName("Buyer " + unique);
        customer.setEmail(unique + "@example.test");
        customer.setPassword("test-only");
        customer.setRole(Role.CUSTOMER);
        entityManager.persist(customer);
        User staffUser = new User();
        staffUser.setFullName("Staff " + unique);
        staffUser.setEmail("staff-" + unique + "@example.test");
        staffUser.setPassword("test-only");
        staffUser.setRole(Role.STAFF);
        entityManager.persist(staffUser);
        staff = new AppUserDetails(staffUser);
        Category category = new Category();
        category.setName("Category " + unique);
        category.setSlug(unique);
        entityManager.persist(category);
        product = new Product();
        product.setCategory(category);
        product.setName("Product " + unique);
        product.setPrice(BigDecimal.valueOf(250));
        product.setStockQuantity(5);
        entityManager.persist(product);
    }

    @Test
    void guestAndCustomerCannotAccessStaffOrders() throws Exception {
        mvc.perform(get("/api/staff/orders")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/staff/orders/1").with(user("customer").roles("CUSTOMER")))
            .andExpect(status().isForbidden());
        mvc.perform(put("/api/staff/orders/1/items/1").with(user("customer").roles("CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}"))
            .andExpect(status().isForbidden());
    }

    @Test
    void listFiltersBothDayBoundariesAndOrdersByTimeThenId() throws Exception {
        Order first = order("START", "2026-11-17T00:00:00", OrderStatus.NEW);
        order("TIE1", "2026-11-18T23:59:59", OrderStatus.NEW);
        Order last = order("TIE2", "2026-11-18T23:59:59", OrderStatus.NEW);
        order("AFTER", "2026-11-19T00:00:00", OrderStatus.NEW);
        order("OTHER", "2026-11-17T12:00:00", OrderStatus.CONFIRMED);
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("STAFF"))
                .param("keyword", "  BUYER " + unique.toUpperCase(java.util.Locale.ROOT) + "  ")
                .param("fromDate", "2026-11-17").param("toDate", "2026-11-18")
                .param("status", "NEW").param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(3))
            .andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.content[0].id").value(last.getId()))
            .andExpect(jsonPath("$.content[0].customRequestId").doesNotExist())
            .andExpect(jsonPath("$.content[0].orderDate").value("2026-11-18T23:59:59"));
        mvc.perform(get("/api/staff/orders").with(user("admin").roles("ADMIN"))
                .param("keyword", customer.getEmail()).param("fromDate", "2026-11-17")
                .param("toDate", "2026-11-18").param("status", "NEW").param("page", "1").param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(first.getId()));
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("STAFF"))
                .param("keyword", first.getOrderCode()).param("page", "2147483647"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content").isEmpty())
            .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void malformedFiltersIdsAndQuantitiesReturn400() throws Exception {
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("STAFF")).param("size", "51"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("STAFF"))
                .param("fromDate", "2026-02-30"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/staff/orders").with(user("staff").roles("STAFF"))
                .param("fromDate", "2026-11-19").param("toDate", "2026-11-18"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        mvc.perform(get("/api/staff/orders/0").with(user("staff").roles("STAFF")))
            .andExpect(status().isBadRequest());
        for (String quantity : new String[] {"0", "1.5", "\"2\"", "null"}) {
            mvc.perform(put("/api/staff/orders/1/items/1").with(user("staff").roles("STAFF"))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":" + quantity + "}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        }
    }

    @Test
    void updateUsesPriceSnapshotAndRestocksEvenWhenProductIsHidden() throws Exception {
        Order order = order("EDIT", "2026-11-18T10:30:00", OrderStatus.NEW);
        long orderId = order.getId();
        long itemId = order.getItems().getFirst().getId();
        long productId = product.getId();
        mvc.perform(update(orderId, itemId, 4))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalAmount").value(400))
            .andExpect(jsonPath("$.items[0].unitPrice").value(100));
        Product refreshed = reloadProduct(productId);
        assertThat(refreshed.getStockQuantity()).isEqualTo(3);
        refreshed.setStatus(VisibilityStatus.HIDDEN);
        entityManager.flush();
        entityManager.clear();

        mvc.perform(get("/api/staff/orders/{id}", orderId).with(user("staff").roles("STAFF")))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].productId").value(productId))
            .andExpect(jsonPath("$.items[0].quantity").value(4));
        mvc.perform(update(orderId, itemId, 5))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("OUT_OF_STOCK"));
        mvc.perform(update(orderId, itemId, 1))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].quantity").value(1))
            .andExpect(jsonPath("$.totalAmount").value(100));
        assertThat(reloadProduct(productId).getStockQuantity()).isEqualTo(6);
    }

    @Test
    void insufficientStockTakesPrecedenceOverOrderTotalLimit() throws Exception {
        Order order = order("LIMIT", "2026-11-18T10:30:00", OrderStatus.NEW);
        OrderItem item = order.getItems().getFirst();
        item.setUnitPrice(BigDecimal.valueOf(2_200_000));
        order.setTotalAmount(BigDecimal.valueOf(4_400_000));
        entityManager.flush();

        mvc.perform(update(order.getId(), item.getId(), 50_000_000))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("OUT_OF_STOCK"));
        assertThat(reloadProduct(product.getId()).getStockQuantity()).isEqualTo(5);
        Order persisted = entityManager.find(Order.class, order.getId());
        assertThat(persisted.getItems().getFirst().getQuantity()).isEqualTo(2);
        assertThat(persisted.getTotalAmount()).isEqualByComparingTo("4400000");
    }

    @Test
    void unrelatedLineAndFinalStatusCannotChangeStock() throws Exception {
        Order editable = order("EDIT", "2026-11-18T10:30:00", OrderStatus.CONFIRMED);
        Order completed = order("DONE", "2026-11-18T10:30:00", OrderStatus.COMPLETED);
        long completedItem = completed.getItems().getFirst().getId();
        mvc.perform(update(editable.getId(), completedItem, 3))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("NOT_FOUND"));
        mvc.perform(update(completed.getId(), completedItem, 3))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("ORDER_NOT_EDITABLE"));
        assertThat(reloadProduct(product.getId()).getStockQuantity()).isEqualTo(5);
    }

    @Test
    void cancellationRestocksHiddenProductOnlyOnce() throws Exception {
        product.setStatus(VisibilityStatus.HIDDEN);
        Order order = order("CANCEL", "2026-11-18T10:30:00", OrderStatus.CONFIRMED);
        mvc.perform(change(order.getId(), "status", "{\"status\":\"CANCELLED\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
            .andExpect(jsonPath("$.paymentStatus").value("UNPAID"));
        mvc.perform(change(order.getId(), "status", "{\"status\":\"CANCELLED\"}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("INVALID_TRANSITION"));
        mvc.perform(change(order.getId(), "payment", "{\"paymentStatus\":\"PAID\"}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("PAYMENT_NOT_EDITABLE"));
        assertThat(reloadProduct(product.getId()).getStockQuantity()).isEqualTo(7);
    }

    @Test
    void paymentDoesNotChangeOrderStatusAndPaidOrderCannotBeCancelled() throws Exception {
        Order order = order("PAY", "2026-11-18T10:30:00", OrderStatus.NEW);
        order.setPaymentMethod(PaymentMethod.BANK_TRANSFER);
        mvc.perform(change(order.getId(), "payment", "{\"paymentStatus\":\"PAID\"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.paymentStatus").value("PAID"))
            .andExpect(jsonPath("$.status").value("NEW"));
        for (String payment : List.of("PAID", "UNPAID")) {
            mvc.perform(change(order.getId(), "payment", "{\"paymentStatus\":\"" + payment + "\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("PAYMENT_NOT_EDITABLE"));
        }
        mvc.perform(change(order.getId(), "status", "{\"status\":\"CANCELLED\"}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("PAYMENT_NOT_EDITABLE"));
        assertThat(reloadProduct(product.getId()).getStockQuantity()).isEqualTo(5);
    }

    @Test
    @DisplayName("A-05: đơn đã thanh toán giữ nguyên số lượng, tiền và tồn kho")
    void paidOrderRejectsQuantityChanges() throws Exception {
        Order order = order("PAID-EDIT", "2026-11-18T10:30:00", OrderStatus.NEW);
        long orderId = order.getId();
        long itemId = order.getItems().getFirst().getId();
        mvc.perform(change(orderId, "payment", "{\"paymentStatus\":\"PAID\"}"))
            .andExpect(status().isOk());

        mvc.perform(update(orderId, itemId, 3))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("PAYMENT_NOT_EDITABLE"));
        mvc.perform(change(orderId, "status", "{\"status\":\"CONFIRMED\"}"))
            .andExpect(status().isOk());
        mvc.perform(update(orderId, itemId, 1))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("PAYMENT_NOT_EDITABLE"));

        entityManager.clear();
        Order saved = entityManager.find(Order.class, orderId);
        assertThat(saved.getItems().getFirst().getQuantity()).isEqualTo(2);
        assertThat(saved.getTotalAmount()).isEqualByComparingTo("200");
        assertThat(reloadProduct(product.getId()).getStockQuantity()).isEqualTo(5);
    }

    @Test
    void shippingProgressRequiresValidStepsAndEnumStrings() throws Exception {
        Order order = order("FLOW", "2026-11-18T10:30:00", OrderStatus.NEW);
        mvc.perform(change(order.getId(), "status", "{\"status\":1}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("VALIDATION_ERROR"));
        mvc.perform(change(order.getId(), "status", "{\"status\":\"SHIPPING\"}"))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("INVALID_TRANSITION"));
        for (String next : List.of("CONFIRMED", "SHIPPING", "COMPLETED")) {
            mvc.perform(change(order.getId(), "status", "{\"status\":\"" + next + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(next));
        }
    }

    @Test
    void customerListAndDetailUseSessionIdentity() throws Exception {
        Order own = order("OWNER", "2026-11-18T10:30:00", OrderStatus.NEW);
        User owner = customer;
        customer = new User();
        customer.setFullName("Another buyer");
        customer.setEmail("other-" + unique + "@example.test");
        customer.setPassword("test-only");
        customer.setRole(Role.CUSTOMER);
        entityManager.persist(customer);
        Order other = order("OTHER", "2026-11-18T10:30:00", OrderStatus.NEW);
        var principal = new AppUserDetails(owner);

        mvc.perform(get("/api/orders/my").with(user(principal)).param("userId", customer.getId().toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].id").value(own.getId()));
        mvc.perform(get("/api/orders/my/{id}", own.getId()).with(user(principal)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].quantity").value(2))
            .andExpect(jsonPath("$.customerEmail").doesNotExist());
        mvc.perform(get("/api/orders/my/{id}", other.getId()).with(user(principal)))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("FORBIDDEN"));
        mvc.perform(get("/api/orders/my/{id}", Long.MAX_VALUE).with(user(principal)))
            .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("NOT_FOUND"));
        mvc.perform(get("/api/orders/my")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/orders/my").with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
    }

    @Test
    void reorderAddsCurrentCatalogItemsToOwnedCustomerCart() throws Exception {
        Order completed = order("REORDER", "2026-11-18T10:00:00", OrderStatus.COMPLETED);
        Order confirmed = order("ACTIVE", "2026-11-18T10:00:00", OrderStatus.CONFIRMED);
        var principal = user(new AppUserDetails(customer));
        var session = new MockHttpSession();
        String reorder = "/api/orders/my/" + completed.getId() + "/reorder";
        mvc.perform(post(reorder)).andExpect(status().isUnauthorized());
        mvc.perform(post(reorder).with(user(staff))).andExpect(status().isForbidden());
        mvc.perform(post("/api/orders/my/" + confirmed.getId() + "/reorder").with(principal).session(session))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("ORDER_NOT_REORDERABLE"));

        var item = "{\"productId\":" + product.getId() + ",\"quantity\":1}";
        mvc.perform(post("/api/cart/items").with(principal).session(session)
                .contentType(MediaType.APPLICATION_JSON).content(item)).andExpect(status().isOk());
        mvc.perform(post(reorder).with(principal).session(session)).andExpect(status().isOk())
            .andExpect(jsonPath("$.customParts").doesNotExist());
        mvc.perform(get("/api/cart").with(principal).session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].quantity").value(3))
            .andExpect(jsonPath("$.items[0].price").value(250));
        assertThat(product.getStockQuantity()).isEqualTo(5);

        product.setStockQuantity(4);
        entityManager.flush();
        mvc.perform(post(reorder).with(principal).session(session)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.error").value("OUT_OF_STOCK"));
        mvc.perform(get("/api/cart").with(principal).session(session))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].quantity").value(3));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder change(
            long id, String action, String body) {
        return put("/api/staff/orders/{id}/{action}", id, action)
            .with(user(staff)).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder update(
            long orderId, long itemId, int quantity) {
        return put("/api/staff/orders/{id}/items/{itemId}", orderId, itemId)
            .with(user("admin").roles("ADMIN")).contentType(MediaType.APPLICATION_JSON)
            .content("{\"quantity\":" + quantity + "}");
    }

    private Product reloadProduct(long productId) {
        entityManager.flush();
        entityManager.clear();
        return entityManager.find(Product.class, productId);
    }

    private Order order(String label, String date, OrderStatus status) {
        Order order = new Order();
        order.setUser(customer);
        order.setOrderCode("ORD-" + unique + "-" + label);
        order.setOrderDate(LocalDateTime.parse(date));
        order.setStatus(status);
        order.setReceiverName("Receiver");
        order.setReceiverPhone("0901234567");
        order.setShippingAddress("Example address");
        order.setPaymentMethod(PaymentMethod.COD);
        order.setTotalAmount(BigDecimal.valueOf(200));
        OrderItem item = new OrderItem();
        item.setOrder(order);
        item.setProduct(product);
        item.setQuantity(2);
        item.setUnitPrice(BigDecimal.valueOf(100));
        order.getItems().add(item);
        entityManager.persist(order);
        entityManager.flush();
        return order;
    }
}
