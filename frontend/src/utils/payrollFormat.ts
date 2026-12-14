export interface PayrollLeaveSummaryInput {
  holidayDays: number;
  paidLeaveMinutes: number;
  unpaidLeaveDays: number;
}

export interface PayrollLeavePart {
  key: 'holidays' | 'paidLeave' | 'unpaidLeave';
  value: number;
}

/**
 * Returns only non-zero leave/holiday entries so zero-valued metadata does not clutter payroll rows.
 */
export function getNonZeroPayrollLeaveParts(input: PayrollLeaveSummaryInput): PayrollLeavePart[] {
  const parts: PayrollLeavePart[] = [];
  if (input.holidayDays > 0) {
    parts.push({ key: 'holidays', value: input.holidayDays });
  }
  if (input.paidLeaveMinutes > 0) {
    parts.push({ key: 'paidLeave', value: input.paidLeaveMinutes });
  }
  if (input.unpaidLeaveDays > 0) {
    parts.push({ key: 'unpaidLeave', value: input.unpaidLeaveDays });
  }
  return parts;
}

export function hasNonZeroPayrollLeave(input: PayrollLeaveSummaryInput): boolean {
  return getNonZeroPayrollLeaveParts(input).length > 0;
}

export interface PayrollAllowanceSummaryInput {
  allowance: number;
  bonus: number;
  deduction: number;
}

export interface PayrollAllowancePart {
  key: 'allowance' | 'bonus' | 'deduction';
  value: number;
}

/**
 * Returns only non-zero allowance, bonus, and deduction entries for compact payroll cells.
 */
export function getNonZeroPayrollAllowanceParts(
  input: PayrollAllowanceSummaryInput,
): PayrollAllowancePart[] {
  const parts: PayrollAllowancePart[] = [];
  if (input.allowance !== 0) {
    parts.push({ key: 'allowance', value: input.allowance });
  }
  if (input.bonus !== 0) {
    parts.push({ key: 'bonus', value: input.bonus });
  }
  if (input.deduction !== 0) {
    parts.push({ key: 'deduction', value: input.deduction });
  }
  return parts;
}
