-- Idempotent PostgreSQL seed script: adds 100 employees (NV001..NV100)
-- and consistent relational data across department, position, employee, app_user,
-- holiday, attendance_record, attendance_personal_note, leave_request,
-- payroll_record, and app_notification.
-- Default password for each seeded user (NV001..NV100): same as employee_code (e.g. NV001 / NV001)

CREATE EXTENSION IF NOT EXISTS pgcrypto;

BEGIN;

-- 1. Ensure departments & positions exist
INSERT INTO department (code, name, description)
VALUES
    ('MKT', 'Marketing', 'Phòng Truyền thông và Tiếp thị'),
    ('OPS', 'Vận hành', 'Phòng Vận hành và Hỗ trợ Khách hàng')
ON CONFLICT (code) DO NOTHING;

INSERT INTO position (code, name, description)
VALUES
    ('MKT_SPEC', 'Chuyên viên Marketing', 'Phụ trách chiến dịch và nội dung'),
    ('SALES_EXEC', 'Nhân viên Kinh doanh', 'Phụ trách tư vấn và phát triển khách hàng'),
    ('OPS_SPEC', 'Chuyên viên Vận hành', 'Phụ trách điều phối vận hành')
ON CONFLICT (code) DO NOTHING;

-- 2. Insert 2026 holidays
INSERT INTO holiday (holiday_date, name)
VALUES
    (DATE '2026-01-01', 'Tết Dương lịch'),
    (DATE '2026-04-30', 'Ngày Giải phóng miền Nam'),
    (DATE '2026-05-01', 'Ngày Quốc tế Lao động'),
    (DATE '2026-09-02', 'Ngày Quốc khánh')
ON CONFLICT (holiday_date) DO NOTHING;

