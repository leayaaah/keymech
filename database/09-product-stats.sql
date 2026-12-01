-- Dữ liệu dẫn xuất do ProductPopularityJob cập nhật mỗi 5 phút.
CREATE TABLE IF NOT EXISTS product_stats (
  product_id BIGINT NOT NULL,
  score DOUBLE NOT NULL,
  PRIMARY KEY (product_id),
  CONSTRAINT fk_product_stats_product FOREIGN KEY (product_id)
    REFERENCES products (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
