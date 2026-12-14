import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  formatDate,
  formatDateTime,
  formatMonthValue,
  formatMonthYear,
} from '../dateFormat.ts';
import {
  getNonZeroPayrollAllowanceParts,
  getNonZeroPayrollLeaveParts,
  hasNonZeroPayrollLeave,
} from '../payrollFormat.ts';

describe('dateFormat utilities', () => {
  it('formats ISO date as dd/MM/yyyy', () => {
    assert.equal(formatDate('2026-12-13'), '13/12/2026');
    assert.equal(formatDate('2026-01-05T08:30:00Z'), '05/01/2026');
  });

  it('returns em dash for null, undefined, or empty date', () => {
    assert.equal(formatDate(null), '—');
    assert.equal(formatDate(undefined), '—');
    assert.equal(formatDate(''), '—');
  });

  it('formats month and year as MM/yyyy', () => {
    assert.equal(formatMonthYear(2026, 12), '12/2026');
    assert.equal(formatMonthYear(2026, 3), '03/2026');
    assert.equal(formatMonthYear(2026, 13), '—');
  });

  it('formats YYYY-MM string as MM/yyyy', () => {
    assert.equal(formatMonthValue('2026-12'), '12/2026');
    assert.equal(formatMonthValue('2026-04'), '04/2026');
    assert.equal(formatMonthValue(null), '—');
  });

  it('formats ISO date-time as dd/MM/yyyy HH:mm', () => {
    assert.equal(formatDateTime('2026-12-10T09:15:30'), '10/12/2026 09:15');
    assert.equal(formatDateTime('2026-12-10 17:45:00'), '10/12/2026 17:45');
    assert.equal(formatDateTime(null), '—');
  });
});

describe('payrollFormat utilities', () => {
  it('returns empty list when holiday, paid leave, and unpaid leave are all zero', () => {
    const input = { holidayDays: 0, paidLeaveMinutes: 0, unpaidLeaveDays: 0 };
    assert.deepEqual(getNonZeroPayrollLeaveParts(input), []);
    assert.equal(hasNonZeroPayrollLeave(input), false);
  });

  it('includes only non-zero entries', () => {
    const input = { holidayDays: 1, paidLeaveMinutes: 0, unpaidLeaveDays: 2 };
    assert.deepEqual(getNonZeroPayrollLeaveParts(input), [
      { key: 'holidays', value: 1 },
      { key: 'unpaidLeave', value: 2 },
    ]);
    assert.equal(hasNonZeroPayrollLeave(input), true);
  });

  it('includes paidLeave when positive', () => {
    const input = { holidayDays: 0, paidLeaveMinutes: 480, unpaidLeaveDays: 0 };
    assert.deepEqual(getNonZeroPayrollLeaveParts(input), [
      { key: 'paidLeave', value: 480 },
    ]);
    assert.equal(hasNonZeroPayrollLeave(input), true);
  });

  it('returns empty allowance list when allowance, bonus, and deduction are all zero', () => {
    assert.deepEqual(
      getNonZeroPayrollAllowanceParts({ allowance: 0, bonus: 0, deduction: 0 }),
      [],
    );
  });

  it('includes only non-zero allowance, bonus, and deduction entries in order', () => {
    assert.deepEqual(
      getNonZeroPayrollAllowanceParts({ allowance: 1000000, bonus: 0, deduction: 250000 }),
      [
        { key: 'allowance', value: 1000000 },
        { key: 'deduction', value: 250000 },
      ],
    );
    assert.deepEqual(
      getNonZeroPayrollAllowanceParts({ allowance: 500000, bonus: 300000, deduction: 100000 }),
      [
        { key: 'allowance', value: 500000 },
        { key: 'bonus', value: 300000 },
        { key: 'deduction', value: 100000 },
      ],
    );
  });
});
