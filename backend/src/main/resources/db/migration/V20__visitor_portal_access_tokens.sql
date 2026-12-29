-- ============================================================
-- V20__visitor_portal_access_tokens.sql
-- Adds hashed per-visit portal capability token tracking to
-- visitors so self-registered visitors can securely retrieve
-- their approved pass and QR without user login accounts.
-- Safe & idempotent for MySQL 8.0+ / 8.4.
-- ============================================================

-- 1. visitors.portal_token_hash
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'visitors' AND COLUMN_NAME = 'portal_token_hash'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE visitors ADD COLUMN portal_token_hash VARCHAR(64) NULL AFTER qr_issued_at',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. visitors.portal_token_expires_at
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'visitors' AND COLUMN_NAME = 'portal_token_expires_at'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE visitors ADD COLUMN portal_token_expires_at DATETIME(6) NULL AFTER portal_token_hash',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3. Unique index on visitors(portal_token_hash)
SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'visitors' AND INDEX_NAME = 'uq_visitors_portal_token_hash'
);
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE visitors ADD CONSTRAINT uq_visitors_portal_token_hash UNIQUE (portal_token_hash)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
