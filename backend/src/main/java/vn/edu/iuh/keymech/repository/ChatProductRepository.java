package vn.edu.iuh.keymech.repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import vn.edu.iuh.keymech.model.Product;

/** Truy vấn riêng của Chatbot; không sửa ProductRepository do module Catalog sở hữu. */
public interface ChatProductRepository extends Repository<Product, Long> {

    String PUBLIC_STATUS = "WHERE p.status = vn.edu.iuh.keymech.model.enums.VisibilityStatus.ACTIVE "
        + "AND c.status = vn.edu.iuh.keymech.model.enums.VisibilityStatus.ACTIVE";
    String PUBLIC_PRODUCTS = "SELECT p FROM Product p JOIN FETCH p.category c " + PUBLIC_STATUS;
    String LAYOUT_FILTER = " AND (:layout IS NULL OR lower(p.layout) = lower(:layout)"
        + " OR (:layout = 'TKL' AND p.layout = '80%'))";
    String CATALOG_FILTER = " AND p.stockQuantity > 0" + LAYOUT_FILTER
        + " AND (:minPrice IS NULL OR p.price >= :minPrice)"
        + " AND (:maxPrice IS NULL OR p.price <= :maxPrice)"
        + " AND ((:category IS NULL AND c.slug NOT IN"
        + " ('dung-cu-phu-kien', 'pcb', 'stabilizer', 'lube', 'cap-ke-tay', 'mod-tieu-am'))"
        + " OR c.slug = :category"
        + " OR (:category IN ('lube', 'cap-ke-tay') AND c.slug = 'dung-cu-phu-kien')"
        + " OR (:category IN ('pcb', 'stabilizer') AND c.slug = 'dung-cu-phu-kien'"
        + " AND lower(cast(function('json_value', p.specs, '$.componentType') as String)) = :category))";

    @Query(PUBLIC_PRODUCTS)
    List<Product> findPublicProducts();

    @Query(PUBLIC_PRODUCTS + " AND p.stockQuantity > 0"
        + " AND (c.name IN :categories OR p.layout IN :layouts OR p.switchType IN :switchTypes OR p.brand IN :brands)")
    List<Product> findInterestMatches(@Param("categories") List<String> categories, @Param("layouts") List<String> layouts,
                                      @Param("switchTypes") List<String> switchTypes, @Param("brands") List<String> brands);

    @Query(PUBLIC_PRODUCTS + " AND p.id = :id")
    Optional<Product> findPublicProduct(@Param("id") long id);

    @Query(PUBLIC_PRODUCTS + " AND p.id IN :ids")
    List<Product> findPublicProductsByIds(@Param("ids") Collection<Long> ids);

    @Query("SELECT p.id AS id, p.name AS name, p.brand AS brand FROM Product p JOIN p.category c " + PUBLIC_STATUS)
    List<CatalogName> findPublicCatalogNames();

    @Query("SELECT p.id FROM Product p JOIN p.category c " + PUBLIC_STATUS + CATALOG_FILTER
        + " AND (:brand IS NULL OR lower(p.brand) = :brand)"
        + " AND (:switchType IS NULL OR lower(p.switchType) = :switchType) ORDER BY p.price, p.id")
    List<Long> findAvailableCatalogIds(@Param("layout") String layout, @Param("minPrice") BigDecimal minPrice,
                                       @Param("maxPrice") BigDecimal maxPrice, @Param("category") String category,
                                       @Param("brand") String brand, @Param("switchType") String switchType);

    default List<Long> findAvailableCatalogIds(String layout, BigDecimal minPrice, BigDecimal maxPrice, String category) {
        return findAvailableCatalogIds(layout, minPrice, maxPrice, category, null, null);
    }

    @Query(PUBLIC_PRODUCTS + " AND p.stockQuantity > 0 AND (c.slug = 'switch'"
        + " OR (c.slug IN ('keycap', 'stabilizer', 'dung-cu-phu-kien') AND p.layout IS NULL)"
        + " OR (c.slug IN ('keycap', 'pcb', 'stabilizer', 'dung-cu-phu-kien', 'kit-ban-phim', 'ban-phim-co')"
        + LAYOUT_FILTER + "))")
    List<Product> findCustomCandidates(@Param("layout") String layout);

    @Query("SELECT p FROM Product p JOIN p.category c " + PUBLIC_STATUS + CATALOG_FILTER
        + " AND (:term IS NULL OR lower(p.name) LIKE lower(concat('%', :term, '%')) " +
           "OR lower(p.brand) LIKE lower(concat('%', :term, '%')) " +
           "OR lower(p.switchType) LIKE lower(concat('%', :term, '%')) " +
           "OR lower(p.description) LIKE lower(concat('%', :term, '%')) " +
           "OR lower(p.specs) LIKE lower(concat('%', :term, '%')))")
    Page<Product> recommend(@Param("layout") String layout,
                            @Param("minPrice") BigDecimal minPrice,
                            @Param("maxPrice") BigDecimal maxPrice,
                            @Param("term") String term, @Param("category") String category, Pageable pageable);

    @Query("""
        SELECT p AS product, SUM(CASE WHEN o.id IS NOT NULL THEN i.quantity ELSE 0 END) AS unitsSold
          FROM Product p JOIN p.category c
          LEFT JOIN OrderItem i ON i.product = p
          LEFT JOIN i.order o ON o.status <> vn.edu.iuh.keymech.model.enums.OrderStatus.CANCELLED
            AND (o.status = vn.edu.iuh.keymech.model.enums.OrderStatus.COMPLETED
                 OR o.paymentStatus = vn.edu.iuh.keymech.model.enums.PaymentStatus.PAID)
        """ + PUBLIC_STATUS + " AND p.stockQuantity > 0 AND c.slug = 'ban-phim-co'" + LAYOUT_FILTER + """
          AND (:minPrice IS NULL OR p.price >= :minPrice)
          AND (:maxPrice IS NULL OR p.price <= :maxPrice)
          AND (:term IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :term, '%'))
                            OR LOWER(p.brand) LIKE LOWER(CONCAT('%', :term, '%')))
        GROUP BY p
        ORDER BY unitsSold DESC, p.price ASC, p.id ASC
        """)
    List<PopularProduct> findPopular(@Param("layout") String layout, @Param("minPrice") BigDecimal minPrice,
                                     @Param("maxPrice") BigDecimal maxPrice, @Param("term") String term,
                                     Pageable pageable);

    interface PopularProduct {
        Product getProduct();
        long getUnitsSold();
    }

    interface CatalogName {
        Long getId();
        String getName();
        String getBrand();
    }
}
