-- ============================================================================
-- Manual Inspection & Cleanup Script: Test Employees 901 / 902
-- NOTE: Standalone script in scripts/ (NOT a Flyway migration).
--       Run PART 1 (read-only SELECTs) first to inspect related records.
--       Only uncomment and execute PART 2 after reviewing PART 1 results.
-- ============================================================================

-- ============================================================================
-- PART 1: READ-ONLY INSPECTION (SAFE TO RUN FIRST)
-- ============================================================================

-- 1. Identify matching employee records and linked app_user accounts
SELECT
    e.id            AS employee_id,
    e.employee_code,
    e.full_name,
    e.email,
    e.status,
    e.hire_date,
    e.resigned_date,
    u.id            AS user_id,
    u.username,
    u.role
FROM employee e
LEFT JOIN app_user u ON u.employee_id = e.id
WHERE e.full_name ILIKE '%Nhan vien Test 901%'
   OR e.full_name ILIKE '%Nhan vien Test 902%'
   OR e.full_name ILIKE '%Nhân viên Test 901%'
   OR e.full_name ILIKE '%Nhân viên Test 902%'
   OR e.employee_code IN ('TEST901', 'TEST902', 'NV901', 'NV902');

-- 2. Summary counts across all related tables
WITH target_emp AS (
    SELECT e.id AS employee_id, u.id AS user_id
    FROM employee e
    LEFT JOIN app_user u ON u.employee_id = e.id
    WHERE e.full_name ILIKE '%Nhan vien Test 901%'
       OR e.full_name ILIKE '%Nhan vien Test 902%'
       OR e.full_name ILIKE '%Nhân viên Test 901%'
       OR e.full_name ILIKE '%Nhân viên Test 902%'
       OR e.employee_code IN ('TEST901', 'TEST902', 'NV901', 'NV902')
)
SELECT 'employee' AS table_name, COUNT(*) AS related_rows
FROM employee WHERE id IN (SELECT employee_id FROM target_emp)
UNION ALL
SELECT 'app_user', COUNT(*)
FROM app_user WHERE id IN (SELECT user_id FROM target_emp WHERE user_id IS NOT NULL)
UNION ALL
SELECT 'attendance_record (employee_id)', COUNT(*)
FROM attendance_record WHERE employee_id IN (SELECT employee_id FROM target_emp)
UNION ALL
SELECT 'attendance_record (adjusted_by)', COUNT(*)
FROM attendance_record WHERE adjusted_by IN (SELECT user_id FROM target_emp WHERE user_id IS NOT NULL)
UNION ALL
SELECT 'attendance_personal_note', COUNT(*)
FROM attendance_personal_note WHERE employee_id IN (SELECT employee_id FROM target_emp)
UNION ALL
SELECT 'leave_request (employee_id)', COUNT(*)
FROM leave_request WHERE employee_id IN (SELECT employee_id FROM target_emp)
UNION ALL
SELECT 'leave_request (reviewer_id)', COUNT(*)
FROM leave_request WHERE reviewer_id IN (SELECT user_id FROM target_emp WHERE user_id IS NOT NULL)
UNION ALL
SELECT 'payroll_record (employee_id)', COUNT(*)
FROM payroll_record WHERE employee_id IN (SELECT employee_id FROM target_emp)
UNION ALL
SELECT 'payroll_record (finalized_by)', COUNT(*)
FROM payroll_record WHERE finalized_by IN (SELECT user_id FROM target_emp WHERE user_id IS NOT NULL)
UNION ALL
SELECT 'app_notification (recipient_user_id)', COUNT(*)
FROM app_notification WHERE recipient_user_id IN (SELECT user_id FROM target_emp WHERE user_id IS NOT NULL)
UNION ALL
SELECT 'password_reset_request (target_user_id)', COUNT(*)
FROM password_reset_request WHERE target_user_id IN (SELECT user_id FROM target_emp WHERE user_id IS NOT NULL)
UNION ALL
SELECT 'password_reset_request (processed_by_user_id)', COUNT(*)
FROM password_reset_request WHERE processed_by_user_id IN (SELECT user_id FROM target_emp WHERE user_id IS NOT NULL);