-- 3. Insert 100 employees (NV001..NV100)
-- Distribution across 6 departments:
--   1..12   HR    (12: NV001 is MGR, NV012 is RESIGNED)
--   13..26  FIN   (14: NV013 is MGR, NV026 is RESIGNED)
--   27..46  SALES (20: NV027 is MGR, NV044..NV046 are RESIGNED)
--   47..58  MKT   (12: NV047 is MGR, NV058 is RESIGNED)
--   59..70  OPS   (12: NV059 is MGR, NV070 is RESIGNED)
--   71..100 IT    (30: NV098..NV100 are RESIGNED; IT already has MGR001)
-- Total: 90 ACTIVE + 10 RESIGNED = 100 employees
WITH gen AS (
    SELECT
        i,
        'NV' || LPAD(i::text, 3, '0') AS emp_code,
        (ARRAY[
            'Nguyễn', 'Trần', 'Lê', 'Phạm', 'Hoàng',
            'Huỳnh', 'Phan', 'Vũ', 'Võ', 'Đặng',
            'Bùi', 'Đỗ', 'Hồ', 'Ngô', 'Dương'
        ])[1 + ((i * 7 + 3) % 15)] AS last_name,
        CASE
            WHEN i % 2 = 1 THEN (ARRAY['Văn', 'Minh', 'Quốc', 'Hữu', 'Đức', 'Gia', 'Tuấn', 'Anh'])[1 + ((i * 3) % 8)]
            ELSE (ARRAY['Thị', 'Ngọc', 'Thu', 'Thanh', 'Phương', 'Minh', 'Khánh', 'Hồng'])[1 + ((i * 5) % 8)]
        END AS mid_name,
        CASE
            WHEN i % 2 = 1 THEN (ARRAY['An', 'Bình', 'Cường', 'Dũng', 'Hùng', 'Khải', 'Long', 'Nam', 'Phong', 'Quân', 'Sơn', 'Thành', 'Trung', 'Tuấn', 'Việt'])[1 + ((i * 11) % 15)]
            ELSE (ARRAY['Anh', 'Chi', 'Dung', 'Hà', 'Hương', 'Lan', 'Linh', 'Mai', 'Nga', 'Ngân', 'Nhung', 'Oanh', 'Phương', 'Thảo', 'Trang'])[1 + ((i * 13) % 15)]
        END AS first_name,
        CASE
            WHEN i % 25 = 0 THEN 'OTHER'
            WHEN i % 2 = 1 THEN 'MALE'
            ELSE 'FEMALE'
        END AS gender,
        DATE '1986-01-15' + ((i * 173) % 5800) AS dob,
        '0901' || LPAD(i::text, 6, '0') AS phone,
        'nv' || LPAD(i::text, 3, '0') || '@company.com' AS email,
        (ARRAY[
            'Quận 1, TP. Hồ Chí Minh',
            'Quận 3, TP. Hồ Chí Minh',
            'TP. Thủ Đức, TP. Hồ Chí Minh',
            'Quận Cầu Giấy, Hà Nội',
            'Quận Đống Đa, Hà Nội',
            'Quận Hải Châu, Đà Nẵng',
            'Quận Ninh Kiều, Cần Thơ'
        ])[1 + (i % 7)] AS address,
        CASE
            WHEN i <= 12 THEN 'HR'
            WHEN i <= 26 THEN 'FIN'
            WHEN i <= 46 THEN 'SALES'
            WHEN i <= 58 THEN 'MKT'
            WHEN i <= 70 THEN 'OPS'
            ELSE 'IT'
        END AS dept_code,
        CASE
            WHEN i IN (1, 13, 27, 47, 59) THEN 'MGR'
            WHEN i <= 12 THEN 'HR_SPEC'
            WHEN i <= 26 THEN 'ACC'
            WHEN i <= 46 THEN 'SALES_EXEC'
            WHEN i <= 58 THEN 'MKT_SPEC'
            WHEN i <= 70 THEN 'OPS_SPEC'
            WHEN i % 3 = 0 THEN 'QA'
            ELSE 'DEV'
        END AS pos_code,
        DATE '2022-01-10' + ((i * 47) % 1680) AS hire_date,
        CASE
            WHEN i IN (12, 26, 44, 45, 46, 58, 70, 98, 99, 100) THEN 'RESIGNED'
            ELSE 'ACTIVE'
        END AS emp_status,
        CASE
            WHEN i IN (12, 26, 44, 45, 46, 58, 70, 98, 99, 100)
                THEN GREATEST(
                    DATE '2022-01-10' + ((i * 47) % 1680) + 60,
                    DATE '2026-03-15' + ((i * 19) % 245)
                )
            ELSE NULL
        END AS resigned_date,
        CASE
            WHEN i IN (1, 13, 27, 47, 59) THEN (32000000 + (i % 4) * 1500000)::numeric(15,0)
            WHEN i >= 71 THEN (20000000 + (i % 10) * 1500000)::numeric(15,0)
            ELSE (13000000 + (i % 9) * 1200000)::numeric(15,0)
        END AS base_salary,
        (ARRAY[
            'preset:blue', 'preset:emerald', 'preset:violet',
            'preset:amber', 'preset:rose', 'preset:teal'
        ])[1 + (i % 6)] AS avatar
    FROM generate_series(1, 100) AS s(i)
)
INSERT INTO employee (
    employee_code, full_name, date_of_birth, gender, phone, email, address,
    department_id, position_id, hire_date, resigned_date, status, base_salary, avatar
)
SELECT
    g.emp_code,
    g.last_name || ' ' || g.mid_name || ' ' || g.first_name,
    g.dob,
    g.gender,
    g.phone,
    g.email,
    g.address,
    d.id,
    p.id,
    g.hire_date,
    CASE WHEN g.resigned_date IS NOT NULL THEN LEAST(g.resigned_date, DATE '2026-11-28') END,
    g.emp_status,
    g.base_salary,
    g.avatar
FROM gen g
JOIN department d ON d.code = g.dept_code
JOIN position p ON p.code = g.pos_code
ON CONFLICT (employee_code) DO NOTHING;

-- 4. Insert app_user accounts for NV001..NV100 (password = employee_code)
INSERT INTO app_user (username, password_hash, role, employee_id, display_name, enabled)
SELECT
    e.employee_code,
    crypt(e.employee_code, gen_salt('bf', 10)),
    CASE WHEN p.code = 'MGR' THEN 'MANAGER' ELSE 'EMPLOYEE' END,
    e.id,
    e.full_name,
    (e.status = 'ACTIVE')
FROM employee e
JOIN position p ON p.id = e.position_id
WHERE e.employee_code ~ '^NV[0-9]{3}$'
ON CONFLICT (username) DO NOTHING;

