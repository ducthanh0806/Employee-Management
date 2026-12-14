import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { exportEmployees, triggerBlobDownload } from '../api/dashboardApi';
import {
  ApiException,
  createEmployee,
  deleteEmployee,
  fetchAdminAccounts,
  fetchEmployees,
  updateEmployee,
} from '../api/employeeApi';
import { CustomSelect } from '../components/CustomSelect';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { DataTableCard, ListPageLayout } from '../components/DataTableCard';
import { EmployeeDetailModal } from '../components/EmployeeDetailModal';
import { EmployeeFormModal } from '../components/EmployeeFormModal';
import { EmptyState } from '../components/EmptyState';
import { ExcelImportModal } from '../components/ExcelImportModal';
import { PaginationBar } from '../components/PaginationBar';
import { ProfileAvatar } from '../components/ProfileAvatar';
import {
  EyeIcon,
  PencilIcon,
  RotateCcwIcon,
  UserMinusIcon,
} from '../components/ActionIcons';
import { RowActions, type RowActionItem } from '../components/RowActions';
import { SortableHeader } from '../components/SortableHeader';
import {
  DEFAULT_PAGE_SIZE,
  toggleSort,
  toSortParam,
  type SortState,
} from '../components/tableUtils';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import type { Role } from '../types/auth';
import type {
  AdminAccount,
  Department,
  Employee,
  EmployeeRequest,
  EmployeeStatus,
  Position,
} from '../types/employee';

interface EmployeesPageProps {
  departments: Department[];
  positions: Position[];
  onRefreshMetadata: () => Promise<void>;
}

