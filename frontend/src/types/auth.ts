export type Role = 'ADMIN' | 'MANAGER' | 'EMPLOYEE';

export interface AuthUser {
  userId: number;
  username: string;
  role: Role;
  employeeId: number | null;
  employeeCode: string | null;
  fullName: string;
  departmentId: number | null;
  departmentName: string | null;
  avatar?: string | null;
  mustChangePassword: boolean;
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  tokenType: string;
  expiresInMs: number;
  user: AuthUser;
}

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

export interface ForgotPasswordRequest {
  employeeCode: string;
}

export interface ForgotPasswordResponse {
  message: string;
}

export type PasswordResetStatus = 'PENDING' | 'COMPLETED' | 'EXPIRED';

export interface PasswordResetRequestItem {
  id: number;
  targetUserId: number;
  employeeId: number | null;
  employeeCode: string;
  fullName: string;
  departmentName: string | null;
  status: PasswordResetStatus;
  requestedAt: string;
  expiresAt: string;
  processedByUserId: number | null;
  processedByName: string | null;
  processedAt: string | null;
  note: string | null;
}

export interface PasswordResetResult {
  requestId: number;
  targetUserId: number;
  employeeId: number | null;
  employeeCode: string;
  fullName: string;
  temporaryPassword: string;
  processedAt: string;
}
