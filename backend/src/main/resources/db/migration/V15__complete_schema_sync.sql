-- ============================================================
-- V15__complete_schema_sync.sql
-- Synchronizes Flyway MySQL schema with all JPA entities so a
-- fresh MySQL database works seamlessly with ddl-auto=validate.
-- ============================================================

-- 1. Missing columns on existing tables
ALTER TABLE users
    ADD COLUMN is_late_comer_permitted BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE visitors
    ADD COLUMN photo_path VARCHAR(500) NULL,
    ADD COLUMN face_id VARCHAR(100) NULL;

ALTER TABLE hostel_outpasses
    ADD COLUMN student_note TEXT NULL;

ALTER TABLE vehicle_logs
    ADD COLUMN action_time DATETIME(6) NULL,
    ADD COLUMN processed_by_guard_id BIGINT NULL,
    ADD CONSTRAINT fk_vehicle_logs_processed_by_guard
        FOREIGN KEY (processed_by_guard_id) REFERENCES users (id) ON DELETE SET NULL;

-- 2. Authorized Students Roster
CREATE TABLE IF NOT EXISTS authorized_students (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    student_id    VARCHAR(30)  NOT NULL,
    enrollment_no VARCHAR(30),
    prn           VARCHAR(30),
    roll_number   VARCHAR(30),
    full_name     VARCHAR(150) NOT NULL,
    gender        VARCHAR(20),
    department    VARCHAR(100),
    academic_year VARCHAR(20),
    class_name    VARCHAR(50),
    division      VARCHAR(20),
    email         VARCHAR(100),
    mobile        VARCHAR(30),
    created_at    DATETIME(6)  NOT NULL DEFAULT NOW(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_authorized_students_student_id UNIQUE (student_id)
);

CREATE INDEX idx_authorized_students_prn ON authorized_students (prn);
CREATE INDEX idx_authorized_students_roll ON authorized_students (roll_number);

-- 3. Authorized Faculty Roster
CREATE TABLE IF NOT EXISTS authorized_faculty (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    emp_no     VARCHAR(30)  NOT NULL,
    full_name  VARCHAR(150) NOT NULL,
    staff_type VARCHAR(50),
    department VARCHAR(100),
    email      VARCHAR(100),
    created_at DATETIME(6)  NOT NULL DEFAULT NOW(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_authorized_faculty_emp_no UNIQUE (emp_no)
);

-- 4. Faculty Profiles
CREATE TABLE IF NOT EXISTS faculty_profiles (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    user_id      BIGINT       NOT NULL,
    emp_no       VARCHAR(30)  NOT NULL,
    department   VARCHAR(100),
    staff_type   VARCHAR(50),
    cabin_number VARCHAR(50),
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   DATETIME(6)  NOT NULL DEFAULT NOW(6),
    updated_at   DATETIME(6)  NOT NULL DEFAULT NOW(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_faculty_profiles_user_id UNIQUE (user_id),
    CONSTRAINT uq_faculty_profiles_emp_no UNIQUE (emp_no),
    CONSTRAINT fk_faculty_profiles_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

-- 5. Faculty Outpasses
CREATE TABLE IF NOT EXISTS faculty_outpasses (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    pass_number           VARCHAR(50)  NOT NULL,
    faculty_user_id       BIGINT       NOT NULL,
    faculty_emp_no        VARCHAR(30)  NOT NULL,
    faculty_name          VARCHAR(150) NOT NULL,
    department            VARCHAR(100),
    reason                VARCHAR(100) NOT NULL,
    explanation           TEXT,
    status                VARCHAR(30)  NOT NULL,
    generated_at          DATETIME(6)  NOT NULL,
    departure_time        DATETIME(6),
    actual_return_time    DATETIME(6),
    confirmed_by_guard_id BIGINT,
    guard_notes           TEXT,
    gate_id               BIGINT,
    created_at            DATETIME(6)  NOT NULL DEFAULT NOW(6),
    updated_at            DATETIME(6)  NOT NULL DEFAULT NOW(6),
    PRIMARY KEY (id),
    CONSTRAINT uq_faculty_outpasses_pass_number UNIQUE (pass_number),
    CONSTRAINT fk_faculty_outpasses_user
        FOREIGN KEY (faculty_user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_faculty_outpasses_guard
        FOREIGN KEY (confirmed_by_guard_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_faculty_outpasses_gate
        FOREIGN KEY (gate_id) REFERENCES gates (id) ON DELETE SET NULL
);

CREATE INDEX idx_faculty_outpasses_status ON faculty_outpasses (status);
CREATE INDEX idx_faculty_outpasses_emp_no ON faculty_outpasses (faculty_emp_no);

-- 6. Staff Break Logs
CREATE TABLE IF NOT EXISTS staff_break_logs (
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    user_id          BIGINT      NOT NULL,
    start_time       DATETIME(6) NOT NULL,
    end_time         DATETIME(6),
    duration_minutes INT,
    status           VARCHAR(20) NOT NULL DEFAULT 'ONGOING',
    note             TEXT,
    created_at       DATETIME(6) NOT NULL DEFAULT NOW(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_staff_break_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
