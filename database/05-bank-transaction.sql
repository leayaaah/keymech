-- C-02: lịch sử xác nhận thanh toán cho CSDL KeyMech đã có bảng orders.
CREATE TABLE IF NOT EXISTS bank_transaction (
  id                  CHAR(36)      CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  reference           VARCHAR(128)  COLLATE utf8mb4_bin NOT NULL,
  source              VARCHAR(12)   NOT NULL,
  received_order_code VARCHAR(128)  NOT NULL,
  amount              DECIMAL(14,0) NOT NULL,
  order_id            BIGINT        NULL,
  result              VARCHAR(24)   NOT NULL,
  created_at          DATETIME(6)   NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bank_transaction_reference (reference),
  KEY idx_bank_transaction_order (order_id),
  CONSTRAINT fk_bank_transaction_order FOREIGN KEY (order_id)
    REFERENCES orders (id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