-- 5. Insert attendance_record for Nov 2026 & Dec 1..7, 2026 (weekdays + weekend work)
WITH admin_user AS (
    SELECT id AS admin_id FROM app_user WHERE username = 'ADMIN001' LIMIT 1
),
seeded_active AS (
    SELECT id AS emp_id, employee_code, hire_date,
           SUBSTRING(employee_code FROM 3)::int AS emp_num
    FROM employee
    WHERE employee_code ~ '^NV[0-9]{3}$' AND status = 'ACTIVE'
),
workdays AS (
    SELECT d::date AS work_date,
           EXTRACT(ISODOW FROM d)::int AS dow,
           EXTRACT(DAY FROM d)::int AS dom
    FROM generate_series(DATE '2026-11-01', DATE '2026-12-07', INTERVAL '1 day') AS d
    LEFT JOIN holiday h ON h.holiday_date = d::date
    WHERE h.id IS NULL
      AND (
          EXTRACT(ISODOW FROM d) BETWEEN 1 AND 5
          OR d::date IN (DATE '2026-11-14', DATE '2026-11-28')
      )
),
plan AS (
    SELECT
        e.emp_id,
        e.emp_num,
        w.work_date,
        w.dow,
        w.dom,
        ((e.emp_num * 13 + w.dom * 7 + EXTRACT(MONTH FROM w.work_date)::int * 3) % 20) AS bucket
    FROM seeded_active e
    JOIN workdays w ON w.work_date >= e.hire_date
)
INSERT INTO attendance_record (
    employee_id, work_date, check_in_time, check_out_time, status,
    late_minutes, early_leave_minutes, work_minutes, regular_minutes, overtime_minutes,
    manual_adjusted, adjusted_by_user_id, note
)
SELECT
    p.emp_id,
    p.work_date,
    CASE
        WHEN p.dow IN (6, 7) THEN TIME '09:00:00'
        WHEN p.bucket IN (15, 16) THEN TIME '08:55:00'
        WHEN p.bucket = 18 THEN TIME '09:05:00'
        ELSE TIME '08:25:00'
    END AS check_in_time,
    CASE
        WHEN p.dow IN (6, 7) THEN TIME '14:00:00'
        WHEN p.work_date = DATE '2026-12-07' AND (p.emp_num % 5 = 0) THEN NULL
        WHEN p.bucket = 17 THEN TIME '16:45:00'
        WHEN p.bucket = 18 THEN TIME '16:50:00'
        WHEN p.bucket IN (0, 1, 2) THEN TIME '18:30:00'
        ELSE TIME '17:35:00'
    END AS check_out_time,
    CASE
        WHEN p.dow IN (6, 7) THEN 'WEEKEND_WORK'
        WHEN p.bucket IN (15, 16) THEN 'LATE'
        WHEN p.bucket = 17 THEN 'EARLY_LEAVE'
        WHEN p.bucket = 18 THEN 'LATE_AND_EARLY'
        ELSE 'PRESENT'
    END AS status,
    CASE
        WHEN p.dow IN (6, 7) THEN 0
        WHEN p.bucket IN (15, 16) THEN 25
        WHEN p.bucket = 18 THEN 35
        ELSE 0
    END AS late_minutes,
    CASE
        WHEN p.dow IN (6, 7) THEN 0
        WHEN p.work_date = DATE '2026-12-07' AND (p.emp_num % 5 = 0) THEN 0
        WHEN p.bucket = 17 THEN 45
        WHEN p.bucket = 18 THEN 40
        ELSE 0
    END AS early_leave_minutes,
    CASE
        WHEN p.dow IN (6, 7) THEN 240
        WHEN p.work_date = DATE '2026-12-07' AND (p.emp_num % 5 = 0) THEN 0
        WHEN p.bucket IN (15, 16) THEN 455
        WHEN p.bucket = 17 THEN 435
        WHEN p.bucket = 18 THEN 405
        WHEN p.bucket IN (0, 1, 2) THEN 540
        ELSE 480
    END AS work_minutes,
    CASE
        WHEN p.dow IN (6, 7) THEN 0
        WHEN p.work_date = DATE '2026-12-07' AND (p.emp_num % 5 = 0) THEN 0
        WHEN p.bucket IN (15, 16) THEN 455
        WHEN p.bucket = 17 THEN 435
        WHEN p.bucket = 18 THEN 405
        ELSE 480
    END AS regular_minutes,
    CASE
        WHEN p.dow IN (6, 7) THEN 240
        WHEN p.work_date = DATE '2026-12-07' AND (p.emp_num % 5 = 0) THEN 0
        WHEN p.bucket IN (0, 1, 2) THEN 60
        ELSE 0
    END AS overtime_minutes,
    (p.dow <= 5 AND p.bucket = 16 AND p.dom IN (10, 20)) AS manual_adjusted,
    CASE
        WHEN p.dow <= 5 AND p.bucket = 16 AND p.dom IN (10, 20)
            THEN (SELECT admin_id FROM admin_user)
        ELSE NULL
    END AS adjusted_by_user_id,
    CASE
        WHEN p.dow IN (6, 7) THEN 'Hỗ trợ triển khai cuối tuần'
        WHEN p.bucket = 16 AND p.dom IN (10, 20) THEN 'Quản lý xác nhận điều chỉnh giờ vào'
        WHEN p.bucket IN (0, 1, 2) THEN 'Tăng ca hoàn thành sprint'
        ELSE NULL
    END AS note
