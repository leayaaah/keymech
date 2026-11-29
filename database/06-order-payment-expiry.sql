-- C-02/C-04: áp dụng thời hạn cho đơn chuyển khoản mới sau khi cập nhật backend.
ALTER TABLE orders
  ADD COLUMN IF NOT EXISTS payment_expires_at DATETIME NULL,
  ADD INDEX IF NOT EXISTS idx_orders_payment_expiry (status, payment_status, payment_expires_at, id);
