package vn.edu.iuh.keymech.repository;

import java.util.LinkedHashMap;
import java.util.List;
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

    public List<String> recentProductVectors(long userId) {
        return jdbc.queryForList("""
            SELECT VEC_ToText(v.embedding)
            FROM (
                SELECT product_id, MAX(occurred_at) AS last_interaction
                FROM (
                    SELECT product_id, created_at AS occurred_at
                    FROM user_activity WHERE user_id = ? AND event_type = 'VIEW_PRODUCT'
                      AND created_at >= NOW() - INTERVAL 30 DAY AND product_id IS NOT NULL
                    UNION ALL
                    SELECT oi.product_id, o.order_date FROM orders o JOIN order_items oi ON oi.order_id = o.id
                    WHERE o.user_id = ? AND o.status = 'COMPLETED' AND o.order_date >= NOW() - INTERVAL 30 DAY
                ) interactions
                GROUP BY product_id ORDER BY last_interaction DESC, product_id LIMIT 30
            ) history
            JOIN vector_store v ON JSON_VALUE(v.metadata, '$.type') = 'PRODUCT'
                AND JSON_VALUE(v.metadata, '$.productId') = history.product_id
            """, String.class, userId, userId);
    }

    public Map<Long, Double> interestSimilarity(String embedding) {
        return jdbc.query("""
            SELECT JSON_VALUE(metadata, '$.productId') AS product_id,
                1 - VEC_DISTANCE_COSINE(embedding, VEC_FromText(?)) AS cosine
            FROM vector_store WHERE JSON_VALUE(metadata, '$.type') = 'PRODUCT'
            HAVING cosine IS NOT NULL
            """, rs -> {
                Map<Long, Double> scores = new LinkedHashMap<>();
                while (rs.next()) scores.put(rs.getLong("product_id"), rs.getDouble("cosine"));
                return scores;
            }, embedding);
    }

    public Map<Long, Affinity> affinities(long sourceId) {
        return jdbc.query("""
            SELECT CASE WHEN product_a = ? THEN product_b ELSE product_a END AS target_id,
                co_view, co_purchase FROM product_affinities WHERE product_a = ? OR product_b = ?
            """, rs -> {
                Map<Long, Affinity> scores = new LinkedHashMap<>();
                while (rs.next()) {
                    scores.put(rs.getLong("target_id"), new Affinity(rs.getInt("co_view"), rs.getInt("co_purchase")));
                }
                return scores;
            }, sourceId, sourceId, sourceId);
    }

    public void refreshAffinities() {
        jdbc.update("DELETE FROM product_affinities");
        jdbc.update("""
            INSERT INTO product_affinities(product_a, product_b, co_view, co_purchase)
            SELECT product_a, product_b, SUM(co_view), SUM(co_purchase)
            FROM (
                SELECT a.product_id AS product_a, b.product_id AS product_b,
                    COUNT(DISTINCT a.visitor_id) AS co_view, 0 AS co_purchase
                FROM user_activity a JOIN user_activity b ON a.visitor_id = b.visitor_id
                    AND a.product_id < b.product_id
                    AND b.created_at BETWEEN a.created_at - INTERVAL 30 MINUTE AND a.created_at + INTERVAL 30 MINUTE
                WHERE a.event_type = 'VIEW_PRODUCT' AND b.event_type = 'VIEW_PRODUCT'
                    AND a.created_at >= NOW() - INTERVAL 30 DAY AND b.created_at >= NOW() - INTERVAL 30 DAY
                GROUP BY a.product_id, b.product_id
                UNION ALL
                SELECT a.product_id, b.product_id, 0, COUNT(*)
                FROM orders o JOIN order_items a ON a.order_id = o.id
                    JOIN order_items b ON b.order_id = o.id AND a.product_id < b.product_id
                WHERE o.status = 'COMPLETED' AND o.order_date >= NOW() - INTERVAL 30 DAY
                GROUP BY a.product_id, b.product_id
            ) pairs
            GROUP BY product_a, product_b
            """);
    }

    public record Affinity(int coView, int coPurchase) {}
}
