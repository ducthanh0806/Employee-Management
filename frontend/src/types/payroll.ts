import type { EmployeeStatus } from './employee';

export type PayrollStatus = 'DRAFT' | 'FINALIZED';

export interface PayrollRecord {
  id: number;
  employeeId: number;
  employeeCode: string;
  employeeName: string;
  departmentId: number;
  departmentName: string;
  positionName: string;
  employeeStatus: EmployeeStatus;
  year: number;
  month: number;
  baseSalary: number;
  standardWorkingDays: number;
  paidDays: number;
  workedDays: number;
  paidLeaveDays: number;
  holidayDays: number;
  unpaidLeaveDays: number;
  weekendWorkDays: number;
  standardWorkingMinutes: number;
  workedRegularMinutes: number;
  paidRegularMinutes: number;
  paidLeaveMinutes: number;
  unpaidLeaveMinutes: number;
  overtimeMinutes: number;
  overtimePay: number;
  allowance: number;
  bonus: number;
  deduction: number;
  grossPay: number;
  netPay: number;
  status: PayrollStatus;
  finalizedById: number | null;
  finalizedByName: string | null;
  finalizedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface PayrollCalculateResponse {
  year: number;
  month: number;
  standardWorkingDays: number;
  calculatedCount: number;
  skippedFinalizedCount: number;
  records: PayrollRecord[];
}

export interface PayrollUpdateRequest {
  allowance: number;
  bonus: number;
  deduction: number;
}

export function formatVnd(amount: number | null | undefined): string {
  if (amount == null || Number.isNaN(amount)) {
    return '—';
  }
  return new Intl.NumberFormat('vi-VN', {
    style: 'currency',
    currency: 'VND',
    maximumFractionDigits: 0,
  }).format(amount);
}
