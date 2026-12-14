-- Count ACTIVE employees that erroneously have a non-null resigned_date
SELECT COUNT(*) AS affected_active_employees
FROM employee
WHERE status = 'ACTIVE'
  AND resigned_date IS NOT NULL;

-- Clear erroneous resigned_date for ACTIVE employees
UPDATE employee
SET resigned_date = NULL
WHERE status = 'ACTIVE'
  AND resigned_date IS NOT NULL;
