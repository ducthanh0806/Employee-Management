import { requestJson } from './employeeApi';
import type { PageResponse } from '../types/employee';
import type {
  PayrollCalculateResponse,
  PayrollRecord,
  PayrollStatus,
  PayrollUpdateRequest,
} from '../types/payroll';

export interface PayrollSearchParams {
  year: number;
  month: number;
  departmentId?: number;
  status?: PayrollStatus;
  keyword?: string;
  page?: number;
  size?: number;
  sort?: string;
}

export async function calculatePayroll(
  year: number,
  month: number,
): Promise<PayrollCalculateResponse> {
  const query = new URLSearchParams({
    year: String(year),
    month: String(month),
  });
  return requestJson<PayrollCalculateResponse>(`/payroll/calculate?${query.toString()}`, {
    method: 'POST',
  });
}

export async function fetchPayrolls(
  params: PayrollSearchParams,
): Promise<PageResponse<PayrollRecord>> {
  const query = new URLSearchParams({
    year: String(params.year),
    month: String(params.month),
    page: String(params.page ?? 0),
    size: String(params.size ?? 10),
    sort: params.sort || 'employee.employeeCode,asc',
  });
  if (params.departmentId) query.set('departmentId', String(params.departmentId));
  if (params.status) query.set('status', params.status);
  if (params.keyword?.trim()) query.set('keyword', params.keyword.trim());

  return requestJson<PageResponse<PayrollRecord>>(`/payroll?${query.toString()}`);
}

export async function updatePayroll(
  id: number,
  payload: PayrollUpdateRequest,
): Promise<PayrollRecord> {
  return requestJson<PayrollRecord>(`/payroll/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export async function finalizePayroll(id: number): Promise<PayrollRecord> {
  return requestJson<PayrollRecord>(`/payroll/${id}/finalize`, {
    method: 'POST',
  });
}

export async function fetchMyPayroll(year: number, month: number): Promise<PayrollRecord> {
  const query = new URLSearchParams({
    year: String(year),
    month: String(month),
  });
  return requestJson<PayrollRecord>(`/payroll/me?${query.toString()}`);
}
