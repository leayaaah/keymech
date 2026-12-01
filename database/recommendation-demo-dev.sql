-- Dữ liệu demo tùy chọn. Chạy trên DB dev sau khi nạp danh mục.
-- Mỗi bộ sự kiện chỉ được chèn một lần và tự hết hiệu lực sau 30 ngày.
SET NAMES utf8mb4;

INSERT INTO user_activity (visitor_id, event_type, product_id, category_id, created_at)
SELECT sample.visitor_id, sample.event_type, p.id, p.category_id,
       TIMESTAMPADD(MINUTE, -sample.minutes_ago, NOW())
FROM (
   SELECT 'c0de0000-0000-4000-8000-000000000001' AS visitor_id,
          'VIEW_PRODUCT' AS event_type, 'Akko 3084 75%' AS product_name, 12 AS minutes_ago
   UNION ALL SELECT 'c0de0000-0000-4000-8000-000000000001', 'VIEW_PRODUCT', 'Akko 5075B Plus 75%', 10
   UNION ALL SELECT 'c0de0000-0000-4000-8000-000000000001', 'ADD_TO_CART', 'Akko 5075B Plus 75%', 9
   UNION ALL SELECT 'c0de0000-0000-4000-8000-000000000002', 'VIEW_PRODUCT', 'Akko 3084 75%', 7
   UNION ALL SELECT 'c0de0000-0000-4000-8000-000000000002', 'VIEW_PRODUCT', 'Akko 5075B Plus 75%', 5
   UNION ALL SELECT 'c0de0000-0000-4000-8000-000000000002', 'ADD_TO_CART', 'Cherry MX Red (gói 35)', 3
   UNION ALL SELECT 'c0de0000-0000-4000-8000-000000000003', 'ADD_TO_CART', 'Keychron PBT Dye-Sub Keycap Set', 2
) sample
JOIN products p ON p.id = COALESCE(
  (SELECT id FROM products WHERE name = sample.product_name AND status = 'ACTIVE' ORDER BY id LIMIT 1),
  (SELECT id FROM products WHERE sample.product_name = 'Keychron PBT Dye-Sub Keycap Set'
    AND name = 'Bộ keycap Keychron PBT Dye-sub OEM' AND status = 'ACTIVE' ORDER BY id LIMIT 1)
)
JOIN categories c ON c.id = p.category_id AND c.status = 'ACTIVE'
WHERE NOT EXISTS (
  SELECT 1 FROM user_activity a WHERE a.visitor_id = sample.visitor_id
    AND a.event_type = sample.event_type AND a.product_id = p.id
);
