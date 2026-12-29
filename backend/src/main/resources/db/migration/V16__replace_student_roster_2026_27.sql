-- ============================================================
-- V16__replace_student_roster_2026_27.sql
-- Removes legacy TE E&TCE (1).xlsx / authorized_students.json
-- student authentication data so the 2026-27 All On-roll FE to PhD
-- student list serves as the clean single source of truth.
-- ============================================================

-- 1. Revoke all refresh tokens held by legacy STUDENT accounts
DELETE rt FROM refresh_tokens rt
JOIN users u ON rt.user_id = u.id
WHERE u.role = 'STUDENT';

-- 2. Deactivate & retire legacy STUDENT login credentials without breaking FKs on passes/audit logs
UPDATE users
SET
    active = FALSE,
    password_hash = '$2a$12$DisabledLegacyStudentAccount0000000000000000000000',
    username = CONCAT('legacy_student_', id, '_', LEFT(username, 30)),
    email = CASE
        WHEN email IS NOT NULL THEN CONCAT('legacy_', id, '_', LEFT(email, 60))
        ELSE NULL
    END
WHERE role = 'STUDENT'
  AND username NOT LIKE 'legacy_student_%';

-- 3. Mark legacy student_profiles inactive and retire unique PRN constraint collision
UPDATE student_profiles sp
JOIN users u ON sp.user_id = u.id
SET
    sp.active = FALSE,
    sp.prn = CONCAT('LEG_', sp.id, '_', LEFT(sp.prn, 20))
WHERE u.role = 'STUDENT'
  AND sp.prn NOT LIKE 'LEG_%';

-- 4. Clear legacy TE E&TCE authorized_students directory (repopulated at boot by StudentExcelDataLoader)
DELETE FROM authorized_students;