FROM plan p
WHERE (
    (p.dow <= 5 AND p.bucket <> 19)
    OR (p.dow IN (6, 7) AND p.emp_num % 6 = 0)
)
ON CONFLICT (employee_id, work_date) DO NOTHING;

-- 6. Insert leave_request records across all 6 types & statuses (Nov & Dec 2026)
WITH admin_user AS (
    SELECT id AS admin_id FROM app_user WHERE username = 'ADMIN001' LIMIT 1
),
seeded_targets AS (
    SELECT
        e.id AS emp_id,
        SUBSTRING(e.employee_code FROM 3)::int AS emp_num,
        e.full_name
    FROM employee e
    WHERE e.employee_code ~ '^NV[0-9]{3}$'
      AND e.status = 'ACTIVE'
      AND e.hire_date <= DATE '2026-10-01'
)
-- 6a. Approved ANNUAL / SICK / UNPAID leaves in Nov 2026 (15 requests)
INSERT INTO leave_request (
    employee_id, leave_type, duration_type, start_date, end_date,
    start_time, end_time, days, leave_minutes, reason, status,
    reviewer_user_id, review_note
)
SELECT
    t.emp_id,
    CASE (t.emp_num % 3)
        WHEN 0 THEN 'ANNUAL'
        WHEN 1 THEN 'SICK'
        ELSE 'UNPAID'
    END,
    'FULL_DAY',
    DATE '2026-11-11' + (t.emp_num % 2),
    DATE '2026-11-11' + (t.emp_num % 2),
    NULL,
    NULL,
    1,
    480,
    CASE (t.emp_num % 3)
        WHEN 0 THEN 'Nghỉ phép năm giải quyết việc gia đình'
        WHEN 1 THEN 'Nghỉ ốm theo chỉ định bác sĩ'
        ELSE 'Xin nghỉ việc riêng không hưởng lương'
    END,
    'APPROVED',
    (SELECT admin_id FROM admin_user),
    'Đã duyệt'
FROM seeded_targets t
WHERE t.emp_num IN (4, 8, 14, 18, 22, 30, 34, 38, 48, 52, 62, 66, 74, 78, 82)
  AND NOT EXISTS (
      SELECT 1 FROM leave_request lr
      WHERE lr.employee_id = t.emp_id
        AND lr.start_date = DATE '2026-11-11' + (t.emp_num % 2)
  );

-- Synchronize attendance_record to ON_LEAVE for approved Nov full-day leaves
UPDATE attendance_record ar
SET
    check_in_time = NULL,
    check_out_time = NULL,
    status = 'ON_LEAVE',
    late_minutes = 0,
    early_leave_minutes = 0,
    work_minutes = 0,
    regular_minutes = 0,
    overtime_minutes = 0,
    note = 'Nghỉ phép đã duyệt'
FROM leave_request lr
WHERE ar.employee_id = lr.employee_id
  AND lr.status = 'APPROVED'
  AND lr.duration_type = 'FULL_DAY'
  AND ar.work_date BETWEEN lr.start_date AND lr.end_date;

