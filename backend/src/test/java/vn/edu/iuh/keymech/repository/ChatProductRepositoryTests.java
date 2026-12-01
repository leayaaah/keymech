package vn.edu.iuh.keymech.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.keymech.model.Category;
import vn.edu.iuh.keymech.model.Order;
import vn.edu.iuh.keymech.model.OrderItem;
import vn.edu.iuh.keymech.model.User;
import vn.edu.iuh.keymech.model.enums.OrderStatus;
import vn.edu.iuh.keymech.model.enums.PaymentMethod;
import vn.edu.iuh.keymech.model.enums.PaymentStatus;
import vn.edu.iuh.keymech.model.enums.Role;
import vn.edu.iuh.keymech.model.Product;
import vn.edu.iuh.keymech.model.enums.VisibilityStatus;

@SpringBootTest
@Transactional
class ChatProductRepositoryTests {

    @Autowired CategoryRepository categories;
    @Autowired ProductRepository products;
    @Autowired ChatProductRepository chatProducts;
    @Autowired EntityManager entityManager;

    @Test
    void recommendsOnlyVisibleMatchingProducts() {
        String suffix = UUID.randomUUID().toString();
        Category category = new Category();
        category.setName("Chat test " + suffix);
        category.setSlug("chat-test-" + suffix);
        categories.save(category);

        Product eligible = product(category, "Chat eligible " + suffix, 1_500_000, VisibilityStatus.ACTIVE);
        Product hidden = product(category, "Chat hidden " + suffix, 1_200_000, VisibilityStatus.HIDDEN);
        Product outOfStock = product(category, "Chat out of stock " + suffix, 1_000_000, VisibilityStatus.ACTIVE);
        outOfStock.setStockQuantity(0);
        products.saveAndFlush(eligible);
        products.saveAndFlush(hidden);
        products.saveAndFlush(outOfStock);
        entityManager.clear();

        var result = chatProducts.recommend("75%", null, BigDecimal.valueOf(2_000_000), suffix, null, PageRequest.of(0, 10));
        assertEquals(1, result.getTotalElements());
        assertEquals(eligible.getId(), result.getContent().getFirst().getId());
        assertEquals(0, chatProducts.recommend("TKL", null, null, suffix, null, PageRequest.of(0, 10)).getTotalElements());
        assertEquals(0, chatProducts.recommend("75%", BigDecimal.valueOf(1_500_001), null, suffix,
            null, PageRequest.of(0, 10)).getTotalElements());
        eligible.setLayout("80%");
        products.saveAndFlush(eligible);
        entityManager.clear();
        assertEquals(eligible.getId(), chatProducts.recommend("TKL", BigDecimal.valueOf(1_500_000),
            BigDecimal.valueOf(1_500_000), suffix, null, PageRequest.of(0, 10)).getContent().getFirst().getId());
    }

    @Test
    void recommendsNormalizedAccessoriesAndKeepsLegacyCategoryMatches() {
        var oldAccessories = categories.findBySlug("dung-cu-phu-kien").orElseThrow();
        var lube = categories.findBySlug("lube").orElseGet(() -> {
            Category category = new Category();
            category.setName("Lube test");
            category.setSlug("lube");
            return categories.save(category);
        });
        String term = UUID.randomUUID().toString();
        var normalized = products.save(product(lube, "Lube " + term, 150_000, VisibilityStatus.ACTIVE));
        var legacy = products.saveAndFlush(product(oldAccessories, "Lube legacy " + term, 100_000, VisibilityStatus.ACTIVE));
        entityManager.clear();

        var matches = chatProducts.recommend(null, null, null, term, "lube", PageRequest.of(0, 10));
        assertThat(matches.getContent()).extracting(Product::getId)
            .containsExactlyInAnyOrder(normalized.getId(), legacy.getId());
        assertThat(chatProducts.recommend(null, null, null, term, null, PageRequest.of(0, 10)).getContent())
            .isEmpty();
    }

