-- Domain tables will be added in the matching product phases.
CREATE TABLE schema_metadata (
  id UUID PRIMARY KEY,
  installed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
