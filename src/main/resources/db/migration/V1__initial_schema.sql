-- Schema inicial do Familicia (PostgreSQL / H2 MODE=PostgreSQL)

CREATE TABLE steam_families (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    owner_steam_id VARCHAR(32) NOT NULL,
    avatar_url TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE members (
    id UUID PRIMARY KEY,
    family_id UUID REFERENCES steam_families(id),
    steam_id VARCHAR(32) NOT NULL,
    persona_name VARCHAR(100) NOT NULL,
    avatar_url VARCHAR(500),
    role VARCHAR(20) NOT NULL,
    pix_key_type VARCHAR(20),
    pix_key VARCHAR(500),
    masked_pix_key VARCHAR(80),
    pix_merchant_name VARCHAR(25),
    pix_merchant_city VARCHAR(15),
    encrypted_steam_api_key VARCHAR(500),
    masked_steam_api_key VARCHAR(32),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_members_steam_id UNIQUE (steam_id)
);

CREATE TABLE game_splits (
    id UUID PRIMARY KEY,
    created_by_id UUID NOT NULL REFERENCES members(id),
    buyer_id UUID REFERENCES members(id),
    share_token UUID NOT NULL,
    steam_app_id BIGINT,
    game_title VARCHAR(200) NOT NULL,
    game_cover_url VARCHAR(500),
    description VARCHAR(500),
    total_amount NUMERIC(12, 2) NOT NULL,
    purchase_date DATE,
    status VARCHAR(30) NOT NULL,
    asaas_managed BOOLEAN DEFAULT FALSE,
    pix_fee_total NUMERIC(12, 2),
    payout_amount NUMERIC(12, 2),
    payout_status VARCHAR(20) DEFAULT 'NOT_APPLICABLE',
    asaas_transfer_id VARCHAR(100),
    payout_completed_at TIMESTAMP WITH TIME ZONE,
    payout_error_message VARCHAR(500),
    payment_deadline_minutes INTEGER DEFAULT 60,
    closed_at TIMESTAMP WITH TIME ZONE,
    payment_deadline_at TIMESTAMP WITH TIME ZONE,
    expired_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_game_splits_share_token UNIQUE (share_token)
);

CREATE TABLE split_participants (
    id UUID PRIMARY KEY,
    game_split_id UUID NOT NULL REFERENCES game_splits(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES members(id),
    amount_owed NUMERIC(12, 2) NOT NULL,
    pix_payload TEXT,
    tx_id VARCHAR(25),
    asaas_qr_code_id VARCHAR(100),
    asaas_payment_id VARCHAR(100),
    pix_fee_share NUMERIC(12, 2),
    status VARCHAR(20) NOT NULL,
    paid_at TIMESTAMP WITH TIME ZONE,
    refund_status VARCHAR(20) DEFAULT 'NOT_APPLICABLE',
    refunded_at TIMESTAMP WITH TIME ZONE,
    refund_error_message VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_split_participant_member UNIQUE (game_split_id, member_id)
);

CREATE TABLE family_invites (
    id UUID PRIMARY KEY,
    token UUID NOT NULL,
    created_by_id UUID NOT NULL REFERENCES members(id),
    used_by_id UUID REFERENCES members(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uk_family_invites_token UNIQUE (token)
);

CREATE TABLE split_votes (
    id UUID PRIMARY KEY,
    game_split_id UUID NOT NULL REFERENCES game_splits(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES members(id),
    vote_type VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_split_vote_member UNIQUE (game_split_id, member_id)
);

CREATE TABLE split_comments (
    id UUID PRIMARY KEY,
    game_split_id UUID NOT NULL REFERENCES game_splits(id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES members(id),
    sentiment VARCHAR(20) NOT NULL,
    content VARCHAR(500) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_members_family_id ON members(family_id);
CREATE INDEX idx_game_splits_status ON game_splits(status);
CREATE INDEX idx_game_splits_created_by_id ON game_splits(created_by_id);
CREATE INDEX idx_split_participants_asaas_qr_code_id ON split_participants(asaas_qr_code_id);
CREATE INDEX idx_family_invites_created_by_id ON family_invites(created_by_id);
CREATE INDEX idx_split_votes_game_split_id ON split_votes(game_split_id);
CREATE INDEX idx_split_comments_game_split_id ON split_comments(game_split_id);