-- 6b. Approved HOURLY leaves (LATE_ARRIVAL, EARLY_DEPARTURE, EMERGENCY) in Dec 2026 (10 requests)
WITH admin_user AS (
    SELECT id AS admin_id FROM app_user WHERE username = 'ADMIN001' LIMIT 1
),
seeded_targets AS (
    SELECT e.id AS emp_id, SUBSTRING(e.employee_code FROM 3)::int AS emp_num
    FROM employee e
    WHERE e.employee_code ~ '^NV[0-9]{3}$'
      AND e.status = 'ACTIVE'
      AND e.hire_date <= DATE '2026-10-01'
)
INSERT INTO leave_request (
    employee_id, leave_type, duration_type, start_date, end_date,
    start_time, end_time, days, leave_minutes, reason, status,
    reviewer_user_id, review_note
)
SELECT
    t.emp_id,
    CASE (t.emp_num % 3)
        WHEN 0 THEN 'LATE_ARRIVAL'
        WHEN 1 THEN 'EARLY_DEPARTURE'
        ELSE 'EMERGENCY'
    END,
    'HOURLY',
    DATE '2026-12-03',
    DATE '2026-12-03',
    CASE (t.emp_num % 3)
        WHEN 0 THEN TIME '08:30:00'
        WHEN 1 THEN TIME '16:00:00'
        ELSE TIME '14:00:00'
    END,
    CASE (t.emp_num % 3)
        WHEN 0 THEN TIME '10:00:00'
        WHEN 1 THEN TIME '17:30:00'
        ELSE TIME '16:00:00'
    END,
    0,
    CASE (t.emp_num % 3)
        WHEN 0 THEN 90
        WHEN 1 THEN 90
        ELSE 120
    END,
    CASE (t.emp_num % 3)
        WHEN 0 THEN 'Xin đi muộn làm thủ tục hành chính buổi sáng'
        WHEN 1 THEN 'Xin về sớm đưa người thân đi khám'
        ELSE 'Việc khẩn cấp gia đình cần xử lý trong giờ'
    END,
    'APPROVED',
    (SELECT admin_id FROM admin_user),
    'Đã duyệt'
FROM seeded_targets t
WHERE t.emp_num IN (5, 9, 15, 19, 28, 35, 50, 61, 72, 76)
  AND NOT EXISTS (
      SELECT 1 FROM leave_request lr
      WHERE lr.employee_id = t.emp_id AND lr.start_date = DATE '2026-12-03'
  );

-- 6c. Pending & Rejected requests for Dec 10..22, 2026 (20 requests: 15 PENDING, 5 REJECTED)
WITH admin_user AS (
    SELECT id AS admin_id FROM app_user WHERE username = 'ADMIN001' LIMIT 1
),
seeded_targets AS (
    SELECT e.id AS emp_id, SUBSTRING(e.employee_code FROM 3)::int AS emp_num
    FROM employee e
    WHERE e.employee_code ~ '^NV[0-9]{3}$'
      AND e.status = 'ACTIVE'
      AND e.hire_date <= DATE '2026-10-01'
)
INSERT INTO leave_request (
    employee_id, leave_type, duration_type, start_date, end_date,
    start_time, end_time, days, leave_minutes, reason, status,
    reviewer_user_id, review_note
)
SELECT
    t.emp_id,
    CASE
        WHEN t.emp_num % 4 = 0 THEN 'EMERGENCY'
        WHEN t.emp_num % 4 = 1 THEN 'ANNUAL'
        WHEN t.emp_num % 4 = 2 THEN 'SICK'
        ELSE 'LATE_ARRIVAL'
    END,
    CASE WHEN t.emp_num % 4 IN (0, 3) THEN 'HOURLY' ELSE 'FULL_DAY' END,
    DATE '2026-12-10' + (t.emp_num % 6),
    DATE '2026-12-10' + (t.emp_num % 6),
    CASE
        WHEN t.emp_num % 4 = 0 THEN TIME '10:00:00'
        WHEN t.emp_num % 4 = 3 THEN TIME '08:30:00'
        ELSE NULL
    END,
    CASE
        WHEN t.emp_num % 4 = 0 THEN TIME '11:30:00'
        WHEN t.emp_num % 4 = 3 THEN TIME '10:00:00'
        ELSE NULL
    END,
    CASE WHEN t.emp_num % 4 IN (0, 3) THEN 0 ELSE 1 END,
    CASE WHEN t.emp_num % 4 IN (0, 3) THEN 90 ELSE 480 END,
    'Đơn đăng ký nghỉ phép tháng 12/2026',
    CASE WHEN t.emp_num IN (21, 39, 55, 68, 86) THEN 'REJECTED' ELSE 'PENDING' END,
    CASE WHEN t.emp_num IN (21, 39, 55, 68, 86) THEN (SELECT admin_id FROM admin_user) ELSE NULL END,
    CASE WHEN t.emp_num IN (21, 39, 55, 68, 86) THEN 'Trùng lịch dự án ưu tiên' ELSE NULL END
FROM seeded_targets t
WHERE t.emp_num IN (
    3, 7, 11, 16, 21, 24, 29, 33, 39, 41,
    49, 53, 55, 60, 64, 68, 73, 79, 83, 86
)
  AND NOT EXISTS (
      SELECT 1 FROM leave_request lr
      WHERE lr.employee_id = t.emp_id
        AND lr.start_date = DATE '2026-12-10' + (t.emp_num % 6)
  );

