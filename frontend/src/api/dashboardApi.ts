import { requestBlob, requestJson, type BlobDownloadResult } from './employeeApi';
import type { DashboardData } from '../types/dashboard';
import type { EmployeeStatus } from '../types/employee';

export async function fetchDashboard(year: number, month?: number | null): Promise<DashboardData> {
  const query = new URLSearchParams({
    year: String(year),
  });
  if (month != null) {
    query.set('month', String(month));
  }
  return requestJson<DashboardData>(`/dashboard?${query.toString()}`);
}

export interface EmployeeExportParams {
  keyword?: string;
  departmentId?: number;
  positionId?: number;
  status?: EmployeeStatus;
  includeDepartmentChart?: boolean;
}

export async function exportEmployees(
  params: EmployeeExportParams = {},
): Promise<BlobDownloadResult> {
  const query = new URLSearchParams();
  if (params.keyword?.trim()) query.set('keyword', params.keyword.trim());
  if (params.departmentId) query.set('departmentId', String(params.departmentId));
  if (params.positionId) query.set('positionId', String(params.positionId));
  if (params.status) query.set('status', params.status);
  if (params.includeDepartmentChart) query.set('includeDepartmentChart', 'true');

  const qs = query.toString();
  const path = qs ? `/employees/export?${qs}` : '/employees/export';
  return requestBlob(path, { method: 'GET' }, { defaultFilename: 'employees.xlsx' });
}

export function triggerBlobDownload(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  URL.revokeObjectURL(url);
}
