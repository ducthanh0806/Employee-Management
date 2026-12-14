import type { AuthUser, LoginRequest, LoginResponse, Role } from '../types/auth';
import type {
  AdminAccount,
  ApiError,
  Department,
  DepartmentRequest,
  Employee,
  EmployeeProfileUpdateRequest,
  EmployeeRequest,
  EmployeeStatus,
  PageResponse,
  Position,
  PositionRequest,
} from '../types/employee';

const BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api';
const TOKEN_STORAGE_KEY = 'ems_auth_token';

type UnauthorizedListener = () => void;
let unauthorizedListener: UnauthorizedListener | null = null;

export function setUnauthorizedListener(listener: UnauthorizedListener | null) {
  unauthorizedListener = listener;
}

export function getStoredToken(): string | null {
  return localStorage.getItem(TOKEN_STORAGE_KEY);
}

export function setStoredToken(token: string) {
  localStorage.setItem(TOKEN_STORAGE_KEY, token);
}

export function clearStoredToken() {
  localStorage.removeItem(TOKEN_STORAGE_KEY);
}

export class ApiException extends Error {
  status: number;
  fieldErrors?: Record<string, string>;

  constructor(message: string, status: number, fieldErrors?: Record<string, string>) {
    super(message);
    this.status = status;
    this.fieldErrors = fieldErrors;
  }
}

async function handleResponse<T>(res: Response, notifyUnauthorized: boolean): Promise<T> {
  if (!res.ok) {
    let errorBody: ApiError | null = null;
    try {
      errorBody = (await res.json()) as ApiError;
    } catch {
      // ignore non-JSON body
    }

    if (res.status === 401 && notifyUnauthorized) {
      clearStoredToken();
      unauthorizedListener?.();
    }

    throw new ApiException(
      errorBody?.message || `Lỗi HTTP ${res.status}`,
      res.status,
      errorBody?.fieldErrors,
    );
  }
  if (res.status === 204) {
    return undefined as T;
  }
  return (await res.json()) as T;
}

