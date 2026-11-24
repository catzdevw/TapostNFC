-- TAPOST-004: permanent NFC card identity, isolated from editable profile slugs.
CREATE TABLE inventory_batches (
  id UUID PRIMARY KEY,
  reference VARCHAR(50) NOT NULL UNIQUE,
  supplier VARCHAR(160) NOT NULL,
  chip_type VARCHAR(20) NOT NULL CHECK (chip_type = 'NTAG213'),
  quantity_received INTEGER NOT NULL CHECK (quantity_received BETWEEN 1 AND 10000),
  created_by UUID NOT NULL REFERENCES users(id),
  received_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE cards (
  id UUID PRIMARY KEY,
  public_token VARCHAR(40) NOT NULL UNIQUE,
  reference VARCHAR(32) NOT NULL UNIQUE,
  batch_id UUID NOT NULL REFERENCES inventory_batches(id),
  chip_type VARCHAR(20) NOT NULL CHECK (chip_type = 'NTAG213'),
  canonical_url VARCHAR(256) NOT NULL UNIQUE,
  status VARCHAR(20) NOT NULL DEFAULT 'IN_STOCK'
    CHECK (status IN ('IN_STOCK','RESERVED','PRINTED','ENCODED','QA_PASSED',
                     'ASSIGNED','ACTIVE','DISABLED','LOST','REPLACED')),
  order_id UUID REFERENCES orders(id),
  assigned_user_id UUID REFERENCES users(id),
  profile_id UUID REFERENCES profiles(id),
  demo BOOLEAN NOT NULL DEFAULT FALSE,
  qa_cycle INTEGER NOT NULL DEFAULT 0,
  activated_at TIMESTAMPTZ,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT card_owner_pair CHECK (
    (assigned_user_id IS NULL AND profile_id IS NULL)
    OR (assigned_user_id IS NOT NULL AND profile_id IS NOT NULL)),
  CONSTRAINT card_activation_owner CHECK
    (status <> 'ACTIVE' OR (assigned_user_id IS NOT NULL AND profile_id IS NOT NULL))
);
CREATE INDEX cards_batch_idx ON cards(batch_id);
CREATE INDEX cards_user_idx ON cards(assigned_user_id);
CREATE INDEX cards_profile_idx ON cards(profile_id);

-- Never allow an already-provisioned card to silently switch domains or tokens.
CREATE FUNCTION tapost_card_identity_immutable() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF NEW.id <> OLD.id OR NEW.public_token <> OLD.public_token
     OR NEW.canonical_url <> OLD.canonical_url OR NEW.reference <> OLD.reference
     OR NEW.batch_id <> OLD.batch_id OR NEW.chip_type <> OLD.chip_type THEN
    RAISE EXCEPTION 'Issued NFC card identity and canonical URL are immutable';
  END IF;
  RETURN NEW;
END
$$;
CREATE TRIGGER cards_identity_guard BEFORE UPDATE ON cards
  FOR EACH ROW EXECUTE FUNCTION tapost_card_identity_immutable();

CREATE TABLE card_activations (
  id UUID PRIMARY KEY,
  card_id UUID NOT NULL REFERENCES cards(id),
  intended_email VARCHAR(320) NOT NULL,
  token_hash VARCHAR(64) NOT NULL UNIQUE,
  issued_by UUID NOT NULL REFERENCES users(id),
  issued_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  expires_at TIMESTAMPTZ NOT NULL,
  consumed_at TIMESTAMPTZ,
  revoked_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX card_one_outstanding_invitation ON card_activations(card_id)
  WHERE consumed_at IS NULL AND revoked_at IS NULL;
CREATE INDEX card_activation_card_idx ON card_activations(card_id,issued_at DESC);

CREATE TABLE card_qa_events (
  id UUID PRIMARY KEY,
  card_id UUID NOT NULL REFERENCES cards(id),
  admin_user_id UUID NOT NULL REFERENCES users(id),
  qa_cycle INTEGER NOT NULL CHECK (qa_cycle >= 0),
  test_type VARCHAR(20) NOT NULL CHECK (test_type IN ('NFC_READBACK','QR_SCAN')),
  passed BOOLEAN NOT NULL,
  observed_url VARCHAR(256),
  notes VARCHAR(500) NOT NULL DEFAULT '',
  tested_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX card_qa_latest_idx ON card_qa_events(card_id,qa_cycle,test_type,tested_at DESC);

CREATE TABLE card_events (
  id UUID PRIMARY KEY,
  card_id UUID NOT NULL REFERENCES cards(id),
  actor_user_id UUID REFERENCES users(id),
  event_type VARCHAR(48) NOT NULL,
  previous_status VARCHAR(20),
  next_status VARCHAR(20),
  details VARCHAR(300) NOT NULL DEFAULT '',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX card_events_history_idx ON card_events(card_id,created_at,id);

CREATE TABLE card_activation_attempts (
  id UUID PRIMARY KEY,
  card_id UUID REFERENCES cards(id),
  actor_user_id UUID REFERENCES users(id),
  outcome VARCHAR(24) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX card_activation_attempts_recent_idx ON card_activation_attempts(created_at);