-- 3. Detailed rows (optional drill-down before deletion)
WITH target_emp AS (
    SELECT e.id AS employee_id, u.id AS user_id
    FROM employee e
    LEFT JOIN app_user u ON u.employee_id = e.id
    WHERE e.full_name ILIKE '%Nhan vien Test 901%'
       OR e.full_name ILIKE '%Nhan vien Test 902%'
       OR e.full_name ILIKE '%Nhân viên Test 901%'
       OR e.full_name ILIKE '%Nhân viên Test 902%'
       OR e.employee_code IN ('TEST901', 'TEST902', 'NV901', 'NV902')
)
SELECT ar.* FROM attendance_record ar
WHERE ar.employee_id IN (SELECT employee_id FROM target_emp);

WITH target_emp AS (
    SELECT e.id AS employee_id
    FROM employee e
    WHERE e.full_name ILIKE '%Nhan vien Test 901%'
       OR e.full_name ILIKE '%Nhan vien Test 902%'
       OR e.full_name ILIKE '%Nhân viên Test 901%'
       OR e.full_name ILIKE '%Nhân viên Test 902%'
       OR e.employee_code IN ('TEST901', 'TEST902', 'NV901', 'NV902')
)
SELECT pr.* FROM payroll_record pr
WHERE pr.employee_id IN (SELECT employee_id FROM target_emp);

WITH target_emp AS (
    SELECT e.id AS employee_id
    FROM employee e
    WHERE e.full_name ILIKE '%Nhan vien Test 901%'
       OR e.full_name ILIKE '%Nhan vien Test 902%'
       OR e.full_name ILIKE '%Nhân viên Test 901%'
       OR e.full_name ILIKE '%Nhân viên Test 902%'
       OR e.employee_code IN ('TEST901', 'TEST902', 'NV901', 'NV902')
)
SELECT lr.* FROM leave_request lr
WHERE lr.employee_id IN (SELECT employee_id FROM target_emp);


-- ============================================================================
-- PART 2: MANUAL CLEANUP (UNCOMMENT ONLY AFTER REVIEWING PART 1)
-- ============================================================================
/*
BEGIN;

CREATE TEMP TABLE tmp_cleanup_targets AS
SELECT e.id AS employee_id, u.id AS user_id
FROM employee e
LEFT JOIN app_user u ON u.employee_id = e.id
WHERE e.full_name ILIKE '%Nhan vien Test 901%'
   OR e.full_name ILIKE '%Nhan vien Test 902%'
   OR e.full_name ILIKE '%Nhân viên Test 901%'
   OR e.full_name ILIKE '%Nhân viên Test 902%'
   OR e.employee_code IN ('TEST901', 'TEST902', 'NV901', 'NV902');

-- Clear optional audit references pointing to target users
UPDATE attendance_record
SET adjusted_by = NULL
WHERE adjusted_by IN (SELECT user_id FROM tmp_cleanup_targets WHERE user_id IS NOT NULL);

UPDATE leave_request
SET reviewer_id = NULL
WHERE reviewer_id IN (SELECT user_id FROM tmp_cleanup_targets WHERE user_id IS NOT NULL);

UPDATE payroll_record
SET finalized_by = NULL
WHERE finalized_by IN (SELECT user_id FROM tmp_cleanup_targets WHERE user_id IS NOT NULL);

UPDATE password_reset_request
SET processed_by_user_id = NULL
WHERE processed_by_user_id IN (SELECT user_id FROM tmp_cleanup_targets WHERE user_id IS NOT NULL);

-- Delete dependent records in FK-safe order
DELETE FROM password_reset_request
WHERE target_user_id IN (SELECT user_id FROM tmp_cleanup_targets WHERE user_id IS NOT NULL);

DELETE FROM app_notification
WHERE recipient_user_id IN (SELECT user_id FROM tmp_cleanup_targets WHERE user_id IS NOT NULL);

DELETE FROM attendance_personal_note
WHERE employee_id IN (SELECT employee_id FROM tmp_cleanup_targets);

DELETE FROM payroll_record
WHERE employee_id IN (SELECT employee_id FROM tmp_cleanup_targets);

DELETE FROM leave_request
WHERE employee_id IN (SELECT employee_id FROM tmp_cleanup_targets);

DELETE FROM attendance_record
WHERE employee_id IN (SELECT employee_id FROM tmp_cleanup_targets);

DELETE FROM app_user
WHERE id IN (SELECT user_id FROM tmp_cleanup_targets WHERE user_id IS NOT NULL);

DELETE FROM employee
WHERE id IN (SELECT employee_id FROM tmp_cleanup_targets);

DROP TABLE tmp_cleanup_targets;

COMMIT;
*/
