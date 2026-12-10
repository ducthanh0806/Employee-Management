ALTER TABLE leave_request ADD COLUMN duration_type VARCHAR(20) NOT NULL DEFAULT 'FULL_DAY';
ALTER TABLE leave_request ADD COLUMN start_time TIME NULL;
ALTER TABLE leave_request ADD COLUMN end_time TIME NULL;
ALTER TABLE leave_request ADD COLUMN leave_minutes INT NOT NULL DEFAULT 0;

UPDATE leave_request
SET duration_type = 'FULL_DAY',
    leave_minutes = days * 480;

ALTER TABLE payroll_record ADD COLUMN paid_leave_minutes INT NOT NULL DEFAULT 0;
ALTER TABLE payroll_record ADD COLUMN unpaid_leave_minutes INT NOT NULL DEFAULT 0;

UPDATE payroll_record
SET paid_leave_minutes = paid_leave_days * 480,
    unpaid_leave_minutes = unpaid_leave_days * 480;