-- 7. Insert personal calendar notes for Dec 1..7, 2026
INSERT INTO attendance_personal_note (employee_id, work_date, note)
SELECT
    e.id,
    DATE '2026-12-01' + (SUBSTRING(e.employee_code FROM 3)::int % 5),
    (ARRAY[
        'Làm việc từ xa (WFH) hoàn thiện tài liệu kỹ thuật',
        'Đi gặp khách hàng ký hợp đồng tại Quận 1',
        'Hỗ trợ đào tạo nhân sự mới buổi chiều',
        'Tham gia họp tổng kết dự án quý IV',
        'Quên mang thẻ từ, đã xác nhận với bảo vệ'
    ])[1 + (SUBSTRING(e.employee_code FROM 3)::int % 5)]
FROM employee e
WHERE e.employee_code ~ '^NV[0-9]{3}$'
  AND e.status = 'ACTIVE'
  AND SUBSTRING(e.employee_code FROM 3)::int <= 25
ON CONFLICT (employee_id, work_date) DO NOTHING;

-- 8. Insert payroll_record for 2026-11 (FINALIZED) & 2026-12 (DRAFT)
WITH admin_user AS (
    SELECT id AS admin_id FROM app_user WHERE username = 'ADMIN001' LIMIT 1
),
nov_stats AS (
    SELECT
        e.id AS emp_id,
        e.base_salary,
        SUBSTRING(e.employee_code FROM 3)::int AS emp_num,
        COUNT(*) FILTER (
            WHERE ar.status IN ('PRESENT', 'LATE', 'EARLY_LEAVE', 'LATE_AND_EARLY')
        )::int AS worked_days,
        COUNT(*) FILTER (WHERE ar.status = 'WEEKEND_WORK')::int AS weekend_work_days,
        COALESCE(SUM(ar.regular_minutes), 0)::int AS worked_regular_minutes,
        COALESCE(SUM(ar.overtime_minutes), 0)::int AS overtime_minutes,
        COALESCE((
            SELECT COUNT(*) * 480
            FROM leave_request lr
            WHERE lr.employee_id = e.id
              AND lr.status = 'APPROVED'
              AND lr.leave_type IN ('ANNUAL', 'SICK', 'EMERGENCY')
              AND lr.duration_type = 'FULL_DAY'
              AND lr.start_date BETWEEN DATE '2026-11-01' AND DATE '2026-11-30'
        ), 0)::int AS paid_leave_minutes,
        COALESCE((
            SELECT COUNT(*)
            FROM leave_request lr
            WHERE lr.employee_id = e.id
              AND lr.status = 'APPROVED'
              AND lr.leave_type = 'UNPAID'
              AND lr.duration_type = 'FULL_DAY'
              AND lr.start_date BETWEEN DATE '2026-11-01' AND DATE '2026-11-30'
        ), 0)::int AS unpaid_leave_days
    FROM employee e
    LEFT JOIN attendance_record ar
        ON ar.employee_id = e.id
       AND ar.work_date BETWEEN DATE '2026-11-01' AND DATE '2026-11-30'
    WHERE e.employee_code ~ '^NV[0-9]{3}$'
      AND e.hire_date <= DATE '2026-11-30'
      AND (e.resigned_date IS NULL OR e.resigned_date >= DATE '2026-11-01')
    GROUP BY e.id, e.base_salary, e.employee_code
),
nov_calc AS (
    SELECT
        s.*,
        21 AS standard_working_days,
        10080 AS standard_working_minutes,
        LEAST(10080, s.worked_regular_minutes + s.paid_leave_minutes) AS paid_regular_minutes,
        ROUND(s.base_salary * LEAST(10080, s.worked_regular_minutes + s.paid_leave_minutes) / 10080.0)::numeric(15,0) AS gross_pay,
        ROUND((s.base_salary / 10080.0) * s.overtime_minutes * 1.5)::numeric(15,0) AS overtime_pay,
        (CASE WHEN s.emp_num % 2 = 0 THEN 1000000 ELSE 800000 END)::numeric(15,0) AS allowance,
        (CASE WHEN s.emp_num % 5 = 0 THEN 1500000 ELSE 0 END)::numeric(15,0) AS bonus,
        (CASE WHEN s.emp_num % 7 = 0 THEN 200000 ELSE 0 END)::numeric(15,0) AS deduction
    FROM nov_stats s
)
INSERT INTO payroll_record (
    employee_id, pay_year, pay_month, base_salary,
    standard_working_days, paid_days, worked_days, paid_leave_days, holiday_days,
    unpaid_leave_days, weekend_work_days,
    allowance, bonus, deduction, gross_pay, net_pay,
    status, finalized_by_user_id, finalized_at,
    standard_working_minutes, worked_regular_minutes, paid_regular_minutes,
    overtime_minutes, overtime_pay, paid_leave_minutes, unpaid_leave_minutes
)
SELECT
    c.emp_id, 2026, 11, c.base_salary,
    c.standard_working_days,
    ROUND(c.paid_regular_minutes / 480.0)::int,
    c.worked_days,
    (c.paid_leave_minutes / 480)::int,
    0,
    c.unpaid_leave_days,
    c.weekend_work_days,
    c.allowance,
    c.bonus,
    c.deduction,
    c.gross_pay,
    GREATEST(0, c.gross_pay + c.overtime_pay + c.allowance + c.bonus - c.deduction),
    'FINALIZED',
    (SELECT admin_id FROM admin_user),
    TIMESTAMP '2026-12-02 09:00:00',
    c.standard_working_minutes,
    c.worked_regular_minutes,
    c.paid_regular_minutes,
    c.overtime_minutes,
    c.overtime_pay,
    c.paid_leave_minutes,
    c.unpaid_leave_days * 480
