-- Script de criação do banco e tabelas para MySQL 8+
-- Observação: Com spring.jpa.hibernate.ddl-auto=update e createDatabaseIfNotExist=true,
-- o próprio Spring Boot cria o banco e as tabelas automaticamente ao iniciar.

CREATE DATABASE IF NOT EXISTS familicia
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE familicia;

CREATE TABLE IF NOT EXISTS steam_families (
    id BINARY(16) NOT NULL,
    name VARCHAR(120) NOT NULL,
    owner_steam_id VARCHAR(32) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS members (
    id BINARY(16) NOT NULL,
    family_id BINARY(16) NULL,
    steam_id VARCHAR(32) NOT NULL,
    persona_name VARCHAR(100) NOT NULL,
    avatar_url VARCHAR(500) NULL,
    role VARCHAR(20) NOT NULL,
    pix_key VARCHAR(150) NULL,
    pix_merchant_name VARCHAR(25) NULL,
    pix_merchant_city VARCHAR(15) NULL,
    encrypted_steam_api_key VARCHAR(500) NULL,
    masked_steam_api_key VARCHAR(32) NULL,
    active BIT(1) NOT NULL DEFAULT b'1',
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_members_steam_id UNIQUE (steam_id),
    CONSTRAINT fk_members_family FOREIGN KEY (family_id) REFERENCES steam_families (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS game_splits (
    id BINARY(16) NOT NULL,
    created_by_id BINARY(16) NOT NULL,
    buyer_id BINARY(16) NULL,
    share_token BINARY(16) NOT NULL,
    steam_app_id BIGINT NULL,
    game_title VARCHAR(200) NOT NULL,
    game_cover_url VARCHAR(500) NULL,
    total_amount DECIMAL(12, 2) NOT NULL,
    purchase_date DATE NULL,
    status VARCHAR(30) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_game_splits_share_token UNIQUE (share_token),
    CONSTRAINT fk_game_splits_created_by FOREIGN KEY (created_by_id) REFERENCES members (id),
    CONSTRAINT fk_game_splits_buyer FOREIGN KEY (buyer_id) REFERENCES members (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS split_participants (
    id BINARY(16) NOT NULL,
    game_split_id BINARY(16) NOT NULL,
    member_id BINARY(16) NOT NULL,
    amount_owed DECIMAL(12, 2) NOT NULL,
    pix_payload TEXT NULL,
    tx_id VARCHAR(25) NULL,
    status VARCHAR(20) NOT NULL,
    paid_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_split_participant_member UNIQUE (game_split_id, member_id),
    CONSTRAINT fk_split_participants_split FOREIGN KEY (game_split_id) REFERENCES game_splits (id) ON DELETE CASCADE,
    CONSTRAINT fk_split_participants_member FOREIGN KEY (member_id) REFERENCES members (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS family_invites (
    id BINARY(16) NOT NULL,
    token BINARY(16) NOT NULL,
    created_by_id BINARY(16) NOT NULL,
    used_by_id BINARY(16) NULL,
    created_at DATETIME(6) NOT NULL,
    used_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_family_invites_token UNIQUE (token),
    CONSTRAINT fk_family_invites_created_by FOREIGN KEY (created_by_id) REFERENCES members (id),
    CONSTRAINT fk_family_invites_used_by FOREIGN KEY (used_by_id) REFERENCES members (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