    @Test
    void popularKeyboardsRankBySoldUnitsAndExcludeCancelledOrdersAndUnavailableProducts() {
        Category keyboards = categories.findBySlug("ban-phim-co").orElseThrow();
        var buyer = new User();
        buyer.setFullName("Chat test");
        buyer.setEmail(UUID.randomUUID() + "@example.test");
        buyer.setPassword("test-only");
        buyer.setRole(Role.CUSTOMER);
        entityManager.persist(buyer);

        String prefix = UUID.randomUUID().toString();
        var first = products.save(product(keyboards, prefix + " first", 1_850_000, VisibilityStatus.ACTIVE));
        var second = products.save(product(keyboards, prefix + " second", 1_100_000, VisibilityStatus.ACTIVE));
        var unsold = products.save(product(keyboards, prefix + " no sales", 1_000_000, VisibilityStatus.ACTIVE));
        var hidden = products.save(product(keyboards, prefix + " hidden", 1_100_000, VisibilityStatus.HIDDEN));
        var soldOut = products.save(product(keyboards, prefix + " sold out", 1_200_000, VisibilityStatus.ACTIVE));
        soldOut.setStockQuantity(0);
        var expensive = products.save(product(keyboards, prefix + " expensive", 2_200_000, VisibilityStatus.ACTIVE));
        var wrongLayout = products.save(product(keyboards, prefix + " TKL", 1_800_000, VisibilityStatus.ACTIVE));
        wrongLayout.setLayout("TKL");

        sale(buyer, first, 3, OrderStatus.COMPLETED, PaymentStatus.UNPAID);
        sale(buyer, first, 2, OrderStatus.CONFIRMED, PaymentStatus.PAID);
        sale(buyer, second, 4, OrderStatus.COMPLETED, PaymentStatus.PAID);
        sale(buyer, second, 100, OrderStatus.CANCELLED, PaymentStatus.PAID);
        sale(buyer, second, 100, OrderStatus.NEW, PaymentStatus.UNPAID);
        for (Product excluded : List.of(hidden, soldOut, expensive, wrongLayout)) {
            sale(buyer, excluded, 100, OrderStatus.COMPLETED, PaymentStatus.PAID);
        }
        entityManager.flush();
        entityManager.clear();

        var ranked = chatProducts.findPopular("75%", null, BigDecimal.valueOf(2_000_000), prefix, PageRequest.of(0, 3));
        assertThat(ranked).extracting(ChatProductRepository.PopularProduct::getUnitsSold).containsExactly(5L, 4L, 0L);
        assertThat(ranked).extracting(row -> row.getProduct().getId())
            .containsExactly(first.getId(), second.getId(), unsold.getId());
    }

    private void sale(User buyer, Product product, int quantity, OrderStatus status, PaymentStatus payment) {
        var order = new Order();
        order.setUser(buyer);
        order.setOrderCode("ORD-" + UUID.randomUUID().toString().substring(0, 24));
        order.setReceiverName("Chat test");
        order.setReceiverPhone("0901234567");
        order.setShippingAddress("Địa chỉ kiểm thử");
        order.setPaymentMethod(PaymentMethod.COD);
        order.setPaymentStatus(payment);
        order.setStatus(status);
        order.setTotalAmount(product.getPrice().multiply(BigDecimal.valueOf(quantity)));
        var item = new OrderItem();
        item.setOrder(order);
        item.setProduct(product);
        item.setQuantity(quantity);
        item.setUnitPrice(product.getPrice());
        order.getItems().add(item);
        entityManager.persist(order);
    }

    private Product product(Category category, String name, int price, VisibilityStatus status) {
        Product product = new Product();
        product.setCategory(category);
        product.setName(name);
        product.setPrice(BigDecimal.valueOf(price));
        product.setStockQuantity(2);
        product.setLayout("75%");
        product.setStatus(status);
        return product;
    }
}