FROM nov_calc c
ON CONFLICT (employee_id, pay_year, pay_month) DO NOTHING;

-- 8b. Draft payroll for 2026-12 (active seeded employees)
WITH dec_stats AS (
    SELECT
        e.id AS emp_id,
        e.base_salary,
        SUBSTRING(e.employee_code FROM 3)::int AS emp_num,
        COUNT(*) FILTER (
            WHERE ar.status IN ('PRESENT', 'LATE', 'EARLY_LEAVE', 'LATE_AND_EARLY')
        )::int AS worked_days,
        COALESCE(SUM(ar.regular_minutes), 0)::int AS worked_regular_minutes,
        COALESCE(SUM(ar.overtime_minutes), 0)::int AS overtime_minutes
    FROM employee e
    LEFT JOIN attendance_record ar
        ON ar.employee_id = e.id
       AND ar.work_date BETWEEN DATE '2026-12-01' AND DATE '2026-12-31'
    WHERE e.employee_code ~ '^NV[0-9]{3}$'
      AND e.status = 'ACTIVE'
    GROUP BY e.id, e.base_salary, e.employee_code
),
dec_calc AS (
    SELECT
        s.*,
        23 AS standard_working_days,
        11040 AS standard_working_minutes,
        ROUND(s.base_salary * s.worked_regular_minutes / 11040.0)::numeric(15,0) AS gross_pay,
        ROUND((s.base_salary / 11040.0) * s.overtime_minutes * 1.5)::numeric(15,0) AS overtime_pay,
        (CASE WHEN s.emp_num % 2 = 0 THEN 1000000 ELSE 800000 END)::numeric(15,0) AS allowance
    FROM dec_stats s
)
INSERT INTO payroll_record (
    employee_id, pay_year, pay_month, base_salary,
    standard_working_days, paid_days, worked_days, paid_leave_days, holiday_days,
    unpaid_leave_days, weekend_work_days,
    allowance, bonus, deduction, gross_pay, net_pay, status,
    standard_working_minutes, worked_regular_minutes, paid_regular_minutes,
    overtime_minutes, overtime_pay, paid_leave_minutes, unpaid_leave_minutes
)
SELECT
    c.emp_id, 2026, 12, c.base_salary,
    c.standard_working_days,
    c.worked_days,
    c.worked_days,
    0, 0, 0, 0,
    c.allowance, 0, 0,
    c.gross_pay,
    c.gross_pay + c.overtime_pay + c.allowance,
    'DRAFT',
    c.standard_working_minutes,
    c.worked_regular_minutes,
    c.worked_regular_minutes,
    c.overtime_minutes,
    c.overtime_pay,
    0, 0
FROM dec_calc c
ON CONFLICT (employee_id, pay_year, pay_month) DO NOTHING;