export async function requestJson<T>(
  path: string,
  init?: RequestInit,
  options?: { skipAuth?: boolean; notifyUnauthorized?: boolean },
): Promise<T> {
  const headers = new Headers(init?.headers);
  if (init?.body && !(init.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (!options?.skipAuth) {
    const token = getStoredToken();
    if (token) {
      headers.set('Authorization', `Bearer ${token}`);
    }
  }

  const res = await fetch(`${BASE_URL}${path}`, {
    ...init,
    headers,
  });
  return handleResponse<T>(res, options?.notifyUnauthorized ?? true);
}

export async function loginApi(payload: LoginRequest): Promise<LoginResponse> {
  return requestJson<LoginResponse>(
    '/auth/login',
    {
      method: 'POST',
      body: JSON.stringify(payload),
    },
    { skipAuth: true, notifyUnauthorized: false },
  );
}

export async function logoutApi(): Promise<void> {
  return requestJson<void>(
    '/auth/logout',
    { method: 'POST' },
    { notifyUnauthorized: false },
  );
}

export async function fetchCurrentUser(): Promise<AuthUser> {
  return requestJson<AuthUser>('/auth/me');
}

export interface EmployeeSearchParams {
  keyword?: string;
  departmentId?: number;
  positionId?: number;
  status?: EmployeeStatus;
  role?: Role;
  page?: number;
  size?: number;
  sort?: string;
}

export async function fetchEmployees(
  params: EmployeeSearchParams,
): Promise<PageResponse<Employee>> {
  const query = new URLSearchParams();
  if (params.keyword?.trim()) query.set('keyword', params.keyword.trim());
  if (params.departmentId) query.set('departmentId', String(params.departmentId));
  if (params.positionId) query.set('positionId', String(params.positionId));
  if (params.status) query.set('status', params.status);
  if (params.role) query.set('role', params.role);
  query.set('page', String(params.page ?? 0));
  query.set('size', String(params.size ?? 10));
  if (params.sort) query.set('sort', params.sort);

  return requestJson<PageResponse<Employee>>(`/employees?${query.toString()}`);
}

export async function fetchAdminAccounts(): Promise<AdminAccount[]> {
  return requestJson<AdminAccount[]>('/employees/admin-accounts');
}

export async function fetchMyEmployee(): Promise<Employee> {
  return requestJson<Employee>('/employees/me');
}

export async function updateMyEmployee(payload: EmployeeProfileUpdateRequest): Promise<Employee> {
  return requestJson<Employee>('/employees/me', {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export async function fetchEmployeeById(id: number): Promise<Employee> {
  return requestJson<Employee>(`/employees/${id}`);
}

export async function createEmployee(payload: EmployeeRequest): Promise<Employee> {
  return requestJson<Employee>('/employees', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function updateEmployee(id: number, payload: EmployeeRequest): Promise<Employee> {
  return requestJson<Employee>(`/employees/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export async function deleteEmployee(id: number): Promise<void> {
  return requestJson<void>(`/employees/${id}`, { method: 'DELETE' });
}

export async function fetchDepartments(): Promise<Department[]> {
  return requestJson<Department[]>('/departments');
}

export async function createDepartment(payload: DepartmentRequest): Promise<Department> {
  return requestJson<Department>('/departments', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function updateDepartment(id: number, payload: DepartmentRequest): Promise<Department> {
  return requestJson<Department>(`/departments/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export async function deleteDepartment(id: number): Promise<void> {
  return requestJson<void>(`/departments/${id}`, { method: 'DELETE' });
}

export async function fetchPositions(): Promise<Position[]> {
  return requestJson<Position[]>('/positions');
}

export async function createPosition(payload: PositionRequest): Promise<Position> {
  return requestJson<Position>('/positions', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export async function updatePosition(id: number, payload: PositionRequest): Promise<Position> {
  return requestJson<Position>(`/positions/${id}`, {
    method: 'PUT',
    body: JSON.stringify(payload),
  });
}

export async function deletePosition(id: number): Promise<void> {
  return requestJson<void>(`/positions/${id}`, { method: 'DELETE' });
}

export interface BlobDownloadResult {
  blob: Blob;
  filename: string;
}

function parseFilenameFromContentDisposition(
  header: string | null,
  fallback = 'employees.xlsx',
): string {
  if (!header) {
    return fallback;
  }
  const utf8Match = /filename\*=UTF-8''([^;\r\n]+)/i.exec(header);
  if (utf8Match && utf8Match[1]) {
    try {
      const decoded = decodeURIComponent(utf8Match[1].trim().replace(/^["']|["']$/g, ''));
      if (decoded) return decoded;
    } catch {
      // fallback to plain filename
    }
  }
  const plainMatch = /filename="([^"]+)"|filename=([^;\r\n]+)/i.exec(header);
  const raw = (plainMatch?.[1] ?? plainMatch?.[2] ?? '').trim().replace(/^["']|["']$/g, '');
  return raw || fallback;
}

export async function requestBlob(
  path: string,
  init?: RequestInit,
  options?: { skipAuth?: boolean; notifyUnauthorized?: boolean; defaultFilename?: string },
): Promise<BlobDownloadResult> {
  const headers = new Headers(init?.headers);
  if (!options?.skipAuth) {
    const token = getStoredToken();
    if (token) {
      headers.set('Authorization', `Bearer ${token}`);
    }
  }

  const res = await fetch(`${BASE_URL}${path}`, {
    ...init,
    headers,
  });

  if (!res.ok) {
    let errorBody: ApiError | null = null;
    try {
      errorBody = (await res.json()) as ApiError;
    } catch {
      // ignore non-JSON body
    }

    if (res.status === 401 && (options?.notifyUnauthorized ?? true)) {
      clearStoredToken();
      unauthorizedListener?.();
    }

    throw new ApiException(
      errorBody?.message || `Lỗi HTTP ${res.status}`,
      res.status,
      errorBody?.fieldErrors,
    );
  }

  const blob = await res.blob();
  const filename = parseFilenameFromContentDisposition(
    res.headers.get('Content-Disposition'),
    options?.defaultFilename ?? 'employees.xlsx',
  );
  return { blob, filename };
}
