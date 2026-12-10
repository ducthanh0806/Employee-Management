import { useCallback, useEffect, useState } from 'react';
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
import { AppPreferencesControls } from './components/AppPreferencesControls';
import { CatalogManagementPage } from './components/CatalogManagementPage';
import { NotificationBell } from './components/NotificationBell';
import { ProfileAvatar } from './components/ProfileAvatar';
import { SidebarNav } from './components/SidebarNav';
import { useAuth } from './context/AuthContext';
import { useLanguage } from './context/LanguageContext';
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

  const isAdmin = user?.role === 'ADMIN';
  const isManager = user?.role === 'MANAGER';
  const canManageEmployees = isAdmin || isManager;
  const mustChangePassword = Boolean(user?.mustChangePassword);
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
  }, [location.pathname, location.search]);

  useEffect(() => {
    if (!navOpen) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setNavOpen(false);
      }
    };
    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [navOpen]);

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
      <div className="container">
        <div className="card">{t('app.checkingAuth')}</div>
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
    return <div className="container">{routesContent}</div>;
  }

  if (mustChangePassword) {
    return (
      <div className="app-main">
        <header className="app-topbar no-print">
          <div className="sidebar-brand">
            <span className="navbar-brand-icon" aria-hidden="true">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="M3 21h18" />
                <path d="M5 21V7l8-4v18" />
                <path d="M19 21V11l-6-4" />
                <path d="M9 9v.01M9 13v.01M9 17v.01" />
              </svg>
            </span>
            <span className="navbar-brand">{t('app.brand')}</span>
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

        <main className="container app-content">
          <Routes>
            <Route path="/change-password" element={<ChangePasswordPage />} />
            <Route path="*" element={<Navigate to="/change-password" replace />} />
          </Routes>
        </main>
      </div>
    );
  }

  return (
    <div className="app-shell">
      {navOpen && (
        <div
          className="sidebar-backdrop no-print"
          onClick={() => setNavOpen(false)}
          aria-hidden="true"
        />
      )}

      <aside
        id="main-sidebar-nav"
        className={`app-sidebar no-print${navOpen ? ' open' : ''}`}
      >
        <div className="sidebar-header">
          <div className="sidebar-brand">
            <span className="navbar-brand-icon" aria-hidden="true">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="M3 21h18" />
                <path d="M5 21V7l8-4v18" />
                <path d="M19 21V11l-6-4" />
                <path d="M9 9v.01M9 13v.01M9 17v.01" />
              </svg>
            </span>
            <span className="navbar-brand">{t('app.brand')}</span>
          </div>
          <button
            type="button"
            className="btn btn-outlined btn-sm sidebar-close-btn"
            onClick={() => setNavOpen(false)}
            aria-label={t('common.close')}
          >
            ×
          </button>
        </div>

        <div className="sidebar-body">
          <SidebarNav role={user.role} onNavigate={() => setNavOpen(false)} />
        </div>

        <div className="sidebar-footer">
          {user.employeeId != null ? (
            <NavLink
              to="/my-profile"
              onClick={() => setNavOpen(false)}
              className={({ isActive }) =>
                `navbar-profile-link sidebar-profile-btn${isActive ? ' active' : ''}`
              }
              title={t('nav.myProfile')}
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
            <div className="navbar-profile-static sidebar-profile-btn">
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
          >
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
              <rect x="3" y="11" width="18" height="11" rx="2" />
              <path d="M7 11V7a5 5 0 0 1 10 0v4" />
            </svg>
            <span>{t('nav.changePassword')}</span>
          </NavLink>

          <button
            type="button"
            className="btn btn-outlined btn-sm btn-with-icon sidebar-logout-btn"
            onClick={handleLogout}
          >
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
              <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
              <polyline points="16 17 21 12 16 7" />
              <line x1="21" y1="12" x2="9" y2="12" />
            </svg>
            <span>{t('common.logout')}</span>
          </button>
        </div>
      </aside>

      <div className="app-main">
        <header className="app-topbar no-print">
          <button
            type="button"
            className={`topbar-brand-btn${navOpen ? ' open' : ''}`}
            onClick={() => setNavOpen((prev) => !prev)}
            aria-label={t('nav.menuLabel')}
            aria-expanded={navOpen}
            aria-controls="main-sidebar-nav"
          >
            <span className="navbar-brand-icon" aria-hidden="true">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="M3 21h18" />
                <path d="M5 21V7l8-4v18" />
                <path d="M19 21V11l-6-4" />
                <path d="M9 9v.01M9 13v.01M9 17v.01" />
              </svg>
            </span>
            <span className="navbar-brand">{t('app.brand')}</span>
            <svg
              className="topbar-brand-menu-icon"
              width="16"
              height="16"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2"
              aria-hidden="true"
            >
              <line x1="3" y1="6" x2="21" y2="6" />
              <line x1="3" y1="12" x2="21" y2="12" />
              <line x1="3" y1="18" x2="21" y2="18" />
            </svg>
          </button>

          <div className="topbar-right">
            <AppPreferencesControls />
            <NotificationBell />
          </div>
        </header>

        <main className="container app-content">{routesContent}</main>
      </div>
    </div>
  );
}

export default App;
