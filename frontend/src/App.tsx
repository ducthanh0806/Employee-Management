import { useCallback, useEffect, useId, useLayoutEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { Navigate, NavLink, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import {
  createDepartment,
  createPosition,
  deleteDepartment,
  deletePosition,
  fetchDepartments,
  fetchPositions,
  updateDepartment,
  updatePosition,
} from './api/employeeApi';
import { fetchLeavesForApproval } from './api/leaveApi';
import { NOTIFICATIONS_REFRESH_EVENT } from './api/notificationApi';
import { fetchPasswordResetRequests } from './api/passwordApi';
import { PanelLeftIcon } from './components/ActionIcons';
import { AppPreferencesControls } from './components/AppPreferencesControls';
import { CatalogManagementPage } from './components/CatalogManagementPage';
import { NotificationBell } from './components/NotificationBell';
import { ProfileAvatar } from './components/ProfileAvatar';
import { SidebarNav } from './components/SidebarNav';
import { useAuth } from './context/AuthContext';
import { useLanguage } from './context/LanguageContext';
import {
  isEditableShortcutTarget,
  isSidebarToggleShortcut,
  readSidebarCollapsed,
  resolveSidebarToggleState,
  writeSidebarCollapsed,
} from './utils/sidebarState';
import { computeTooltipPosition } from './utils/rowActions';
import { formatDocumentTitle, resolveRouteTitleKey } from './utils/pageTitle';
import { DashboardPage } from './pages/DashboardPage';
import { EmployeesPage } from './pages/EmployeesPage';
import { getDefaultRouteForRole, LoginPage } from './pages/LoginPage';
import { MyAttendancePage } from './pages/MyAttendancePage';
import { MyLeavePage } from './pages/MyLeavePage';
import { MyProfilePage } from './pages/MyProfilePage';
import { AttendanceManagementPage } from './pages/AttendanceManagementPage';
import { ChangePasswordPage } from './pages/ChangePasswordPage';
import { HolidayManagementPage } from './pages/HolidayManagementPage';
import { LeaveApprovalPage } from './pages/LeaveApprovalPage';
import { MyPayrollPage } from './pages/MyPayrollPage';
import { PasswordResetRequestsPage } from './pages/PasswordResetRequestsPage';
import { PayrollManagementPage } from './pages/PayrollManagementPage';
import type { Role } from './types/auth';
import type {
  Department,
  DepartmentRequest,
  Position,
  PositionRequest,
} from './types/employee';

const ROLE_LABEL: Record<Role, string> = {
  ADMIN: 'Admin',
  MANAGER: 'Quản lý',
  EMPLOYEE: 'Nhân viên',
};

const DESKTOP_MEDIA_QUERY = '(min-width: 1024px)';

export function App() {
  const { user, loading: authLoading, logout } = useAuth();
  const { t } = useLanguage();
  const navigate = useNavigate();
  const location = useLocation();

  const [departments, setDepartments] = useState<Department[]>([]);
  const [positions, setPositions] = useState<Position[]>([]);
  const [metadataLoading, setMetadataLoading] = useState(false);
  const [metadataError, setMetadataError] = useState<string | null>(null);
  const [navOpen, setNavOpen] = useState(false);
  const [isDesktop, setIsDesktop] = useState<boolean>(() =>
    typeof window !== 'undefined' && typeof window.matchMedia === 'function'
      ? window.matchMedia(DESKTOP_MEDIA_QUERY).matches
      : true,
  );
  const [sidebarCollapsed, setSidebarCollapsed] = useState<boolean>(() => readSidebarCollapsed());
  const [pendingLeaveCount, setPendingLeaveCount] = useState(0);
  const [pendingPasswordCount, setPendingPasswordCount] = useState(0);
  const [toggleTooltipOpen, setToggleTooltipOpen] = useState(false);
  const [toggleTooltipCoords, setToggleTooltipCoords] = useState<{
    top: number;
    left: number;
  } | null>(null);
  const contentRef = useRef<HTMLElement | null>(null);
  const toggleBtnRef = useRef<HTMLButtonElement | null>(null);
  const toggleTooltipRef = useRef<HTMLDivElement | null>(null);
  const toggleTooltipId = useId();

  const isAdmin = user?.role === 'ADMIN';
  const isManager = user?.role === 'MANAGER';
  const canManageEmployees = isAdmin || isManager;
  const mustChangePassword = Boolean(user?.mustChangePassword);
  const effectiveCollapsed = isDesktop && sidebarCollapsed;
  const drawerOpen = !isDesktop && navOpen;
  const defaultRoute = user
    ? mustChangePassword
      ? '/change-password'
      : getDefaultRouteForRole(user.role)
    : '/login';

  const loadMetadata = useCallback(async () => {
    if (!user || user.role === 'EMPLOYEE' || user.mustChangePassword) {
      return;
    }
    setMetadataLoading(true);
    setMetadataError(null);
    try {
      const [depts, pos] = await Promise.all([fetchDepartments(), fetchPositions()]);
      setDepartments(depts);
      setPositions(pos);
    } catch {
      setMetadataError(t('app.metadataError'));
    } finally {
      setMetadataLoading(false);
    }
  }, [user, t]);

  useEffect(() => {
    if (user && user.role !== 'EMPLOYEE' && !user.mustChangePassword) {
      loadMetadata();
    } else {
      setDepartments([]);
      setPositions([]);
      setMetadataError(null);
    }
  }, [user, loadMetadata]);

  const handleLogout = async () => {
    setNavOpen(false);
    await logout();
    navigate('/login', { replace: true });
  };

  useEffect(() => {
    setNavOpen(false);
    if (contentRef.current) {
      contentRef.current.scrollTop = 0;
    }
  }, [location.pathname, location.search]);

  useEffect(() => {
    const titleKey = resolveRouteTitleKey(location.pathname);
    const pageTitle = titleKey ? t(titleKey) : null;
    document.title = formatDocumentTitle(pageTitle, t('app.brand'));
  }, [location.pathname, t]);

  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
      return;
    }
    const mediaQuery = window.matchMedia(DESKTOP_MEDIA_QUERY);
    const syncBreakpoint = (matches: boolean) => {
      setIsDesktop(matches);
      if (matches) {
        setNavOpen(false);
      }
    };
    syncBreakpoint(mediaQuery.matches);

    const handleChange = (event: MediaQueryListEvent) => {
      syncBreakpoint(event.matches);
    };

    if (typeof mediaQuery.addEventListener === 'function') {
      mediaQuery.addEventListener('change', handleChange);
      return () => mediaQuery.removeEventListener('change', handleChange);
    }
    mediaQuery.addListener(handleChange);
    return () => mediaQuery.removeListener(handleChange);
  }, []);

  useEffect(() => {
    if (!drawerOpen) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setNavOpen(false);
      }
    };
    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [drawerOpen]);

  const loadSidebarBadges = useCallback(async () => {
    if (!user || mustChangePassword || (!isAdmin && !isManager)) {
      setPendingLeaveCount(0);
      setPendingPasswordCount(0);
      return;
    }

    try {
      const leaveRes = await fetchLeavesForApproval({
        status: 'PENDING',
        departmentId: isManager && user.departmentId != null ? user.departmentId : undefined,
        page: 0,
        size: 1,
      });
      setPendingLeaveCount(leaveRes.totalElements);
    } catch {
      // Silent fallback if badge count cannot be loaded
    }

    if (isAdmin) {
      try {
        const pwdRes = await fetchPasswordResetRequests({
          status: 'PENDING',
          page: 0,
          size: 1,
        });
        setPendingPasswordCount(pwdRes.totalElements);
      } catch {
        // Silent fallback if badge count cannot be loaded
      }
    } else {
      setPendingPasswordCount(0);
    }
  }, [user, mustChangePassword, isAdmin, isManager]);

  useEffect(() => {
    void loadSidebarBadges();
    if (!user || mustChangePassword || (!isAdmin && !isManager)) {
      return;
    }

    const handleRefresh = () => {
      void loadSidebarBadges();
    };
    const handleVisibilityChange = () => {
      if (!document.hidden) {
        void loadSidebarBadges();
      }
    };

    window.addEventListener(NOTIFICATIONS_REFRESH_EVENT, handleRefresh);
    document.addEventListener('visibilitychange', handleVisibilityChange);
    const timer = window.setInterval(() => {
      if (!document.hidden) {
        void loadSidebarBadges();
      }
    }, 60000);

    return () => {
      window.removeEventListener(NOTIFICATIONS_REFRESH_EVENT, handleRefresh);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      window.clearInterval(timer);
    };
  }, [loadSidebarBadges, user, mustChangePassword, isAdmin, isManager]);

  const toggleSidebarCollapsed = useCallback(() => {
    setSidebarCollapsed((prev) => {
      const next = !prev;
      writeSidebarCollapsed(next);
      return next;
    });
  }, []);

  const toggleSidebarControl = useCallback(() => {
    if (isDesktop) {
      toggleSidebarCollapsed();
    } else {
      setNavOpen((prev) => !prev);
    }
  }, [isDesktop, toggleSidebarCollapsed]);

  const toggleState = resolveSidebarToggleState({
    isDesktop,
    sidebarCollapsed: effectiveCollapsed,
    drawerOpen,
  });
  const toggleLabel = t(toggleState.labelKey);

  useEffect(() => {
    if (!user || mustChangePassword) return;
    const handleShortcutKeyDown = (event: KeyboardEvent) => {
      if (isEditableShortcutTarget(event.target)) return;
      if (isSidebarToggleShortcut(event)) {
        event.preventDefault();
        toggleSidebarControl();
      }
    };
    document.addEventListener('keydown', handleShortcutKeyDown);
    return () => document.removeEventListener('keydown', handleShortcutKeyDown);
  }, [user, mustChangePassword, toggleSidebarControl]);

  const repositionToggleTooltip = useCallback(() => {
    if (!toggleBtnRef.current || !toggleTooltipRef.current || typeof window === 'undefined') {
      return;
    }
    const triggerRect = toggleBtnRef.current.getBoundingClientRect();
    const tooltipRect = toggleTooltipRef.current.getBoundingClientRect();
    const pos = computeTooltipPosition({
      triggerRect,
      tooltipWidth: tooltipRect.width > 0 ? tooltipRect.width : 150,
      tooltipHeight: tooltipRect.height > 0 ? tooltipRect.height : 32,
      viewportWidth: window.innerWidth,
      viewportHeight: window.innerHeight,
    });
    setToggleTooltipCoords({ top: pos.top, left: pos.left });
  }, []);

  useLayoutEffect(() => {
    if (!toggleTooltipOpen) {
      setToggleTooltipCoords(null);
      return;
    }
    repositionToggleTooltip();
  }, [toggleTooltipOpen, toggleLabel, repositionToggleTooltip]);

  useEffect(() => {
    if (!toggleTooltipOpen) return;
    const hide = () => setToggleTooltipOpen(false);
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        hide();
      }
    };
    window.addEventListener('scroll', hide, true);
    window.addEventListener('resize', hide);
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      window.removeEventListener('scroll', hide, true);
      window.removeEventListener('resize', hide);
      document.removeEventListener('keydown', handleKeyDown);
    };
  }, [toggleTooltipOpen]);

  const handleCreateDepartment = async (payload: DepartmentRequest) => {
    await createDepartment(payload);
    await loadMetadata();
  };

  const handleUpdateDepartment = async (id: number, payload: DepartmentRequest) => {
    await updateDepartment(id, payload);
    await loadMetadata();
  };

  const handleDeleteDepartment = async (id: number) => {
    await deleteDepartment(id);
    await loadMetadata();
  };

  const handleCreatePosition = async (payload: PositionRequest) => {
    await createPosition(payload);
    await loadMetadata();
  };

  const handleUpdatePosition = async (id: number, payload: PositionRequest) => {
    await updatePosition(id, payload);
    await loadMetadata();
  };

  const handleDeletePosition = async (id: number) => {
    await deletePosition(id);
    await loadMetadata();
  };

  if (authLoading) {
    return (
      <div className="auth-shell">
        <div className="container">
          <div className="card">{t('app.checkingAuth')}</div>
        </div>
      </div>
    );
  }

  const routesContent = (
    <>
      {user && metadataError && <div className="alert-error">{metadataError}</div>}

      <Routes>
          <Route
            path="/login"
            element={user ? <Navigate to={defaultRoute} replace /> : <LoginPage />}
          />
          <Route
            path="/dashboard"
            element={user ? <DashboardPage /> : <Navigate to="/login" replace />}
          />
          <Route
            path="/my-profile"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : user.employeeId == null ? (
                <Navigate to="/dashboard" replace />
              ) : (
                <MyProfilePage />
              )
            }
          />
          <Route
            path="/attendance"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : user.employeeId == null ? (
                <Navigate to="/dashboard" replace />
              ) : (
                <MyAttendancePage />
              )
            }
          />
          <Route
            path="/attendance-management"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : !canManageEmployees ? (
                <Navigate to="/attendance" replace />
              ) : (
                <AttendanceManagementPage departments={departments} />
              )
            }
          />
          <Route
            path="/my-leave"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : isAdmin ? (
                <Navigate to="/leave-management" replace />
              ) : (
                <MyLeavePage />
              )
            }
          />
          <Route
            path="/leave-management"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : !canManageEmployees ? (
                <Navigate to="/my-leave" replace />
              ) : (
                <LeaveApprovalPage departments={departments} />
              )
            }
          />
          <Route
            path="/payroll-management"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : !isAdmin ? (
                <Navigate to="/my-payroll" replace />
              ) : (
                <PayrollManagementPage departments={departments} />
              )
            }
          />
          <Route
            path="/holidays"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : !isAdmin ? (
                <Navigate to="/my-payroll" replace />
              ) : (
                <HolidayManagementPage />
              )
            }
          />
          <Route
            path="/password-requests"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : !isAdmin ? (
                <Navigate to={defaultRoute} replace />
              ) : (
                <PasswordResetRequestsPage />
              )
            }
          />
          <Route
            path="/change-password"
            element={!user ? <Navigate to="/login" replace /> : <ChangePasswordPage />}
          />
          <Route
            path="/my-payroll"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : user.employeeId == null ? (
                <Navigate to="/dashboard" replace />
              ) : (
                <MyPayrollPage />
              )
            }
          />
          <Route
            path="/employees"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : !canManageEmployees ? (
                <Navigate to="/my-profile" replace />
              ) : (
                <EmployeesPage
                  departments={departments}
                  positions={positions}
                  onRefreshMetadata={loadMetadata}
                />
              )
            }
          />
          <Route
            path="/departments"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : !canManageEmployees ? (
                <Navigate to="/my-profile" replace />
              ) : (
                <CatalogManagementPage
                  key="departments"
                  title={t('catalog.deptTitle')}
                  entityLabel={t('catalog.deptLabel')}
                  codePlaceholder="VD: IT"
                  namePlaceholder="VD: Công nghệ thông tin"
                  items={departments}
                  loading={metadataLoading}
                  readOnly={!isAdmin}
                  onCreate={handleCreateDepartment}
                  onUpdate={handleUpdateDepartment}
                  onDelete={handleDeleteDepartment}
                  onViewEmployees={(dept) => navigate(`/employees?departmentId=${dept.id}`)}
                  canViewEmployees={(dept) => isAdmin || dept.id === user.departmentId}
                  importType="departments"
                  onImportSuccess={loadMetadata}
                />
              )
            }
          />
          <Route
            path="/positions"
            element={
              !user ? (
                <Navigate to="/login" replace />
              ) : !canManageEmployees ? (
                <Navigate to="/my-profile" replace />
              ) : (
                <CatalogManagementPage
                  key="positions"
                  title={t('catalog.posTitle')}
                  entityLabel={t('catalog.posLabel')}
                  codePlaceholder="VD: DEV"
                  namePlaceholder="VD: Lập trình viên"
                  items={positions}
                  loading={metadataLoading}
                  readOnly={!isAdmin}
                  onCreate={handleCreatePosition}
                  onUpdate={handleUpdatePosition}
                  onDelete={handleDeletePosition}
                  onViewEmployees={(pos) => navigate(`/employees?positionId=${pos.id}`)}
                  importType="positions"
                  onImportSuccess={loadMetadata}
                />
              )
            }
          />
          <Route path="/" element={<Navigate to={defaultRoute} replace />} />
          <Route path="*" element={<Navigate to={defaultRoute} replace />} />
        </Routes>
    </>
  );

  if (!user) {
    return (
      <div className="auth-shell">
        <div className="container">{routesContent}</div>
      </div>
    );
  }

  if (mustChangePassword) {
    return (
      <div className="app-shell app-shell-single">
        <div className="app-main">
          <header className="app-topbar no-print">
            <div className="sidebar-brand" aria-label={t('app.brand')}>
              <span className="navbar-brand-icon" aria-hidden="true">
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M3 21h18" />
                  <path d="M5 21V7l8-4v18" />
                  <path d="M19 21V11l-6-4" />
                  <path d="M9 9v.01M9 13v.01M9 17v.01" />
                </svg>
              </span>
              <span className="navbar-brand sidebar-brand-text">{t('app.brand')}</span>
            </div>
            <div className="topbar-right">
              <AppPreferencesControls />
              <button
                type="button"
                className="btn btn-outlined btn-sm btn-with-icon"
                onClick={handleLogout}
              >
                <span>{t('common.logout')}</span>
              </button>
            </div>
          </header>

          <main ref={contentRef} className="app-content">
            <div className="page-scroll-content">
              <Routes>
                <Route path="/change-password" element={<ChangePasswordPage />} />
                <Route path="*" element={<Navigate to="/change-password" replace />} />
              </Routes>
            </div>
          </main>
        </div>
      </div>
    );
  }

  return (
    <div className={`app-shell${drawerOpen ? ' drawer-open' : ''}`}>
      {drawerOpen && (
        <div
          className="sidebar-backdrop no-print"
          onClick={() => setNavOpen(false)}
          aria-hidden="true"
        />
      )}

      <aside
        id="main-sidebar-nav"
        className={`app-sidebar no-print${drawerOpen ? ' open' : ''}${
          effectiveCollapsed ? ' is-collapsed' : ''
        }`}
      >
        <div className="sidebar-header">
          <div
            className="sidebar-brand"
            title={effectiveCollapsed ? t('app.brand') : undefined}
            aria-label={effectiveCollapsed ? t('app.brand') : undefined}
            role={effectiveCollapsed ? 'img' : undefined}
          >
            <span className="navbar-brand-icon" aria-hidden="true">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="M3 21h18" />
                <path d="M5 21V7l8-4v18" />
                <path d="M19 21V11l-6-4" />
                <path d="M9 9v.01M9 13v.01M9 17v.01" />
              </svg>
            </span>
            <span className="navbar-brand sidebar-brand-text">{t('app.brand')}</span>
          </div>

          <button
            type="button"
            className="btn btn-outlined btn-sm sidebar-close-btn"
            onClick={() => setNavOpen(false)}
            aria-label={t('common.close')}
            title={t('common.close')}
          >
            ×
          </button>
        </div>

        <div className="sidebar-body">
          <SidebarNav
            role={user.role}
            collapsed={effectiveCollapsed}
            badges={{
              '/leave-management': pendingLeaveCount,
              '/password-requests': pendingPasswordCount,
            }}
            onNavigate={() => setNavOpen(false)}
          />
        </div>

        <div className="sidebar-footer">
          {user.employeeId != null ? (
            <NavLink
              to="/my-profile"
              onClick={() => setNavOpen(false)}
              className={({ isActive }) =>
                `navbar-profile-link sidebar-profile-btn${isActive ? ' active' : ''}`
              }
              title={
                effectiveCollapsed
                  ? `${user.fullName} (${user.username}) — ${t('nav.myProfile')}`
                  : t('nav.myProfile')
              }
              aria-label={
                effectiveCollapsed
                  ? `${t('nav.myProfile')}: ${user.fullName}`
                  : undefined
              }
            >
              <ProfileAvatar name={user.fullName} avatar={user.avatar} size="sm" />
              <span className="navbar-user-identity sidebar-user-identity">
                <span className="navbar-user-name" title={user.fullName}>
                  {user.fullName}
                </span>
                <span className="navbar-user-code">({user.username})</span>
              </span>
              <span className="badge badge-role">
                {t(`common.role.${user.role}`) || ROLE_LABEL[user.role]}
              </span>
              <svg
                className="sidebar-profile-chevron"
                width="14"
                height="14"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <polyline points="9 18 15 12 9 6" />
              </svg>
            </NavLink>
          ) : (
            <div
              className="navbar-profile-static sidebar-profile-btn"
              title={
                effectiveCollapsed ? `${user.fullName} (${user.username})` : undefined
              }
            >
              <ProfileAvatar name={user.fullName} avatar={user.avatar} size="sm" />
              <span className="navbar-user-identity sidebar-user-identity">
                <span className="navbar-user-name" title={user.fullName}>
                  {user.fullName}
                </span>
                <span className="navbar-user-code">({user.username})</span>
              </span>
              <span className="badge badge-role">
                {t(`common.role.${user.role}`) || ROLE_LABEL[user.role]}
              </span>
            </div>
          )}

          <NavLink
            to="/change-password"
            onClick={() => setNavOpen(false)}
            className={({ isActive }) =>
              `btn btn-outlined btn-sm btn-with-icon sidebar-action-btn${isActive ? ' active' : ''}`
            }
            title={effectiveCollapsed ? t('nav.changePassword') : undefined}
            aria-label={effectiveCollapsed ? t('nav.changePassword') : undefined}
          >
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
              <rect x="3" y="11" width="18" height="11" rx="2" />
              <path d="M7 11V7a5 5 0 0 1 10 0v4" />
            </svg>
            <span className="sidebar-btn-label">{t('nav.changePassword')}</span>
          </NavLink>

          <button
            type="button"
            className="btn btn-outlined btn-sm btn-with-icon sidebar-logout-btn"
            onClick={handleLogout}
            title={effectiveCollapsed ? t('common.logout') : undefined}
            aria-label={effectiveCollapsed ? t('common.logout') : undefined}
          >
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
              <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
              <polyline points="16 17 21 12 16 7" />
              <line x1="21" y1="12" x2="9" y2="12" />
            </svg>
            <span className="sidebar-btn-label">{t('common.logout')}</span>
          </button>
        </div>
      </aside>

      <div className="app-main">
        <header className="app-topbar no-print">
          <button
            ref={toggleBtnRef}
            type="button"
            className={`topbar-sidebar-toggle${effectiveCollapsed ? ' is-collapsed' : ''}${
              drawerOpen ? ' is-drawer-open' : ''
            }`}
            onClick={toggleSidebarControl}
            aria-label={toggleLabel}
            aria-expanded={toggleState.expanded}
            aria-controls="main-sidebar-nav"
            aria-describedby={toggleTooltipOpen ? toggleTooltipId : undefined}
            onMouseEnter={() => setToggleTooltipOpen(true)}
            onMouseLeave={() => setToggleTooltipOpen(false)}
            onFocus={() => setToggleTooltipOpen(true)}
            onBlur={() => setToggleTooltipOpen(false)}
          >
            <PanelLeftIcon size={18} className="topbar-sidebar-toggle-icon" />
          </button>

          {toggleTooltipOpen &&
            typeof document !== 'undefined' &&
            createPortal(
              <div
                ref={toggleTooltipRef}
                id={toggleTooltipId}
                role="tooltip"
                className="row-action-tooltip topbar-sidebar-tooltip"
                style={
                  toggleTooltipCoords
                    ? { top: toggleTooltipCoords.top, left: toggleTooltipCoords.left, opacity: 1 }
                    : { top: -9999, left: -9999, opacity: 0 }
                }
              >
                {toggleLabel}
              </div>,
              document.body,
            )}

          <div className="topbar-right">
            <AppPreferencesControls />
            <NotificationBell />
          </div>
        </header>

        <main ref={contentRef} className="app-content">
          {routesContent}
        </main>
      </div>
    </div>
  );
}

export default App;
