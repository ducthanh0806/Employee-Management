import type { Role } from './auth';

export type Gender = 'MALE' | 'FEMALE' | 'OTHER';

export type EmployeeStatus = 'ACTIVE' | 'RESIGNED';

export interface Department {
  id: number;
  code: string;
  name: string;
  description?: string;
  employeeCount: number;
}

export interface Position {
  id: number;
  code: string;
  name: string;
  description?: string;
  employeeCount: number;
}

export interface CatalogRequest {
  code: string;
  name: string;
  description: string | null;
}

export type DepartmentRequest = CatalogRequest;
export type PositionRequest = CatalogRequest;

export interface Employee {
  id: number;
  employeeCode: string;
  fullName: string;
  dateOfBirth: string | null;
  gender: Gender | null;
  phone: string | null;
  email: string | null;
  address: string | null;
  departmentId: number;
  departmentName: string;
  positionId: number;
  positionName: string;
  hireDate: string;
  status: EmployeeStatus;
  createdAt: string;
  updatedAt: string;
  username?: string | null;
  role?: Role | null;
  baseSalary?: number | null;
  resignedDate?: string | null;
  avatar?: string | null;
}

export interface EmployeeProfileUpdateRequest {
  fullName: string;
  dateOfBirth: string | null;
  gender: Gender | null;
  phone: string | null;
  email: string | null;
  address: string | null;
  avatar: string | null;
}

export interface EmployeeRequest {
  employeeCode: string;
  fullName: string;
  dateOfBirth: string | null;
  gender: Gender | null;
  phone: string | null;
  email: string | null;
  address: string | null;
  departmentId: number;
  positionId: number;
  hireDate: string;
  status?: EmployeeStatus;
  role?: Role;
  baseSalary?: number;
  resignedDate?: string | null;
}

export interface AdminAccount {
  id: number;
  username: string;
  displayName: string;
  role: Role;
  enabled: boolean;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface ApiError {
  status: number;
  error: string;
  message: string;
  path: string;
  fieldErrors?: Record<string, string>;
}
