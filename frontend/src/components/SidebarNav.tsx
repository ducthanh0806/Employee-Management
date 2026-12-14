import { useMemo, type ReactNode } from 'react';
import { NavLink } from 'react-router-dom';
import { useLanguage } from '../context/LanguageContext';
import type { Role } from '../types/auth';

interface SidebarNavProps {
  role: Role;
  collapsed?: boolean;
  badges?: Partial<Record<string, number>>;
  onNavigate?: () => void;
}

interface NavItem {
  to: string;
  label: string;
}

interface NavGroup {
  label: string;
  items: NavItem[];
}

function renderNavIcon(to: string): ReactNode {
  switch (to) {
    case '/dashboard':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <rect x="3" y="3" width="7" height="7" rx="1.5" />
          <rect x="14" y="3" width="7" height="7" rx="1.5" />
          <rect x="14" y="14" width="7" height="7" rx="1.5" />
          <rect x="3" y="14" width="7" height="7" rx="1.5" />
        </svg>
      );
    case '/employees':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
          <circle cx="9" cy="7" r="4" />
          <path d="M22 21v-2a4 4 0 0 0-3-3.87" />
          <path d="M16 3.13a4 4 0 0 1 0 7.75" />
        </svg>
      );
    case '/departments':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M3 21h18" />
          <path d="M5 21V7l8-4v18" />
          <path d="M19 21V11l-6-4" />
          <path d="M9 9v.01M9 13v.01M9 17v.01" />
        </svg>
      );
    case '/positions':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <rect x="2" y="7" width="20" height="14" rx="2" />
          <path d="M16 7V5a2 2 0 0 0-2-2h-4a2 2 0 0 0-2 2v2" />
          <path d="M2 13h20" />
        </svg>
      );
    case '/attendance-management':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <rect x="3" y="4" width="18" height="18" rx="2" />
          <path d="M16 2v4M8 2v4M3 10h18" />
          <path d="m9 16 2 2 4-4" />
        </svg>
      );
    case '/leave-management':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
          <polyline points="14 2 14 8 20 8" />
          <path d="m9 15 2 2 4-4" />
        </svg>
      );
    case '/payroll-management':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <rect x="2" y="5" width="20" height="14" rx="2" />
          <circle cx="12" cy="12" r="3" />
          <path d="M6 12h.01M18 12h.01" />
        </svg>
      );
    case '/holidays':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M4 15s1-1 4-1 5 2 8 2 4-1 4-1V3s-1 1-4 1-5-2-8-2-4 1-4 1z" />
          <line x1="4" y1="22" x2="4" y2="15" />
        </svg>
      );
    case '/password-requests':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <rect x="3" y="11" width="18" height="11" rx="2" />
          <path d="M7 11V7a5 5 0 0 1 10 0v4" />
        </svg>
      );
    case '/attendance':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <circle cx="12" cy="12" r="9" />
          <polyline points="12 7 12 12 15.5 14" />
        </svg>
      );
    case '/my-leave':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <rect x="3" y="4" width="18" height="18" rx="2" />
          <path d="M16 2v4M8 2v4M3 10h18" />
          <path d="M8 15h8" />
        </svg>
      );
    case '/my-payroll':
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
          <polyline points="14 2 14 8 20 8" />
          <path d="M8 13h8M8 17h5" />
        </svg>
      );
    default:
      return (
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true">
          <circle cx="12" cy="12" r="4" />
        </svg>
      );
  }
}

export function SidebarNav({ role, collapsed = false, badges, onNavigate }: SidebarNavProps) {
  const { t } = useLanguage();

  const groups = useMemo<NavGroup[]>(() => {
    const isAdmin = role === 'ADMIN';
    const canManageEmployees = isAdmin || role === 'MANAGER';
    const result: NavGroup[] = [];

    if (canManageEmployees) {
      result.push({
        label: t('nav.group.management'),
        items: [
          { to: '/dashboard', label: t('nav.dashboard') },
          { to: '/employees', label: t('nav.employees') },
          { to: '/departments', label: t('nav.departments') },
          { to: '/positions', label: t('nav.positions') },
          { to: '/attendance-management', label: t('nav.attendanceManagement') },
          { to: '/leave-management', label: t('nav.leaveManagement') },
        ],
      });
    }

    if (isAdmin) {
      result.push({
        label: t('nav.group.payrollHoliday'),
        items: [
          { to: '/payroll-management', label: t('nav.payrollManagement') },
          { to: '/holidays', label: t('nav.holidays') },
        ],
      });
      result.push({
        label: t('nav.group.systemSecurity'),
        items: [{ to: '/password-requests', label: t('nav.passwordRequests') }],
      });
    }

    if (!isAdmin) {
      const personalItems: NavItem[] = canManageEmployees
        ? [{ to: '/attendance', label: t('nav.myAttendance') }]
        : [
            { to: '/dashboard', label: t('nav.dashboard') },
            { to: '/attendance', label: t('nav.myAttendance') },
          ];
      personalItems.push(
        { to: '/my-leave', label: t('nav.myLeave') },
        { to: '/my-payroll', label: t('nav.myPayroll') },
      );

      result.push({
        label: t('nav.group.personal'),
        items: personalItems,
      });
    }

    return result;
  }, [role, t]);

  return (
    <nav className="sidebar-nav" aria-label={t('nav.menuLabel')}>
      {groups.map((group) => (
        <div key={group.label} className="sidebar-nav-group">
          <div className="sidebar-nav-group-label">{group.label}</div>
          <div className="sidebar-nav-items">
            {group.items.map((item) => {
              const badgeCount = badges?.[item.to] ?? 0;
              const badgeLabel = badgeCount > 99 ? '99+' : String(badgeCount);
              const accessibleTitle =
                badgeCount > 0
                  ? `${item.label} (${t('nav.pendingCount', { count: badgeCount })})`
                  : item.label;

              return (
                <NavLink
                  key={item.to}
                  to={item.to}
                  onClick={onNavigate}
                  title={collapsed ? accessibleTitle : undefined}
                  aria-label={collapsed || badgeCount > 0 ? accessibleTitle : undefined}
                  className={({ isActive }) =>
                    `sidebar-nav-item${isActive ? ' active' : ''}`
                  }
                >
                  <span className="sidebar-nav-icon">
                    {renderNavIcon(item.to)}
                    {collapsed && badgeCount > 0 && (
                      <span className="sidebar-nav-badge-dot" aria-hidden="true">
                        {badgeLabel}
                      </span>
                    )}
                  </span>
                  <span className="sidebar-nav-label">{item.label}</span>
                  {!collapsed && badgeCount > 0 && (
                    <span className="sidebar-nav-badge" aria-hidden="true">
                      {badgeLabel}
                    </span>
                  )}
                </NavLink>
              );
            })}
          </div>
        </div>
      ))}
    </nav>
  );
}
