-- ============================================================
-- V18__faculty_outpass_qr_tokens.sql
-- Adds persisted opaque QR token tracking columns to
-- faculty_outpasses.
-- Safe & idempotent for MySQL 8.0+ / 8.4.
-- ============================================================

-- 1. faculty_outpasses.qr_token
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'faculty_outpasses' AND COLUMN_NAME = 'qr_token'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE faculty_outpasses ADD COLUMN qr_token VARCHAR(64) NULL AFTER status',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. faculty_outpasses.qr_issued_at
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'faculty_outpasses' AND COLUMN_NAME = 'qr_issued_at'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE faculty_outpasses ADD COLUMN qr_issued_at DATETIME(6) NULL AFTER qr_token',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3. Unique index on faculty_outpasses(qr_token)
SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'faculty_outpasses' AND INDEX_NAME = 'uq_fo_qr_token'
);
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE faculty_outpasses ADD CONSTRAINT uq_fo_qr_token UNIQUE (qr_token)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