-- 9. Insert synchronized app_notification records
-- 9a. Finalized Nov 2026 payroll notifications for seeded users
INSERT INTO app_notification (
    recipient_user_id, type, title, message, link_url, dedup_key, is_read, created_at
)
SELECT
    u.id,
    'PAYROLL_FINALIZED',
    'Phiếu lương đã được duyệt',
    'Phiếu lương tháng 11/2026 đã được chốt. Thực nhận: ' || TO_CHAR(pr.net_pay, 'FM999,999,999,990') || ' ₫.',
    '/my-payroll?month=2026-11',
    'PAYROLL_FINALIZED:2026-11',
    FALSE,
    TIMESTAMP '2026-12-02 09:05:00'
FROM payroll_record pr
JOIN employee e ON e.id = pr.employee_id
JOIN app_user u ON u.employee_id = e.id
WHERE e.employee_code ~ '^NV[0-9]{3}$'
  AND pr.pay_year = 2026
  AND pr.pay_month = 11
  AND pr.status = 'FINALIZED'
  AND u.enabled = TRUE
  AND NOT EXISTS (
      SELECT 1 FROM app_notification n
      WHERE n.recipient_user_id = u.id AND n.dedup_key = 'PAYROLL_FINALIZED:2026-11'
  );

-- 9b. Leave approved notifications for approved seeded leave requests
INSERT INTO app_notification (
    recipient_user_id, type, title, message, link_url, dedup_key, is_read
)
SELECT
    u.id,
    'LEAVE_APPROVED',
    'Đơn nghỉ phép đã được duyệt',
    'Đơn nghỉ phép ngày ' || lr.start_date || ' của bạn đã được duyệt.',
    '/my-leave',
    'LEAVE_APPROVED:' || lr.id,
    FALSE
FROM leave_request lr
JOIN employee e ON e.id = lr.employee_id
JOIN app_user u ON u.employee_id = e.id
WHERE e.employee_code ~ '^NV[0-9]{3}$'
  AND lr.status = 'APPROVED'
  AND u.enabled = TRUE
  AND NOT EXISTS (
      SELECT 1 FROM app_notification n
      WHERE n.recipient_user_id = u.id AND n.dedup_key = 'LEAVE_APPROVED:' || lr.id
  );

-- 9c. Pending leave approval notifications for ADMIN001 and department managers
INSERT INTO app_notification (
    recipient_user_id, type, title, message, link_url, dedup_key, is_read
)
SELECT
    recipient.id,
    'LEAVE_REQUEST_PENDING',
    'Yêu cầu duyệt đơn nghỉ phép',
    e.full_name || ' (' || e.employee_code || ') đã gửi đơn nghỉ phép (' || lr.start_date || ').',
    '/leave-management',
    'LEAVE_PENDING:' || lr.id || ':' || recipient.id,
    FALSE
FROM leave_request lr
JOIN employee e ON e.id = lr.employee_id
JOIN app_user requester ON requester.employee_id = e.id
JOIN app_user recipient ON (
    recipient.enabled = TRUE
    AND recipient.id <> requester.id
    AND (
        recipient.role = 'ADMIN'
        OR (
            requester.role = 'EMPLOYEE'
            AND recipient.role = 'MANAGER'
            AND EXISTS (
                SELECT 1 FROM employee me
                WHERE me.id = recipient.employee_id
                  AND me.department_id = e.department_id
            )
        )
    )
)
WHERE e.employee_code ~ '^NV[0-9]{3}$'
  AND lr.status = 'PENDING'
  AND NOT EXISTS (
      SELECT 1 FROM app_notification n
      WHERE n.recipient_user_id = recipient.id
        AND n.dedup_key = 'LEAVE_PENDING:' || lr.id || ':' || recipient.id
  );

-- 9d. Calendar note notifications for seeded personal notes
INSERT INTO app_notification (
    recipient_user_id, type, title, message, link_url, dedup_key, is_read
)
SELECT
    u.id,
    'CALENDAR_NOTE',
    'Ghi chú lịch chấm công (' || apn.work_date || ')',
    apn.note,
    '/attendance?date=' || apn.work_date,
    'CALENDAR_NOTE:' || apn.work_date,
    FALSE
FROM attendance_personal_note apn
JOIN employee e ON e.id = apn.employee_id
JOIN app_user u ON u.employee_id = e.id
WHERE e.employee_code ~ '^NV[0-9]{3}$'
  AND u.enabled = TRUE
  AND NOT EXISTS (
      SELECT 1 FROM app_notification n
      WHERE n.recipient_user_id = u.id
        AND n.dedup_key = 'CALENDAR_NOTE:' || apn.work_date
  );

COMMIT;
