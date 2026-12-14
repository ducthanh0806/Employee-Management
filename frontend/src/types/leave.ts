import type { Role } from './auth';
import type { PageResponse } from './employee';

export type LeaveType =
  | 'ANNUAL'
  | 'SICK'
  | 'UNPAID'
  | 'LATE_ARRIVAL'
  | 'EARLY_DEPARTURE'
  | 'EMERGENCY';

export type LeaveDurationType = 'FULL_DAY' | 'HOURLY';

export type LeaveStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED';

export interface LeaveRequestItem {
  id: number;
  employeeId: number;
  employeeCode: string;
  employeeName: string;
  employeeRole: Role | null;
  departmentId: number;
  departmentName: string;
  leaveType: LeaveType;
  durationType: LeaveDurationType;
  startDate: string;
  endDate: string;
  startTime: string | null;
  endTime: string | null;
  days: number;
  leaveMinutes: number;
  reason: string;
  status: LeaveStatus;
  reviewerId: number | null;
  reviewerName: string | null;
  reviewNote: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface MyLeaveResponse {
  year: number;
  annualQuota: number;
  usedAnnualDays: number;
  pendingAnnualDays: number;
  remainingAnnualDays: number;
  availableAnnualDays: number;
  annualQuotaMinutes: number;
  usedAnnualMinutes: number;
  pendingAnnualMinutes: number;
  remainingAnnualMinutes: number;
  availableAnnualMinutes: number;
  requests: PageResponse<LeaveRequestItem>;
}

export interface LeaveCreatePayload {
  leaveType: LeaveType;
  durationType?: LeaveDurationType;
  startDate: string;
  endDate: string;
  startTime?: string | null;
  endTime?: string | null;
  reason: string;
}

export interface LeaveReviewPayload {
  reviewNote: string | null;
}

export interface LeaveBulkApprovePayload {
  ids: number[];
  reviewNote?: string | null;
}

export interface LeaveBulkApproveItemResult {
  id: number;
  success: boolean;
  message: string;
  item: LeaveRequestItem | null;
}

export interface LeaveBulkApproveResponse {
  total: number;
  succeeded: number;
  failed: number;
  results: LeaveBulkApproveItemResult[];
}
