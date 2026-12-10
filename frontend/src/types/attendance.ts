import type { Role } from './auth';
import type { EmployeeStatus } from './employee';

export type AttendanceStatus =
  | 'PRESENT'
  | 'LATE'
  | 'EARLY_LEAVE'
  | 'LATE_AND_EARLY'
  | 'WEEKEND_WORK'
  | 'HOLIDAY_WORK'
  | 'ON_LEAVE';

export type AttendanceDayState =
  | AttendanceStatus
  | 'HOLIDAY'
  | 'WEEKEND_OFF'
  | 'PENDING'
  | 'ABSENT'
  | 'NOT_APPLICABLE';

export interface AttendanceRecord {
  id: number;
  employeeId: number;
  employeeCode: string;
  employeeName: string;
  departmentId: number;
  departmentName: string;
  workDate: string;
  checkInTime: string | null;
  checkOutTime: string | null;
  status: AttendanceStatus;
  lateMinutes: number;
  earlyLeaveMinutes: number;
  workMinutes: number;
  regularMinutes: number;
  overtimeMinutes: number;
  manualAdjusted: boolean;
  adjustedByEmployeeId: number | null;
  adjustedByName: string | null;
  note: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface AttendanceToday {
  workDate: string;
  weekend: boolean;
  holiday: boolean;
  holidayName: string | null;
  workStart: string;
  workEnd: string;
  graceMinutes: number;
  canCheckIn: boolean;
  canCheckOut: boolean;
  record: AttendanceRecord | null;
}

export interface AttendanceDayDetail {
  date: string;
  dayOfWeek: string;
  weekend: boolean;
  holiday: boolean;
  holidayName: string | null;
  dayState: AttendanceDayState;
  record: AttendanceRecord | null;
  personalNote: string | null;
}

export interface AttendanceMonthlySummary {
  standardWorkingDays: number;
  workedDays: number;
  presentOnTimeDays: number;
  lateDays: number;
  earlyLeaveDays: number;
  lateAndEarlyDays: number;
  weekendWorkDays: number;
  absentDays: number;
  onLeaveDays: number;
  holidayDays: number;
  totalLateMinutes: number;
  totalEarlyLeaveMinutes: number;
  totalWorkMinutes: number;
  totalRegularMinutes: number;
  totalOvertimeMinutes: number;
}

export interface EmployeeMonthlyAttendance {
  employeeId: number;
  employeeCode: string;
  fullName: string;
  departmentId: number;
  departmentName: string;
  positionName: string;
  hireDate: string;
  employeeStatus: EmployeeStatus;
  employeeRole: Role | null;
  year: number;
  month: number;
  summary: AttendanceMonthlySummary;
  days: AttendanceDayDetail[];
}

export interface EmployeeAttendanceOverview {
  employeeId: number;
  employeeCode: string;
  fullName: string;
  departmentId: number;
  departmentName: string;
  positionName: string;
  hireDate: string;
  employeeStatus: EmployeeStatus;
  employeeRole: Role | null;
  year: number;
  month: number;
  summary: AttendanceMonthlySummary;
}

export interface AttendanceManualRequest {
  employeeId: number;
  workDate: string;
  checkInTime: string | null;
  checkOutTime: string | null;
  status?: AttendanceStatus;
  note: string | null;
}

export interface AttendanceCalendarNoteResponse {
  workDate: string;
  note: string | null;
  updatedAt: string | null;
}
