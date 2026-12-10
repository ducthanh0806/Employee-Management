import { requestJson } from './employeeApi';
import type {
  ChangePasswordRequest,
  ForgotPasswordRequest,
  ForgotPasswordResponse,
  LoginResponse,
  PasswordResetRequestItem,
  PasswordResetResult,
  PasswordResetStatus,
} from '../types/auth';
import type { PageResponse } from '../types/employee';

export async function forgotPasswordApi(
  payload: ForgotPasswordRequest,
): Promise<ForgotPasswordResponse> {
  return requestJson<ForgotPasswordResponse>(
    '/auth/forgot-password',
    {
      method: 'POST',
      body: JSON.stringify(payload),
    },
    { skipAuth: true, notifyUnauthorized: false },
  );
}

export async function changePasswordApi(
  payload: ChangePasswordRequest,
): Promise<LoginResponse> {
  return requestJson<LoginResponse>('/auth/change-password', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function fetchPasswordResetRequests(params?: {
  status?: PasswordResetStatus;
  page?: number;
  size?: number;
  sort?: string;
}): Promise<PageResponse<PasswordResetRequestItem>> {
  const search = new URLSearchParams();
  if (params?.status) {
    search.set('status', params.status);
  }
  if (params?.page !== undefined) {
    search.set('page', String(params.page));
  }
  if (params?.size !== undefined) {
    search.set('size', String(params.size));
  }
  if (params?.sort) {
    search.set('sort', params.sort);
  }
  const qs = search.toString();
  return requestJson<PageResponse<PasswordResetRequestItem>>(
    `/password-reset-requests${qs ? `?${qs}` : ''}`,
  );
}

export async function resetPasswordByRequest(
  requestId: number,
): Promise<PasswordResetResult> {
  return requestJson<PasswordResetResult>(
    `/password-reset-requests/${requestId}/reset`,
    { method: 'POST' },
  );
}

export async function resetEmployeePassword(
  employeeId: number,
): Promise<PasswordResetResult> {
  return requestJson<PasswordResetResult>(
    `/employees/${employeeId}/reset-password`,
    { method: 'POST' },
  );
}
