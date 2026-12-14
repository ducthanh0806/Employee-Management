export const ROUTE_TITLE_KEYS: Record<string, string> = {
  '/login': 'login.submit',
  '/dashboard': 'dashboard.title',
  '/employees': 'employees.title',
  '/departments': 'catalog.deptTitle',
  '/positions': 'catalog.posTitle',
  '/attendance-management': 'attendance.mgmtTitle',
  '/leave-management': 'leave.approvalTitle',
  '/payroll-management': 'payroll.mgmtTitle',
  '/holidays': 'holidays.title',
  '/password-requests': 'pwdRequests.title',
  '/attendance': 'attendance.myTitle',
  '/my-leave': 'leave.myTitle',
  '/my-payroll': 'payroll.myTitle',
  '/my-profile': 'profile.title',
  '/change-password': 'changePassword.title',
};

export function resolveRouteTitleKey(pathname: string): string | null {
  const normalized = pathname.length > 1 ? pathname.replace(/\/+$/, '') : pathname;
  return ROUTE_TITLE_KEYS[normalized] ?? null;
}

export function formatDocumentTitle(
  pageTitle: string | null | undefined,
  brand: string,
): string {
  const trimmed = pageTitle?.trim();
  if (!trimmed) {
    return brand;
  }
  return `${trimmed} · ${brand}`;
}
