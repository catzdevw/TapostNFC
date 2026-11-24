-- TAPOST-005 financial/workflow schema. Preserve orders, profiles, card identities and earlier audit records.
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_payment_status_check;
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_fulfillment_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_payment_status_check CHECK
 (payment_status IN ('UNPAID','PENDING_CONFIRMATION','PAID','REJECTED','REFUNDED'));
ALTER TABLE orders ADD CONSTRAINT orders_fulfillment_status_check CHECK
 (fulfillment_status IN ('PENDING_REVIEW','AWAITING_PAYMENT','IN_PRODUCTION',
 'QA_BLOCKED','READY_TO_SHIP','SHIPPED','DELIVERED','CANCELLED'));
ALTER TABLE orders ADD COLUMN owner_user_id UUID REFERENCES users(id),
 ADD COLUMN quote_version INTEGER NOT NULL DEFAULT 0,
 ADD COLUMN total_centavos BIGINT,
 ADD COLUMN currency CHAR(3) NOT NULL DEFAULT 'PHP',
 ADD COLUMN quotation_approved_by UUID REFERENCES users(id),
 ADD COLUMN quotation_approved_at TIMESTAMPTZ,
 ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE orders ADD CONSTRAINT quote_total_positive CHECK (total_centavos IS NULL OR total_centavos BETWEEN 0 AND 100000000000);
CREATE INDEX orders_owner_idx ON orders(owner_user_id,created_at DESC);
CREATE INDEX orders_status_idx ON orders(fulfillment_status,payment_status,created_at DESC);

CREATE TABLE order_quotations (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL REFERENCES orders(id),
  quotation_version INTEGER NOT NULL CHECK (quotation_version>0),
  unit_price_centavos BIGINT NOT NULL CHECK (unit_price_centavos BETWEEN 1 AND 10000000000),
  quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 100),
  items_centavos BIGINT NOT NULL CHECK (items_centavos>=0),
  shipping_centavos BIGINT NOT NULL CHECK (shipping_centavos>=0),
  adjustment_centavos BIGINT NOT NULL,
  total_centavos BIGINT NOT NULL CHECK (total_centavos>=0),
  notes VARCHAR(500) NOT NULL DEFAULT '',
  approved_by UUID NOT NULL REFERENCES users(id),
  approved_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(order_id,quotation_version)
);

CREATE TABLE payment_submissions (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL REFERENCES orders(id),
  customer_user_id UUID NOT NULL REFERENCES users(id),
  quotation_version INTEGER NOT NULL,
  method VARCHAR(32) NOT NULL CHECK (method IN ('BANK_TRANSFER','GCASH','MAYA','OTHER_APPROVED')),
  payment_reference VARCHAR(100) NOT NULL,
  claimed_centavos BIGINT NOT NULL CHECK (claimed_centavos>0),
  idempotency_key UUID NOT NULL UNIQUE,
  review_status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
    CHECK(review_status IN ('PENDING','APPROVED','REJECTED')),
  reviewed_by UUID REFERENCES users(id),
  reviewed_at TIMESTAMPTZ,
  review_notes VARCHAR(500),
  proof_bucket VARCHAR(120),
  proof_key VARCHAR(255) UNIQUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX payment_one_pending ON payment_submissions(order_id)
 WHERE review_status='PENDING';
CREATE INDEX payment_order_recent ON payment_submissions(order_id,created_at DESC);
CREATE UNIQUE INDEX payment_unique_verified_reference ON payment_submissions(method,payment_reference)
 WHERE review_status='APPROVED';

CREATE TABLE payment_events (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL REFERENCES orders(id),
  submission_id UUID REFERENCES payment_submissions(id),
  actor_user_id UUID REFERENCES users(id),
  event_type VARCHAR(48) NOT NULL,
  previous_status VARCHAR(24),
  next_status VARCHAR(24),
  amount_centavos BIGINT,
  details VARCHAR(300) NOT NULL DEFAULT '',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX payment_events_order_idx ON payment_events(order_id,created_at);

CREATE TABLE order_events (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL REFERENCES orders(id),
  actor_user_id UUID REFERENCES users(id),
  event_type VARCHAR(48) NOT NULL,
  previous_status VARCHAR(30),
  next_status VARCHAR(30),
  details VARCHAR(300) NOT NULL DEFAULT '',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX order_events_order_idx ON order_events(order_id,created_at);

CREATE TABLE order_shipments (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL UNIQUE REFERENCES orders(id),
  courier VARCHAR(120) NOT NULL,
  shipment_reference VARCHAR(120) NOT NULL,
  tracking_url VARCHAR(500),
  shipped_by UUID NOT NULL REFERENCES users(id),
  shipped_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  delivered_by UUID REFERENCES users(id),
  delivered_at TIMESTAMPTZ,
  notes VARCHAR(500) NOT NULL DEFAULT ''
);

CREATE TABLE order_card_allocations (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL REFERENCES orders(id),
  card_id UUID NOT NULL REFERENCES cards(id),
  allocated_by UUID NOT NULL REFERENCES users(id),
  allocated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  released_by UUID REFERENCES users(id),
  released_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX one_active_card_allocation ON order_card_allocations(card_id)
 WHERE released_at IS NULL;
CREATE INDEX allocations_order_idx ON order_card_allocations(order_id,released_at);
CREATE TABLE order_allocation_events (
  id UUID PRIMARY KEY, order_id UUID NOT NULL REFERENCES orders(id),
  card_id UUID NOT NULL REFERENCES cards(id), actor_user_id UUID NOT NULL REFERENCES users(id),
  action VARCHAR(20) NOT NULL CHECK(action IN ('ALLOCATED','RELEASED')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Explicit possession of a random email token, NOT matching email text, links anonymous orders.
CREATE TABLE order_claim_tokens (
  id UUID PRIMARY KEY,
  order_id UUID NOT NULL REFERENCES orders(id),
  user_id UUID NOT NULL REFERENCES users(id),
  token_hash VARCHAR(64) NOT NULL UNIQUE,
  expires_at TIMESTAMPTZ NOT NULL,
  consumed_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX claim_order_recent ON order_claim_tokens(order_id,created_at DESC);

ALTER TABLE inventory_batches ADD COLUMN mode VARCHAR(12) NOT NULL DEFAULT 'DEMO'
  CHECK(mode IN ('DEMO','COMMERCIAL'));

CREATE FUNCTION tapost_immutable_ledger() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'Financial and inventory event history is append-only';
END $$;
CREATE TRIGGER quote_append_only BEFORE UPDATE OR DELETE ON order_quotations FOR EACH ROW EXECUTE FUNCTION tapost_immutable_ledger();
CREATE TRIGGER payment_event_append_only BEFORE UPDATE OR DELETE ON payment_events FOR EACH ROW EXECUTE FUNCTION tapost_immutable_ledger();
CREATE TRIGGER order_event_append_only BEFORE UPDATE OR DELETE ON order_events FOR EACH ROW EXECUTE FUNCTION tapost_immutable_ledger();
CREATE TRIGGER allocation_event_append_only BEFORE UPDATE OR DELETE ON order_allocation_events FOR EACH ROW EXECUTE FUNCTION tapost_immutable_ledger();
-- Do not alter a card's existing identity or owner; commercial allocation only changes order_id.
