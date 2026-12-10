ALTER TABLE app_user ADD COLUMN display_name VARCHAR(150);

UPDATE app_user u
SET display_name = (
    SELECT e.full_name
    FROM employee e
    WHERE e.id = u.employee_id
)
WHERE u.employee_id IS NOT NULL;

UPDATE app_user
SET display_name = username
WHERE display_name IS NULL;

ALTER TABLE app_user ALTER COLUMN employee_id DROP NOT NULL;

ALTER TABLE attendance_record ADD COLUMN adjusted_by_user_id BIGINT;
ALTER TABLE attendance_record
    ADD CONSTRAINT fk_attendance_adjusted_by_user
    FOREIGN KEY (adjusted_by_user_id) REFERENCES app_user (id);

UPDATE attendance_record ar
SET adjusted_by_user_id = (
    SELECT u.id
    FROM app_user u
    WHERE u.employee_id = ar.adjusted_by_employee_id
)
WHERE ar.adjusted_by_employee_id IS NOT NULL;

ALTER TABLE leave_request ADD COLUMN reviewer_user_id BIGINT;
ALTER TABLE leave_request
    ADD CONSTRAINT fk_leave_reviewer_user
    FOREIGN KEY (reviewer_user_id) REFERENCES app_user (id);

UPDATE leave_request lr
SET reviewer_user_id = (
    SELECT u.id
    FROM app_user u
    WHERE u.employee_id = lr.reviewer_id
)
WHERE lr.reviewer_id IS NOT NULL;

ALTER TABLE payroll_record ADD COLUMN finalized_by_user_id BIGINT;
ALTER TABLE payroll_record
    ADD CONSTRAINT fk_payroll_finalized_by_user
    FOREIGN KEY (finalized_by_user_id) REFERENCES app_user (id);

UPDATE payroll_record pr
SET finalized_by_user_id = (
    SELECT u.id
    FROM app_user u
    WHERE u.employee_id = pr.finalized_by
)
WHERE pr.finalized_by IS NOT NULL;

UPDATE attendance_record
SET adjusted_by_employee_id = NULL
WHERE adjusted_by_employee_id IN (
    SELECT id FROM employee WHERE employee_code = 'ADMIN001'
);

UPDATE leave_request
SET reviewer_id = NULL
WHERE reviewer_id IN (
    SELECT id FROM employee WHERE employee_code = 'ADMIN001'
);

UPDATE payroll_record
SET finalized_by = NULL
WHERE finalized_by IN (
    SELECT id FROM employee WHERE employee_code = 'ADMIN001'
);

DELETE FROM attendance_record
WHERE employee_id IN (
    SELECT id FROM employee WHERE employee_code = 'ADMIN001'
);

DELETE FROM leave_request
WHERE employee_id IN (
    SELECT id FROM employee WHERE employee_code = 'ADMIN001'
);

DELETE FROM payroll_record
WHERE employee_id IN (
    SELECT id FROM employee WHERE employee_code = 'ADMIN001'
);

UPDATE app_user
SET employee_id = NULL,
    display_name = COALESCE(display_name, 'Quản trị Hệ thống')
WHERE username = 'ADMIN001';

DELETE FROM employee
WHERE employee_code = 'ADMIN001';
