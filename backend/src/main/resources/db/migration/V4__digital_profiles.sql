-- Customer-owned primary digital profiles; card IDs in Phase 4 will reference profiles.id,
-- never mutable slugs. Existing order artwork assets remain separate.
CREATE TABLE profiles (
  id UUID PRIMARY KEY,
  owner_user_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
  slug VARCHAR(64) NOT NULL UNIQUE,
  display_name VARCHAR(120) NOT NULL,
  professional_title VARCHAR(120) NOT NULL DEFAULT '',
  business_name VARCHAR(140) NOT NULL DEFAULT '',
  biography VARCHAR(500) NOT NULL DEFAULT '',
  contact_email VARCHAR(320) NOT NULL DEFAULT '',
  phone_number VARCHAR(35) NOT NULL DEFAULT '',
  website_url VARCHAR(500) NOT NULL DEFAULT '',
  address VARCHAR(300) NOT NULL DEFAULT '',
  title_public BOOLEAN NOT NULL DEFAULT TRUE,
  business_public BOOLEAN NOT NULL DEFAULT TRUE,
  biography_public BOOLEAN NOT NULL DEFAULT TRUE,
  email_public BOOLEAN NOT NULL DEFAULT FALSE,
  phone_public BOOLEAN NOT NULL DEFAULT FALSE,
  website_public BOOLEAN NOT NULL DEFAULT FALSE,
  address_public BOOLEAN NOT NULL DEFAULT FALSE,
  publication_status VARCHAR(16) NOT NULL DEFAULT 'DRAFT'
    CHECK (publication_status IN ('DRAFT', 'PUBLISHED', 'SUSPENDED')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT profile_slug_valid CHECK (slug ~ '^[a-z][a-z0-9]*(?:-[a-z0-9]+)*$')
);
CREATE INDEX profiles_published_slug_idx ON profiles (slug) WHERE publication_status = 'PUBLISHED';

CREATE TABLE profile_links (
  id UUID PRIMARY KEY,
  profile_id UUID NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
  link_type VARCHAR(16) NOT NULL CHECK (link_type IN ('SOCIAL', 'WEBSITE', 'CUSTOM')),
  label VARCHAR(64) NOT NULL,
  url VARCHAR(500) NOT NULL,
  sort_order INTEGER NOT NULL CHECK (sort_order BETWEEN 0 AND 19),
  is_public BOOLEAN NOT NULL DEFAULT FALSE,
  UNIQUE (profile_id, sort_order)
);
CREATE INDEX profile_links_profile_order_idx ON profile_links(profile_id, sort_order);

-- Separate ownership model: profile media are NOT order assets.
CREATE TABLE profile_assets (
  id UUID PRIMARY KEY,
  profile_id UUID NOT NULL UNIQUE REFERENCES profiles(id) ON DELETE CASCADE,
  owner_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  object_key VARCHAR(255) NOT NULL UNIQUE,
  bucket VARCHAR(120) NOT NULL,
  media_type VARCHAR(32) NOT NULL DEFAULT 'image/png',
  size_bytes BIGINT NOT NULL CHECK (size_bytes BETWEEN 1 AND 8388608),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX profile_assets_owner_idx ON profile_assets(owner_user_id);
