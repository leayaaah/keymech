package vn.edu.iuh.keymech.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.edu.iuh.keymech.model.OrderItem;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    List<OrderItem> findByOrderId(Long orderId);

    @Query("""
        select item.order.id as orderId, product.name as productName, product.imageUrl as imageUrl
        from OrderItem item join item.product product
        where item.order.id in :orderIds
          and item.id = (select min(candidate.id) from OrderItem candidate where candidate.order.id = item.order.id)
        """)
    List<OrderPreview> findOrderPreviews(@Param("orderIds") Collection<Long> orderIds);

    interface OrderPreview {
        Long getOrderId();
        String getProductName();
        String getImageUrl();
    }
}
