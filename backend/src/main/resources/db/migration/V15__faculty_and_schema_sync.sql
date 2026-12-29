-- ============================================================
-- V15__faculty_and_schema_sync.sql
-- Synchronizes Flyway schema with all active JPA entities:
--   - Extends users.role ENUM and adds users.is_late_comer_permitted
--   - Adds visitors.photo_path, visitors.face_id, and idx_visitors_face_id
--   - Adds hostel_outpasses.student_note
--   - Creates authorized_students, authorized_faculty, faculty_profiles,
--     faculty_outpasses, and staff_break_logs tables
-- MySQL 8.0+ / 8.4 compatible
-- ============================================================

-- 1. Extend users.role ENUM to cover all UserRole values
ALTER TABLE users
    MODIFY COLUMN role ENUM(
        'ADMIN',
        'SECURITY_OFFICER',
        'SECURITY_GUARD',
        'HOSTEL_WARDEN',
        'CANTEEN_MANAGER',
        'VISITOR',
        'STUDENT',
        'STAFF',
        'GUARD',
        'CANTEEN_STAFF',
        'FACULTY',
        'HOD',
        'OTHER'
    ) NOT NULL;

-- 2. Safely add users.is_late_comer_permitted if missing
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'users' AND COLUMN_NAME = 'is_late_comer_permitted'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE users ADD COLUMN is_late_comer_permitted BOOLEAN NOT NULL DEFAULT TRUE',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 3. Safely add visitors.photo_path and visitors.face_id if missing
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'visitors' AND COLUMN_NAME = 'photo_path'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE visitors ADD COLUMN photo_path VARCHAR(500) NULL AFTER photo_url',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'visitors' AND COLUMN_NAME = 'face_id'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE visitors ADD COLUMN face_id VARCHAR(100) NULL AFTER photo_path',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'visitors' AND INDEX_NAME = 'idx_visitors_face_id'
);
SET @sql := IF(@idx_exists = 0,
    'CREATE INDEX idx_visitors_face_id ON visitors (face_id)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 4. Safely add hostel_outpasses.student_note if missing
SET @col_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'hostel_outpasses' AND COLUMN_NAME = 'student_note'
);
SET @sql := IF(@col_exists = 0,
    'ALTER TABLE hostel_outpasses ADD COLUMN student_note TEXT NULL AFTER reason',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 5. TABLE: authorized_students
CREATE TABLE IF NOT EXISTS authorized_students (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    student_id     VARCHAR(30)  NOT NULL,
    enrollment_no  VARCHAR(30),
    prn            VARCHAR(30),
    roll_number    VARCHAR(30),
    full_name      VARCHAR(150) NOT NULL,
    gender         VARCHAR(20),
    department     VARCHAR(100),
    academic_year  VARCHAR(20),
    class_name     VARCHAR(50),
    division       VARCHAR(20),
    email          VARCHAR(100),
    mobile         VARCHAR(30),
    created_at     DATETIME(6)  NOT NULL DEFAULT NOW(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_authorized_students_student_id UNIQUE (student_id)
) COMMENT = 'Institutional authorized student directory';

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'authorized_students' AND INDEX_NAME = 'idx_auth_students_prn'
);
SET @sql := IF(@idx_exists = 0,
    'CREATE INDEX idx_auth_students_prn ON authorized_students (prn)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'authorized_students' AND INDEX_NAME = 'idx_auth_students_roll'
);
SET @sql := IF(@idx_exists = 0,
    'CREATE INDEX idx_auth_students_roll ON authorized_students (roll_number)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 6. TABLE: authorized_faculty
CREATE TABLE IF NOT EXISTS authorized_faculty (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    emp_no      VARCHAR(30)  NOT NULL,
    full_name   VARCHAR(150) NOT NULL,
    staff_type  VARCHAR(50),
    department  VARCHAR(100),
    email       VARCHAR(100),
    created_at  DATETIME(6)  NOT NULL DEFAULT NOW(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_authorized_faculty_emp_no UNIQUE (emp_no)
) COMMENT = 'Institutional authorized faculty & staff directory';

-- 7. TABLE: faculty_profiles
CREATE TABLE IF NOT EXISTS faculty_profiles (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    user_id       BIGINT       NOT NULL,
    emp_no        VARCHAR(30)  NOT NULL,
    department    VARCHAR(100),
    staff_type    VARCHAR(50),
    cabin_number  VARCHAR(50),
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    DATETIME(6)  NOT NULL DEFAULT NOW(6),
    updated_at    DATETIME(6)  NOT NULL DEFAULT NOW(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_faculty_profiles_user_id UNIQUE (user_id),
    CONSTRAINT uq_faculty_profiles_emp_no UNIQUE (emp_no),
    CONSTRAINT fk_faculty_profiles_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) COMMENT = 'Faculty and staff profiles linked to user accounts';

-- 8. TABLE: faculty_outpasses
CREATE TABLE IF NOT EXISTS faculty_outpasses (
    id                     BIGINT       NOT NULL AUTO_INCREMENT,
    pass_number            VARCHAR(50)  NOT NULL,
    faculty_user_id        BIGINT       NOT NULL,
    faculty_emp_no         VARCHAR(30)  NOT NULL,
    faculty_name           VARCHAR(150) NOT NULL,
    department             VARCHAR(100),
    reason                 VARCHAR(100) NOT NULL,
    explanation            TEXT,
    status                 VARCHAR(30)  NOT NULL,
    generated_at           DATETIME(6)  NOT NULL,
    departure_time         DATETIME(6),
    actual_return_time     DATETIME(6),
    confirmed_by_guard_id  BIGINT,
    guard_notes            TEXT,
    gate_id                BIGINT,
    created_at             DATETIME(6)  NOT NULL DEFAULT NOW(6),
    updated_at             DATETIME(6)  NOT NULL DEFAULT NOW(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_faculty_outpasses_pass_number UNIQUE (pass_number),
    CONSTRAINT fk_faculty_outpasses_user
        FOREIGN KEY (faculty_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_faculty_outpasses_guard
        FOREIGN KEY (confirmed_by_guard_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_faculty_outpasses_gate
        FOREIGN KEY (gate_id) REFERENCES gates (id) ON DELETE SET NULL
) COMMENT = 'Faculty instant out-passes and gate return tracking';

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'faculty_outpasses' AND INDEX_NAME = 'idx_faculty_outpasses_user_status'
);
SET @sql := IF(@idx_exists = 0,
    'CREATE INDEX idx_faculty_outpasses_user_status ON faculty_outpasses (faculty_user_id, status)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'faculty_outpasses' AND INDEX_NAME = 'idx_faculty_outpasses_emp_no'
);
SET @sql := IF(@idx_exists = 0,
    'CREATE INDEX idx_faculty_outpasses_emp_no ON faculty_outpasses (faculty_emp_no)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 9. TABLE: staff_break_logs
CREATE TABLE IF NOT EXISTS staff_break_logs (
    id                BIGINT      NOT NULL AUTO_INCREMENT,
    user_id           BIGINT      NOT NULL,
    start_time        DATETIME(6) NOT NULL,
    end_time          DATETIME(6),
    duration_minutes  INT,
    status            VARCHAR(20) NOT NULL DEFAULT 'ONGOING',
    note              TEXT,
    created_at        DATETIME(6) NOT NULL DEFAULT NOW(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_staff_break_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT
) COMMENT = 'Staff and faculty break time tracking logs';

SET @idx_exists := (
    SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'staff_break_logs' AND INDEX_NAME = 'idx_staff_break_user_status'
);
SET @sql := IF(@idx_exists = 0,
    'CREATE INDEX idx_staff_break_user_status ON staff_break_logs (user_id, status)',
    'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
