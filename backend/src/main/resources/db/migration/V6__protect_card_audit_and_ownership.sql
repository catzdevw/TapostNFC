-- Enforce append-only QA, card status and activation attempt evidence.
-- Token and owner IDs are immutable even to application code on UPDATE; controlled changes to
-- consumed_at/revoked_at remain allowed for one-time invitation lifecycle.
CREATE FUNCTION tapost_reject_history_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  RAISE EXCEPTION 'Card audit evidence is append-only';
END
$$;
CREATE TRIGGER card_events_append_only BEFORE UPDATE OR DELETE ON card_events
  FOR EACH ROW EXECUTE FUNCTION tapost_reject_history_mutation();
CREATE TRIGGER card_qa_append_only BEFORE UPDATE OR DELETE ON card_qa_events
  FOR EACH ROW EXECUTE FUNCTION tapost_reject_history_mutation();
CREATE TRIGGER card_attempts_append_only BEFORE UPDATE OR DELETE ON card_activation_attempts
  FOR EACH ROW EXECUTE FUNCTION tapost_reject_history_mutation();

CREATE FUNCTION tapost_protect_invitation_binding() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF NEW.card_id <> OLD.card_id OR NEW.token_hash <> OLD.token_hash
     OR NEW.intended_email <> OLD.intended_email OR NEW.issued_by <> OLD.issued_by
     OR NEW.expires_at > OLD.expires_at THEN
    RAISE EXCEPTION 'Card invitation binding is immutable and expiry cannot be extended';
  END IF;
  RETURN NEW;
END
$$;
CREATE TRIGGER activation_binding_guard BEFORE UPDATE ON card_activations
  FOR EACH ROW EXECUTE FUNCTION tapost_protect_invitation_binding();

CREATE FUNCTION tapost_protect_owner_and_terminal_status() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF (OLD.assigned_user_id IS NOT NULL AND NEW.assigned_user_id IS DISTINCT FROM OLD.assigned_user_id)
    OR (OLD.profile_id IS NOT NULL AND NEW.profile_id IS DISTINCT FROM OLD.profile_id) THEN
    RAISE EXCEPTION 'Activated card owner and profile identity cannot change';
  END IF;
  IF OLD.status IN ('DISABLED','LOST','REPLACED') AND NEW.status IS DISTINCT FROM OLD.status THEN
    RAISE EXCEPTION 'A disabled, lost or replaced card cannot be reactivated';
  END IF;
  RETURN NEW;
END
$$;
CREATE TRIGGER cards_owner_terminal_guard BEFORE UPDATE ON cards
  FOR EACH ROW EXECUTE FUNCTION tapost_protect_owner_and_terminal_status();
