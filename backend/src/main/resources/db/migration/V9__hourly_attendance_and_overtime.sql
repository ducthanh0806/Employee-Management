ALTER TABLE attendance_record ADD COLUMN regular_minutes INT NOT NULL DEFAULT 0;
ALTER TABLE attendance_record ADD COLUMN overtime_minutes INT NOT NULL DEFAULT 0;

UPDATE attendance_record
SET regular_minutes = CASE
        WHEN status IN ('WEEKEND_WORK', 'HOLIDAY_WORK', 'ON_LEAVE') THEN 0
        WHEN work_minutes > 480 THEN 480
        ELSE work_minutes
    END,
    overtime_minutes = CASE
        WHEN status IN ('WEEKEND_WORK', 'HOLIDAY_WORK') THEN work_minutes
        WHEN status = 'ON_LEAVE' THEN 0
        WHEN work_minutes > 480 THEN work_minutes - 480
        ELSE 0
    END;

ALTER TABLE payroll_record ADD COLUMN standard_working_minutes INT NOT NULL DEFAULT 0;
ALTER TABLE payroll_record ADD COLUMN worked_regular_minutes INT NOT NULL DEFAULT 0;
ALTER TABLE payroll_record ADD COLUMN paid_regular_minutes INT NOT NULL DEFAULT 0;
ALTER TABLE payroll_record ADD COLUMN overtime_minutes INT NOT NULL DEFAULT 0;
ALTER TABLE payroll_record ADD COLUMN overtime_pay DECIMAL(15, 0) NOT NULL DEFAULT 0;

UPDATE payroll_record
SET standard_working_minutes = standard_working_days * 480,
    worked_regular_minutes = worked_days * 480,
    paid_regular_minutes = paid_days * 480,
    overtime_minutes = 0,
    overtime_pay = 0;
