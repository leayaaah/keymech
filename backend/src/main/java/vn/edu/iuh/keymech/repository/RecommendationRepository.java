package vn.edu.iuh.keymech.repository;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RecommendationRepository {
    private final JdbcTemplate jdbc;

    public RecommendationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Map<Long, Double> popularity() {
        return jdbc.query("SELECT product_id, score FROM product_stats", rs -> {
            Map<Long, Double> scores = new LinkedHashMap<>();
            while (rs.next()) scores.put(rs.getLong("product_id"), rs.getDouble("score"));
            return scores;
        });
    }

    public void refreshPopularity() {
        jdbc.update("DELETE FROM product_stats");
        jdbc.update("""
            INSERT INTO product_stats (product_id, score)
            SELECT product_id, SUM(weight * POW(0.5, GREATEST(0, TIMESTAMPDIFF(HOUR, occurred_at, NOW())) / 168.0))
            FROM (
                SELECT product_id, created_at AS occurred_at,
                    CASE event_type WHEN 'ADD_TO_CART' THEN 3 ELSE 1 END AS weight
                FROM user_activity
                WHERE product_id IS NOT NULL AND event_type IN ('VIEW_PRODUCT', 'ADD_TO_CART')
                    AND created_at >= NOW() - INTERVAL 30 DAY
                UNION ALL
                SELECT oi.product_id, o.order_date AS occurred_at, 10 AS weight
                FROM orders o JOIN order_items oi ON oi.order_id = o.id
                WHERE o.status = 'COMPLETED' AND o.order_date >= NOW() - INTERVAL 30 DAY
            ) signals
            GROUP BY product_id
            """);
    }

    public Map<Long, Double> nearestProducts(long productId) {
        return jdbc.query("""
            SELECT p.id, 1 - VEC_DISTANCE_COSINE(v.embedding, source.embedding) AS cosine
            FROM vector_store source
            JOIN vector_store v ON JSON_VALUE(v.metadata, '$.type') = 'PRODUCT'
            JOIN products p ON p.id = JSON_VALUE(v.metadata, '$.productId')
            JOIN categories c ON c.id = p.category_id
            WHERE JSON_VALUE(source.metadata, '$.type') = 'PRODUCT'
              AND JSON_VALUE(source.metadata, '$.productId') = ?
              AND p.id <> ? AND p.status = 'ACTIVE' AND c.status = 'ACTIVE'
            HAVING cosine IS NOT NULL
            ORDER BY cosine DESC, p.id
            LIMIT 20
            """, rs -> {
                Map<Long, Double> scores = new LinkedHashMap<>();
                while (rs.next()) scores.put(rs.getLong("id"), rs.getDouble("cosine"));
                return scores;
            }, productId, productId);
    }
}
