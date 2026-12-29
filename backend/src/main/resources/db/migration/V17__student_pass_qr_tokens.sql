-- ============================================================
-- V17__student_pass_qr_tokens.sql
-- Adds persisted opaque QR token tracking columns to
-- student_gate_passes and hostel_outpasses.
-- Safe & idempotent for MySQL 8.0+ / 8.4.
-- ============================================================

-- 1. student_gate_passes.qr_token
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_gate_passes' AND COLUMN_NAME = 'qr_token'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE student_gate_passes ADD COLUMN qr_token VARCHAR(64) NULL AFTER status',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. student_gate_passes.qr_issued_at
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_gate_passes' AND COLUMN_NAME = 'qr_issued_at'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE student_gate_passes ADD COLUMN qr_issued_at DATETIME(6) NULL AFTER qr_token',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3. Unique index on student_gate_passes(qr_token)
SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'student_gate_passes' AND INDEX_NAME = 'uq_sgp_qr_token'
);
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE student_gate_passes ADD CONSTRAINT uq_sgp_qr_token UNIQUE (qr_token)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4. hostel_outpasses.qr_token
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hostel_outpasses' AND COLUMN_NAME = 'qr_token'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE hostel_outpasses ADD COLUMN qr_token VARCHAR(64) NULL AFTER status',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 5. hostel_outpasses.qr_issued_at
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hostel_outpasses' AND COLUMN_NAME = 'qr_issued_at'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE hostel_outpasses ADD COLUMN qr_issued_at DATETIME(6) NULL AFTER qr_token',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 6. Unique index on hostel_outpasses(qr_token)
SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hostel_outpasses' AND INDEX_NAME = 'uq_ho_qr_token'
);
SET @sql := IF(@idx_exists = 0,
    'ALTER TABLE hostel_outpasses ADD CONSTRAINT uq_ho_qr_token UNIQUE (qr_token)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
