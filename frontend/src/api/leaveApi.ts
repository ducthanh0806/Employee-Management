import { requestJson } from './employeeApi';
import type { PageResponse } from '../types/employee';
import type {
  LeaveBulkApprovePayload,
  LeaveBulkApproveResponse,
  LeaveCreatePayload,
  LeaveRequestItem,
  LeaveReviewPayload,
  LeaveStatus,
  LeaveType,
  MyLeaveResponse,
} from '../types/leave';

export interface MyLeaveQueryParams {
  status?: LeaveStatus;
  leaveType?: LeaveType;
  page?: number;
  size?: number;
  sort?: string;
}

export interface LeaveSearchParams {
  departmentId?: number;
  status?: LeaveStatus;
  leaveType?: LeaveType;
  keyword?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export async function createLeaveRequest(
  payload: LeaveCreatePayload,
): Promise<LeaveRequestItem> {
  return requestJson<LeaveRequestItem>('/leave', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function fetchMyLeaves(
  params: MyLeaveQueryParams = {},
): Promise<MyLeaveResponse> {
  const query = new URLSearchParams({
    page: String(params.page ?? 0),
    size: String(params.size ?? 10),
    sort: params.sort || 'createdAt,desc',
  });
  if (params.status) query.set('status', params.status);
  if (params.leaveType) query.set('leaveType', params.leaveType);

  return requestJson<MyLeaveResponse>(`/leave/me?${query.toString()}`);
}

export async function fetchLeavesForApproval(
  params: LeaveSearchParams = {},
): Promise<PageResponse<LeaveRequestItem>> {
  const query = new URLSearchParams({
    page: String(params.page ?? 0),
    size: String(params.size ?? 10),
    sort: params.sort || 'createdAt,desc',
  });
  if (params.departmentId) query.set('departmentId', String(params.departmentId));
  if (params.status) query.set('status', params.status);
  if (params.leaveType) query.set('leaveType', params.leaveType);
  if (params.keyword?.trim()) query.set('keyword', params.keyword.trim());

  return requestJson<PageResponse<LeaveRequestItem>>(`/leave?${query.toString()}`);
}

export async function approveLeaveRequest(
  id: number,
  payload?: LeaveReviewPayload,
): Promise<LeaveRequestItem> {
  return requestJson<LeaveRequestItem>(`/leave/${id}/approve`, {
    method: 'PUT',
    body: JSON.stringify({ reviewNote: payload?.reviewNote?.trim() || null }),
  });
}

export async function rejectLeaveRequest(
  id: number,
  payload?: LeaveReviewPayload,
): Promise<LeaveRequestItem> {
  return requestJson<LeaveRequestItem>(`/leave/${id}/reject`, {
    method: 'PUT',
    body: JSON.stringify({ reviewNote: payload?.reviewNote?.trim() || null }),
  });
}

export async function cancelLeaveRequest(id: number): Promise<LeaveRequestItem> {
  return requestJson<LeaveRequestItem>(`/leave/${id}/cancel`, {
    method: 'PUT',
  });
}

export async function bulkApproveLeaveRequests(
  payload: LeaveBulkApprovePayload,
): Promise<LeaveBulkApproveResponse> {
  return requestJson<LeaveBulkApproveResponse>('/leave/bulk-approve', {
    method: 'PUT',
    body: JSON.stringify({
      ids: payload.ids,
      reviewNote: payload.reviewNote?.trim() || null,
    }),
  });
}
