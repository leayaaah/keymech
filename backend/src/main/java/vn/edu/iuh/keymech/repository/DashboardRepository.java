package vn.edu.iuh.keymech.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import vn.edu.iuh.keymech.model.Order;
import vn.edu.iuh.keymech.model.enums.CustomStatus;

public interface DashboardRepository extends Repository<Order, Long> {

    @Query("select count(o) from Order o")
    long countOrders();

    @Query("select count(o) from Order o where o.status = NEW")
    long countPendingOrders();

    @Query("select count(o) from Order o where o.orderDate >= :start and o.orderDate < :end")
    long countOrdersBetween(LocalDateTime start, LocalDateTime end);

    @Query("""
            select coalesce(sum(o.totalAmount), 0) from Order o
            where o.paymentStatus = PAID and o.status <> CANCELLED
              and o.orderDate >= :start and o.orderDate < :end
            """)
    BigDecimal revenueBetween(LocalDateTime start, LocalDateTime end);

    @Query("""
            select cast(o.orderDate as LocalDate) as date,
                   sum(case when o.paymentStatus = PAID and o.status <> CANCELLED
                            then o.totalAmount else 0 end) as revenue,
                   count(o) as orderCount
            from Order o
            where o.orderDate >= :start and o.orderDate < :end
            group by cast(o.orderDate as LocalDate)
            """)
    List<DailyRevenue> reportDailyRevenue(LocalDateTime start, LocalDateTime end);

    @Query("""
            select c.id as categoryId, c.name as categoryName,
                   sum(item.unitPrice * item.quantity) as revenue
            from OrderItem item join item.order o join item.product p join p.category c
            where o.paymentStatus = PAID and o.status <> CANCELLED
              and o.orderDate >= :start and o.orderDate < :end
            group by c.id, c.name
            order by sum(item.unitPrice * item.quantity) desc, c.id asc
            """)
    List<CategoryRevenue> reportCategoryRevenue(LocalDateTime start, LocalDateTime end);

    interface DailyRevenue {
        LocalDate getDate();
        BigDecimal getRevenue();
        long getOrderCount();
    }

    interface CategoryRevenue {
        Long getCategoryId();
        String getCategoryName();
        BigDecimal getRevenue();
    }

    @Query("select count(u) from User u")
    long countUsers();

    @Query("select count(u) from User u where u.createdAt >= :start and u.createdAt < :end")
    long countUsersBetween(LocalDateTime start, LocalDateTime end);

    @Query("select count(p) from Product p")
    long countProducts();

    @Query("select r.status as status, count(r) as total from CustomRequest r group by r.status")
    List<CustomCount> countCustomByStatus();

    interface CustomCount {
        CustomStatus getStatus();
        long getTotal();
    }
}
