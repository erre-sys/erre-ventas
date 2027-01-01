-- The summary of a day reads the orders by when they were delivered and the payments by when
-- they were received.
CREATE INDEX sales_order_delivered_idx ON sales_order (closed_at) WHERE status = 'DELIVERED';
CREATE INDEX payment_created_idx ON payment (created_at);
