-- Dữ liệu dẫn xuất từ các lượt xem cùng phiên và các đơn hoàn tất.
CREATE TABLE IF NOT EXISTS product_affinities (
  product_a BIGINT NOT NULL,
  product_b BIGINT NOT NULL,
  co_view INT NOT NULL,
  co_purchase INT NOT NULL,
  PRIMARY KEY (product_a, product_b),
  KEY idx_product_affinities_reverse (product_b, product_a),
  CONSTRAINT fk_affinities_a FOREIGN KEY (product_a) REFERENCES products (id) ON DELETE RESTRICT,
  CONSTRAINT fk_affinities_b FOREIGN KEY (product_b) REFERENCES products (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
