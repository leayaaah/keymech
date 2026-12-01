-- A-07: mỗi yêu cầu Custom có tối đa một đơn giao hàng.
ALTER TABLE orders
  ADD COLUMN IF NOT EXISTS custom_request_id BIGINT NULL,
  ADD COLUMN IF NOT EXISTS tracking_code VARCHAR(100) NULL,
  ADD UNIQUE INDEX IF NOT EXISTS uk_orders_custom_request (custom_request_id),
  ADD CONSTRAINT fk_orders_custom_request FOREIGN KEY IF NOT EXISTS (custom_request_id)
    REFERENCES custom_requests (id) ON DELETE RESTRICT;