export function EmployeesPage({
  departments,
  positions,
  onRefreshMetadata,
}: EmployeesPageProps) {
  const { user } = useAuth();
  const { t } = useLanguage();
  const isAdmin = user?.role === 'ADMIN';
  const isManager = user?.role === 'MANAGER';

  const [searchParams, setSearchParams] = useSearchParams();
  const departmentId =
    isManager && user?.departmentId != null
      ? String(user.departmentId)
      : searchParams.get('departmentId') ?? '';
  const positionId = searchParams.get('positionId') ?? '';

  const [employees, setEmployees] = useState<Employee[]>([]);
  const [adminAccounts, setAdminAccounts] = useState<AdminAccount[]>([]);
  const [keyword, setKeyword] = useState('');
  const [status, setStatus] = useState<EmployeeStatus | ''>('');
  const [roleFilter, setRoleFilter] = useState<Role | ''>('');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [sort, setSort] = useState<SortState | null>(null);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);

  const [loading, setLoading] = useState(false);
  const [exporting, setExporting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [detailEmployee, setDetailEmployee] = useState<Employee | null>(null);
  const [formEmployee, setFormEmployee] = useState<Employee | null | undefined>(undefined);
  const [importOpen, setImportOpen] = useState(false);
  const [adminsExpanded, setAdminsExpanded] = useState(false);
  const [statusDialog, setStatusDialog] = useState<{
    employee: Employee;
    action: 'RESIGN' | 'RESTORE';
  } | null>(null);
  const [statusUpdating, setStatusUpdating] = useState(false);

  const loadEmployees = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const parsedDeptId = departmentId ? Number(departmentId) : undefined;
      const parsedPosId = positionId ? Number(positionId) : undefined;
      const data = await fetchEmployees({
        keyword,
        departmentId: parsedDeptId && !Number.isNaN(parsedDeptId) ? parsedDeptId : undefined,
        positionId: parsedPosId && !Number.isNaN(parsedPosId) ? parsedPosId : undefined,
        status: status || undefined,
        role: isAdmin && roleFilter ? roleFilter : undefined,
        page,
        size: pageSize,
        sort: toSortParam(sort, 'id,desc'),
      });
      if (data.totalPages > 0 && page >= data.totalPages) {
        setPage(data.totalPages - 1);
        return;
      }
      setEmployees(data.content);
      setTotalPages(data.totalPages);
      setTotalElements(data.totalElements);
    } catch (err) {
      if (err instanceof ApiException) {
        setError(err.message);
      } else {
        setError('Không thể tải danh sách nhân viên. Kiểm tra kết nối backend.');
      }
    } finally {
      setLoading(false);
    }
  }, [keyword, departmentId, positionId, status, isAdmin, roleFilter, page, pageSize, sort]);

  useEffect(() => {
    loadEmployees();
  }, [loadEmployees]);

  useEffect(() => {
    if (!isAdmin) {
      setAdminAccounts([]);
      return;
    }
    fetchAdminAccounts()
      .then(setAdminAccounts)
      .catch(() => setAdminAccounts([]));
  }, [isAdmin]);

  const handleDepartmentChange = (nextDepartmentId: string) => {
    if (isManager) {
      return;
    }
    const nextParams = new URLSearchParams(searchParams);
    if (nextDepartmentId) {
      nextParams.set('departmentId', nextDepartmentId);
    } else {
      nextParams.delete('departmentId');
    }
    setSearchParams(nextParams);
    setPage(0);
  };

  const handlePositionChange = (nextPositionId: string) => {
    const nextParams = new URLSearchParams(searchParams);
    if (nextPositionId) {
      nextParams.set('positionId', nextPositionId);
    } else {
      nextParams.delete('positionId');
    }
    setSearchParams(nextParams);
    setPage(0);
  };

  const handleSort = (field: string) => {
    setSort((prev) => toggleSort(prev, field));
    setPage(0);
  };

  const handlePageSizeChange = (nextSize: number) => {
    setPageSize(nextSize);
    setPage(0);
  };

  const handleSave = async (payload: EmployeeRequest, id?: number) => {
    if (id) {
      await updateEmployee(id, payload);
    } else {
      await createEmployee(payload);
    }
    setFormEmployee(undefined);
    await Promise.all([loadEmployees(), onRefreshMetadata()]);
  };

  const handleConfirmStatusChange = async () => {
    if (!statusDialog) return;
    setStatusUpdating(true);
    setError(null);
    const { employee: emp, action } = statusDialog;
    try {
      if (action === 'RESIGN') {
        await deleteEmployee(emp.id);
      } else {
        await updateEmployee(emp.id, {
          employeeCode: emp.employeeCode,
          fullName: emp.fullName,
          dateOfBirth: emp.dateOfBirth,
          gender: emp.gender,
          phone: emp.phone,
          email: emp.email,
          address: emp.address,
          departmentId: emp.departmentId,
          positionId: emp.positionId,
          hireDate: emp.hireDate,
          status: 'ACTIVE',
          role: emp.role ?? 'EMPLOYEE',
          baseSalary: emp.baseSalary ?? undefined,
          resignedDate: null,
        });
      }
      setStatusDialog(null);
      await Promise.all([loadEmployees(), onRefreshMetadata()]);
    } catch (err) {
      if (err instanceof ApiException) {
        setError(err.message);
      } else {
        setError('Không thể cập nhật trạng thái nhân viên.');
      }
    } finally {
      setStatusUpdating(false);
    }
  };

  const handleExportCsv = async () => {
    setExporting(true);
    setError(null);
    try {
      const parsedDeptId = departmentId ? Number(departmentId) : undefined;
      const parsedPosId = positionId ? Number(positionId) : undefined;
      const result = await exportEmployees({
        keyword,
        departmentId: parsedDeptId && !Number.isNaN(parsedDeptId) ? parsedDeptId : undefined,
        positionId: parsedPosId && !Number.isNaN(parsedPosId) ? parsedPosId : undefined,
        status: status || undefined,
      });
      triggerBlobDownload(result.blob, result.filename);
    } catch (err) {
      if (err instanceof ApiException) {
        setError(err.message);
      } else {
        setError('Không thể xuất danh sách nhân viên.');
      }
    } finally {
      setExporting(false);
    }
  };

  const canEditEmployee = (emp: Employee): boolean => {
    if (isAdmin) return true;
    if (isManager) {
      return !emp.role || emp.role === 'EMPLOYEE';
    }
    return false;
  };

  return (
    <ListPageLayout>
      <div className="header">
        <h1>
          {t('employees.title')}
          {isManager ? ` — ${user.departmentName}` : ''}
        </h1>
        <div className="actions">
          {(isAdmin || isManager) && (
            <button
              type="button"
              className="btn btn-secondary"
              disabled={exporting}
              onClick={handleExportCsv}
            >
              {exporting ? t('common.exporting') : t('common.exportExcel')}
            </button>
          )}
          {isAdmin && (
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setImportOpen(true)}
            >
              {t('common.importExcel')}
            </button>
          )}
          <button className="btn btn-primary" onClick={() => setFormEmployee(null)}>
            {t('employees.addBtn')}
          </button>
        </div>
      </div>

      <div className="card">
        <div className="filters">
          <input
            type="text"
            placeholder={t('employees.searchPlaceholder')}
            value={keyword}
            onChange={(e) => {
              setKeyword(e.target.value);
              setPage(0);
            }}
          />
          <CustomSelect
            value={departmentId}
            disabled={isManager}
            ariaLabel={t('common.allDepartments')}
            options={[
              ...(!isManager ? [{ value: '', label: t('common.allDepartments') }] : []),
              ...departments.map((d) => ({ value: String(d.id), label: d.name })),
            ]}
            onChange={handleDepartmentChange}
          />
          <CustomSelect
            value={positionId}
            ariaLabel={t('common.allPositions')}
            options={[
              { value: '', label: t('common.allPositions') },
              ...positions.map((p) => ({ value: String(p.id), label: p.name })),
            ]}
            onChange={handlePositionChange}
          />
          <CustomSelect
            value={status}
            ariaLabel={t('common.allStatuses')}
            options={[
              { value: '', label: t('common.allStatuses') },
              { value: 'ACTIVE', label: t('common.active') },
              { value: 'RESIGNED', label: t('common.resigned') },
            ]}
            onChange={(val) => {
              setStatus(val as EmployeeStatus | '');
              setPage(0);
            }}
          />
          {isAdmin && (
            <CustomSelect
              value={roleFilter}
              ariaLabel={t('employees.allRoles')}
              options={[
                { value: '', label: t('employees.allRoles') },
                { value: 'ADMIN', label: t('role.ADMIN') },
                { value: 'MANAGER', label: t('role.MANAGER') },
                { value: 'EMPLOYEE', label: t('role.EMPLOYEE') },
              ]}
              onChange={(val) => {
                setRoleFilter(val as Role | '');
                setPage(0);
              }}
            />
          )}
        </div>
      </div>

      {error && <div className="alert-error">{error}</div>}

      {isAdmin &&
        adminAccounts.length > 0 &&
        (!roleFilter || roleFilter === 'ADMIN') && (
          <div className="admins-collapsible-bar">
            <button
              type="button"
              className="admins-toggle-btn"
              aria-expanded={adminsExpanded}
              onClick={() => setAdminsExpanded((prev) => !prev)}
            >
              <span>
                {t('employees.systemAdminsTitle')} ({adminAccounts.length})
              </span>
              <span aria-hidden="true">{adminsExpanded ? '▲' : '▼'}</span>
            </button>

            {adminsExpanded && (
              <div className="card system-admins-bar admins-collapsible-panel">
                <div className="system-admins-list">
                  {adminAccounts.map((acc) => (
                    <div key={acc.id} className="system-admin-chip">
                      <span className="system-admin-chip-code">{acc.username}</span>
                      <span>{acc.displayName}</span>
                      <span className="badge badge-role-admin">{t('role.ADMIN')}</span>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        )}

      <DataTableCard
        ariaLabel={t('employees.title')}
        scrollResetKey={`${page}-${pageSize}-${keyword}-${departmentId}-${positionId}-${status}-${roleFilter}-${sort?.field ?? ''}-${sort?.direction ?? ''}`}
        footer={
          <PaginationBar
            page={page}
            pageSize={pageSize}
            totalElements={totalElements}
            totalPages={totalPages}
            itemLabel={t('employees.unit')}
            loading={loading}
            onPageChange={setPage}
            onPageSizeChange={handlePageSizeChange}
          />
        }
      >
        <table>
          <thead>
              <tr>
                <SortableHeader label={t('employees.col.name')} field="fullName" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('employees.col.dept')} field="department.name" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('employees.col.email')} field="email" sort={sort} onSort={handleSort} />
                {isAdmin && (
                  <SortableHeader label={t('employees.col.role')} field="user.role" sort={sort} onSort={handleSort} />
                )}
                <SortableHeader label={t('employees.col.status')} field="status" sort={sort} onSort={handleSort} />
                <th>{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={isAdmin ? 6 : 5}>{t('common.loading')}</td>
                </tr>
              ) : employees.length === 0 ? (
                <tr>
                  <td colSpan={isAdmin ? 6 : 5}>
                    <EmptyState
                      title={t('employees.empty')}
                      description={t('employees.emptyDesc')}
                    />
                  </td>
                </tr>
              ) : (
                employees.map((emp) => {
                  const empRole: Role = emp.role ?? 'EMPLOYEE';
                  const roleBadgeClass =
                    empRole === 'ADMIN'
                      ? 'badge-role-admin'
                      : empRole === 'MANAGER'
                        ? 'badge-role-manager'
                        : 'badge-role-employee';
                  const isResigned = emp.status === 'RESIGNED';
                  const rowActions: RowActionItem[] = [
                    {
                      key: 'view',
                      label: `${t('common.view')}: ${emp.fullName}`,
                      icon: <EyeIcon />,
                      onClick: () => setDetailEmployee(emp),
                    },
                  ];
                  if (canEditEmployee(emp)) {
                    rowActions.push({
                      key: 'edit',
                      label: `${t('common.edit')}: ${emp.fullName}`,
                      icon: <PencilIcon />,
                      onClick: () => setFormEmployee(emp),
                    });
                  }
                  if (isAdmin && isResigned) {
                    rowActions.push({
                      key: 'restore',
                      label: `${t('employees.restoreBtn')}: ${emp.fullName}`,
                      icon: <RotateCcwIcon />,
                      variant: 'primary',
                      onClick: () => setStatusDialog({ employee: emp, action: 'RESTORE' }),
                    });
                  }
                  if (isAdmin && emp.status === 'ACTIVE' && emp.id !== user?.employeeId) {
                    rowActions.push({
                      key: 'resign',
                      label: `${t('common.resigned')}: ${emp.fullName}`,
                      icon: <UserMinusIcon />,
                      variant: 'danger',
                      onClick: () => setStatusDialog({ employee: emp, action: 'RESIGN' }),
                    });
                  }
                  return (
                    <tr key={emp.id} className={isResigned ? 'row-resigned' : undefined}>
                      <td>
                        <div className="employee-name-cell">
                          <ProfileAvatar name={emp.fullName} avatar={emp.avatar} size="sm" />
                          <div className="cell-stack">
                            <span className="cell-primary">{emp.fullName}</span>
                            <span className="cell-secondary">{emp.employeeCode}</span>
                          </div>
                        </div>
                      </td>
                      <td>
                        <div className="cell-stack">
                          <span className="cell-primary">{emp.departmentName}</span>
                          <span className="cell-secondary">{emp.positionName}</span>
                        </div>
                      </td>
                      <td>
                        <div className="cell-stack">
                          <span className="contact-line">
                            <span className="contact-icon" aria-hidden="true">
                              ✉
                            </span>
                            <span>{emp.email || '—'}</span>
                          </span>
                          <span className="cell-secondary contact-line">
                            <span className="contact-icon" aria-hidden="true">
                              ☎
                            </span>
                            <span>{emp.phone || '—'}</span>
                          </span>
                        </div>
                      </td>
                      {isAdmin && (
                        <td>
                          {empRole !== 'EMPLOYEE' ? (
                            <span className={`badge ${roleBadgeClass}`}>
                              {t(`role.${empRole}`)}
                            </span>
                          ) : (
                            <span className="cell-secondary">{t(`role.${empRole}`)}</span>
                          )}
                        </td>
                      )}
                      <td>
                        <span
                          className={`badge ${
                            emp.status === 'ACTIVE' ? 'badge-active' : 'badge-status-resigned'
                          }`}
                        >
                          {emp.status === 'ACTIVE' ? t('common.active') : t('common.resigned')}
                        </span>
                      </td>
                      <td>
                        <RowActions actions={rowActions} ariaLabel={t('common.actions')} />
                      </td>
                    </tr>
                  );
                })
              )}
          </tbody>
        </table>
      </DataTableCard>

      {detailEmployee && (
        <EmployeeDetailModal employee={detailEmployee} onClose={() => setDetailEmployee(null)} />
      )}

      {formEmployee !== undefined && user && (
        <EmployeeFormModal
          employee={formEmployee}
          departments={departments}
          positions={positions}
          currentUserRole={user.role}
          currentEmployeeId={user.employeeId}
          lockedDepartmentId={
            isManager && user.departmentId != null ? user.departmentId : undefined
          }
          onClose={() => setFormEmployee(undefined)}
          onSubmit={handleSave}
        />
      )}

      {importOpen && (
        <ExcelImportModal
          type="employees"
          title={t('employees.title')}
          onClose={() => setImportOpen(false)}
          onSuccess={async () => {
            await Promise.all([loadEmployees(), onRefreshMetadata()]);
          }}
        />
      )}

      <ConfirmDialog
        open={statusDialog !== null}
        title={
          statusDialog?.action === 'RESTORE'
            ? t('employees.confirmRestoreTitle')
            : t('employees.confirmResignTitle')
        }
        message={
          statusDialog
            ? statusDialog.action === 'RESTORE'
              ? t('employees.confirmRestore', { name: statusDialog.employee.fullName })
              : t('employees.confirmResign', { name: statusDialog.employee.fullName })
            : ''
        }
        targetLabel={
          statusDialog
            ? `${statusDialog.employee.fullName} (${statusDialog.employee.employeeCode})`
            : undefined
        }
        variant={statusDialog?.action === 'RESTORE' ? 'primary' : 'danger'}
        confirmLabel={
          statusDialog?.action === 'RESTORE' ? t('employees.restoreBtn') : t('common.resigned')
        }
        loading={statusUpdating}
        onConfirm={handleConfirmStatusChange}
        onCancel={() => setStatusDialog(null)}
      />
    </ListPageLayout>
  );
}
