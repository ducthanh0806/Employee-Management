import { requestJson } from './employeeApi';
import type {
  AttendanceCalendarNoteResponse,
  AttendanceManualRequest,
  AttendanceRecord,
  AttendanceToday,
  EmployeeAttendanceOverview,
  EmployeeMonthlyAttendance,
} from '../types/attendance';
import type { EmployeeStatus, PageResponse } from '../types/employee';

export async function fetchTodayAttendance(): Promise<AttendanceToday> {
  return requestJson<AttendanceToday>('/attendance/today');
}

export async function checkInAttendance(note?: string): Promise<AttendanceRecord> {
  return requestJson<AttendanceRecord>('/attendance/check-in', {
    method: 'POST',
    body: JSON.stringify({ note: note?.trim() || null }),
  });
}

export async function checkOutAttendance(note?: string): Promise<AttendanceRecord> {
  return requestJson<AttendanceRecord>('/attendance/check-out', {
    method: 'POST',
    body: JSON.stringify({ note: note?.trim() || null }),
  });
}

export async function fetchMyMonthlyAttendance(
  year: number,
  month: number,
): Promise<EmployeeMonthlyAttendance> {
  const query = new URLSearchParams({
    year: String(year),
    month: String(month),
  });
  return requestJson<EmployeeMonthlyAttendance>(`/attendance/monthly/me?${query.toString()}`);
}

export async function fetchEmployeeMonthlyAttendance(
  employeeId: number,
  year: number,
  month: number,
): Promise<EmployeeMonthlyAttendance> {
  const query = new URLSearchParams({
    year: String(year),
    month: String(month),
  });
  return requestJson<EmployeeMonthlyAttendance>(
    `/attendance/monthly/${employeeId}?${query.toString()}`,
  );
}

export interface AttendanceSummaryParams {
  year: number;
  month: number;
  keyword?: string;
  departmentId?: number;
  status?: EmployeeStatus;
  page?: number;
  size?: number;
  sort?: string;
}

export async function fetchAttendanceSummary(
  params: AttendanceSummaryParams,
): Promise<PageResponse<EmployeeAttendanceOverview>> {
  const query = new URLSearchParams({
    year: String(params.year),
    month: String(params.month),
    page: String(params.page ?? 0),
    size: String(params.size ?? 10),
    sort: params.sort || 'employeeCode,asc',
  });
  if (params.keyword?.trim()) query.set('keyword', params.keyword.trim());
  if (params.departmentId) query.set('departmentId', String(params.departmentId));
  if (params.status) query.set('status', params.status);

  return requestJson<PageResponse<EmployeeAttendanceOverview>>(
    `/attendance/summary?${query.toString()}`,
  );
}

export async function adjustAttendanceManual(
  payload: AttendanceManualRequest,
): Promise<AttendanceRecord> {
  return requestJson<AttendanceRecord>('/attendance/manual', {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export async function saveMyCalendarNote(
  workDate: string,
  note: string | null,
): Promise<AttendanceCalendarNoteResponse> {
  return requestJson<AttendanceCalendarNoteResponse>(`/attendance/notes/${workDate}`, {
    method: 'PUT',
    body: JSON.stringify({ note: note?.trim() || null }),
  });
}
