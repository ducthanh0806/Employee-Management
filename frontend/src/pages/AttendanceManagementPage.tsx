import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  adjustAttendanceManual,
  fetchAttendanceSummary,
  fetchEmployeeMonthlyAttendance,
} from '../api/attendanceApi';
import { ApiException } from '../api/employeeApi';
import { AttendanceManualModal } from '../components/AttendanceManualModal';
import { MonthPicker } from '../components/CustomDatePicker';
import { CustomSelect } from '../components/CustomSelect';
import { DataTableCard, ListPageLayout } from '../components/DataTableCard';
import { EmptyState } from '../components/EmptyState';
import { ExcelImportModal } from '../components/ExcelImportModal';
import {
  AttendanceDaysTable,
  AttendanceSummaryCards,
  formatMinutesToHours,
} from '../components/AttendanceMonthlyView';
import { EyeIcon } from '../components/ActionIcons';
import { PaginationBar } from '../components/PaginationBar';
import { RowActions } from '../components/RowActions';
import { SortableHeader } from '../components/SortableHeader';
import { formatMonthYear } from '../utils/dateFormat';
import {
  DEFAULT_PAGE_SIZE,
  toggleSort,
  toSortParam,
  type SortState,
} from '../components/tableUtils';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import type {
  AttendanceDayDetail,
  AttendanceManualRequest,
  EmployeeAttendanceOverview,
  EmployeeMonthlyAttendance,
} from '../types/attendance';
import type { Department, EmployeeStatus } from '../types/employee';

function getCurrentMonthValue(): string {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
    month: '2-digit',
  }).formatToParts(new Date());
  const y = parts.find((p) => p.type === 'year')?.value ?? '2026';
  const m = parts.find((p) => p.type === 'month')?.value ?? '01';
  return `${y}-${m}`;
}

function getTodayIsoInVn(): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
  }).format(new Date());
}

interface AttendanceManagementPageProps {
  departments: Department[];
}

export function AttendanceManagementPage({ departments }: AttendanceManagementPageProps) {
  const { user } = useAuth();
  const { t } = useLanguage();
  const isAdmin = user?.role === 'ADMIN';
  const isManager = user?.role === 'MANAGER';

  const [monthValue, setMonthValue] = useState(getCurrentMonthValue);
  const [keyword, setKeyword] = useState('');
  const [departmentId, setDepartmentId] = useState(() =>
    isManager && user?.departmentId != null ? String(user.departmentId) : '',
  );
  const [status, setStatus] = useState<EmployeeStatus | ''>('');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [sort, setSort] = useState<SortState | null>({
    field: 'employeeCode',
    direction: 'asc',
  });

  const [rows, setRows] = useState<EmployeeAttendanceOverview[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [selectedMonthly, setSelectedMonthly] = useState<EmployeeMonthlyAttendance | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState<string | null>(null);
  const [adjustingDay, setAdjustingDay] = useState<AttendanceDayDetail | null>(null);
  const [importOpen, setImportOpen] = useState(false);

  const [yearStr, monthStr] = monthValue.split('-');
  const year = Number(yearStr);
  const month = Number(monthStr);

  const effectiveDeptId =
    isManager && user?.departmentId != null ? String(user.departmentId) : departmentId;

  const loadSummary = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const parsedDeptId = effectiveDeptId ? Number(effectiveDeptId) : undefined;
      const res = await fetchAttendanceSummary({
        year,
        month,
        keyword,
        departmentId: parsedDeptId && !Number.isNaN(parsedDeptId) ? parsedDeptId : undefined,
        status: status || undefined,
        page,
        size: pageSize,
        sort: toSortParam(sort, 'employeeCode,asc'),
      });
      if (res.totalPages > 0 && page >= res.totalPages) {
        setPage(res.totalPages - 1);
        return;
      }
      setRows(res.content);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(
        err instanceof ApiException ? err.message : t('attendance.summaryLoadError'),
      );
    } finally {
      setLoading(false);
    }
  }, [year, month, keyword, effectiveDeptId, status, page, pageSize, sort, t]);

  useEffect(() => {
    loadSummary();
  }, [loadSummary]);

  const handleSort = (field: string) => {
    setSort((prev) => toggleSort(prev, field));
    setPage(0);
  };

  const handlePageSizeChange = (nextSize: number) => {
    setPageSize(nextSize);
    setPage(0);
  };

  const openEmployeeDetail = async (employeeId: number) => {
    setDetailLoading(true);
    setDetailError(null);
    try {
      const data = await fetchEmployeeMonthlyAttendance(employeeId, year, month);
      setSelectedMonthly(data);
    } catch (err) {
      setDetailError(
        err instanceof ApiException ? err.message : t('attendance.detailLoadError'),
      );
    } finally {
      setDetailLoading(false);
    }
  };

  const handleManualSubmit = async (payload: AttendanceManualRequest) => {
    await adjustAttendanceManual(payload);
    setAdjustingDay(null);
    if (selectedMonthly) {
      await Promise.all([openEmployeeDetail(selectedMonthly.employeeId), loadSummary()]);
    } else {
      await loadSummary();
    }
  };

  useEffect(() => {
    if (!selectedMonthly && !adjustingDay) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return;
      if (adjustingDay) {
        setAdjustingDay(null);
      } else if (!detailLoading) {
        setSelectedMonthly(null);
      }
    };
    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [selectedMonthly, adjustingDay, detailLoading]);

  const canAdjustSelectedEmployee =
    selectedMonthly !== null &&
    (isAdmin ||
      (isManager &&
        selectedMonthly.employeeStatus === 'ACTIVE' &&
        (selectedMonthly.employeeRole === null || selectedMonthly.employeeRole === 'EMPLOYEE')));

  const pageStats = useMemo(() => {
    let totalWorkedDays = 0;
    let lateAlertCount = 0;
    let absentAlertCount = 0;
    for (const row of rows) {
      totalWorkedDays += row.summary.workedDays;
      if (row.summary.lateDays >= 3) lateAlertCount += 1;
      if (row.summary.absentDays > 0) absentAlertCount += 1;
    }
    return { totalWorkedDays, lateAlertCount, absentAlertCount };
  }, [rows]);

  return (
    <ListPageLayout>
      <div className="header">
        <h1>
          {t('attendance.mgmtTitle')}
          {isManager && user ? ` — ${user.departmentName}` : ''}
        </h1>
        <button
          type="button"
          className="btn btn-secondary"
          onClick={() => setImportOpen(true)}
        >
          {t('common.importExcel')}
        </button>
      </div>

      <div className="card">
        <div className="filters">
          <MonthPicker
            value={monthValue}
            ariaLabel={t('common.month')}
            onChange={(val) => {
              if (val) {
                setMonthValue(val);
                setPage(0);
                setSelectedMonthly(null);
              }
            }}
          />
          <input
            type="text"
            placeholder={t('attendance.searchPlaceholder')}
            value={keyword}
            onChange={(e) => {
              setKeyword(e.target.value);
              setPage(0);
            }}
          />
          <CustomSelect
            value={effectiveDeptId}
            disabled={isManager}
            ariaLabel={t('common.allDepartments')}
            options={[
              ...(!isManager ? [{ value: '', label: t('common.allDepartments') }] : []),
              ...departments.map((d) => ({ value: String(d.id), label: d.name })),
            ]}
            onChange={(val) => {
              setDepartmentId(val);
              setPage(0);
            }}
          />
          <CustomSelect
            value={status}
            ariaLabel={t('attendance.allEmpStatuses')}
            options={[
              { value: '', label: t('attendance.allEmpStatuses') },
              { value: 'ACTIVE', label: t('common.active') },
              { value: 'RESIGNED', label: t('common.resigned') },
            ]}
            onChange={(val) => {
              setStatus(val as EmployeeStatus | '');
              setPage(0);
            }}
          />
        </div>
      </div>

      {error && <div className="alert-error">{error}</div>}
      {detailError && <div className="alert-error">{detailError}</div>}

      <div className="summary-strip">
        <div className="summary-strip-card">
          <span className="summary-strip-label">{t('attendance.summary.totalEmployees')}</span>
          <strong className="summary-strip-value">
            {rows.length} / {totalElements}
          </strong>
        </div>
        <div className="summary-strip-card">
          <span className="summary-strip-label">{t('attendance.summary.totalWorkedDays')}</span>
          <strong className="summary-strip-value">{pageStats.totalWorkedDays}</strong>
        </div>
        <div className="summary-strip-card">
          <span className="summary-strip-label">{t('attendance.summary.lateAlerts')}</span>
          <strong
            className={`summary-strip-value${pageStats.lateAlertCount > 0 ? ' is-warning' : ''}`}
          >
            {pageStats.lateAlertCount}
          </strong>
        </div>
        <div className="summary-strip-card">
          <span className="summary-strip-label">{t('attendance.summary.absentAlerts')}</span>
          <strong
            className={`summary-strip-value${pageStats.absentAlertCount > 0 ? ' is-danger' : ''}`}
          >
            {pageStats.absentAlertCount}
          </strong>
        </div>
      </div>

      <DataTableCard
        ariaLabel={t('attendance.mgmtTitle')}
        stickyFirstCol
        scrollResetKey={`${page}-${pageSize}-${monthValue}-${keyword}-${effectiveDeptId}-${status}-${sort?.field ?? ''}-${sort?.direction ?? ''}`}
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
        <table className="table-tabular">
          <thead>
              <tr>
                <SortableHeader label={t('attendance.col.fullName')} field="fullName" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('attendance.col.empStatus')} field="status" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('attendance.card.workedStandard')} field="workedDays" sort={sort} onSort={handleSort} className="col-num" />
                <SortableHeader label={t('attendance.card.onTime')} field="presentOnTimeDays" sort={sort} onSort={handleSort} className="col-num" />
                <SortableHeader label={`${t('attendance.card.late')} / ${t('attendance.card.early')}`} field="lateDays" sort={sort} onSort={handleSort} className="col-num" />
                <SortableHeader label={t('attendance.card.absent')} field="absentDays" sort={sort} onSort={handleSort} className="col-num" />
                <SortableHeader label={t('attendance.col.totalHours')} field="totalWorkMinutes" sort={sort} onSort={handleSort} className="col-num" />
                <th>{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={8}>{t('common.loading')}</td>
                </tr>
              ) : rows.length === 0 ? (
                <tr>
                  <td colSpan={8}>
                    <EmptyState
                      title={t('attendance.noEmployees')}
                      description={t('attendance.noEmployeesDesc')}
                    />
                  </td>
                </tr>
              ) : (
                rows.map((row) => {
                  const hasAbsentAlert = row.summary.absentDays > 0;
                  const hasLateAlert = row.summary.lateDays >= 3;
                  const rowClass = hasAbsentAlert
                    ? 'row-alert-danger'
                    : hasLateAlert
                      ? 'row-alert-warning'
                      : row.employeeStatus === 'RESIGNED'
                        ? 'row-resigned'
                        : undefined;
                  return (
                    <tr key={row.employeeId} className={rowClass}>
                      <td>
                        <div className="cell-stack">
                          <span className="cell-primary">{row.fullName}</span>
                          <span className="cell-secondary">
                            {row.employeeCode} · {row.departmentName}
                          </span>
                        </div>
                      </td>
                      <td>
                        <span
                          className={`badge ${
                            row.employeeStatus === 'ACTIVE' ? 'badge-active' : 'badge-status-resigned'
                          }`}
                        >
                          {row.employeeStatus === 'ACTIVE' ? t('common.active') : t('common.resigned')}
                        </span>
                      </td>
                      <td className="col-num">
                        <div className="cell-stack">
                          <span className="cell-nowrap cell-metric-num">
                            {row.summary.workedDays} / {row.summary.standardWorkingDays}
                          </span>
                          {row.summary.weekendWorkDays > 0 && (
                            <span className="cell-secondary cell-nowrap">
                              {t('attendance.col.weekend')}: {row.summary.weekendWorkDays}
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="cell-nowrap col-num">{row.summary.presentOnTimeDays}</td>
                      <td className="col-num">
                        <div className="cell-stack">
                          <span
                            className={`cell-nowrap cell-metric-num${
                              hasLateAlert ? ' is-warning' : ''
                            }`}
                          >
                            {row.summary.lateDays} / {row.summary.earlyLeaveDays}
                          </span>
                          <span className="cell-secondary cell-nowrap">
                            {row.summary.totalLateMinutes}p · {row.summary.totalEarlyLeaveMinutes}p
                          </span>
                        </div>
                      </td>
                      <td className="cell-nowrap col-num">
                        <span
                          className={`cell-metric-num${hasAbsentAlert ? ' is-danger' : ''}`}
                        >
                          {row.summary.absentDays}
                        </span>
                      </td>
                      <td className="col-num">
                        <div className="cell-stack">
                          <span className="cell-nowrap">
                            {formatMinutesToHours(row.summary.totalWorkMinutes)}
                          </span>
                          {row.summary.totalOvertimeMinutes > 0 && (
                            <span className="cell-secondary cell-nowrap">
                              OT: {formatMinutesToHours(row.summary.totalOvertimeMinutes)}
                            </span>
                          )}
                        </div>
                      </td>
                      <td>
                        <RowActions
                          ariaLabel={t('common.actions')}
                          actions={[
                            {
                              key: 'detail',
                              label: `${t('attendance.detailBtn')}: ${row.fullName} (${formatMonthYear(year, month)})`,
                              icon: <EyeIcon />,
                              onClick: () => openEmployeeDetail(row.employeeId),
                            },
                          ]}
                        />
                      </td>
                    </tr>
                  );
                })
              )}
          </tbody>
        </table>
      </DataTableCard>

      {(detailLoading || selectedMonthly) && (
        <div
          className="modal-backdrop"
          onClick={() => {
            if (!detailLoading && !adjustingDay) {
              setSelectedMonthly(null);
            }
          }}
        >
          <div
            className="modal modal-xl"
            role="dialog"
            aria-modal="true"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="modal-header">
              <h2>
                {selectedMonthly
                  ? t('attendance.detailTitle', {
                      month: selectedMonthly.month,
                      year: selectedMonthly.year,
                      name: selectedMonthly.fullName,
                      code: selectedMonthly.employeeCode,
                    })
                  : t('attendance.loadingDetail')}
              </h2>
              <button
                type="button"
                className="modal-close-btn"
                onClick={() => setSelectedMonthly(null)}
                aria-label={t('attendance.closeDetail')}
                title={t('attendance.closeDetail')}
              >
                ×
              </button>
            </div>

            {detailLoading ? (
              <p className="helper-note">{t('attendance.loadingDetail')}</p>
            ) : (
              selectedMonthly && (
                <>
                  <AttendanceSummaryCards summary={selectedMonthly.summary} />

                  <AttendanceDaysTable
                    key={`${selectedMonthly.employeeId}-${selectedMonthly.year}-${selectedMonthly.month}`}
                    days={selectedMonthly.days}
                    hireDate={selectedMonthly.hireDate}
                    todayIso={getTodayIsoInVn()}
                    canAdjust={canAdjustSelectedEmployee}
                    onAdjust={(day) => setAdjustingDay(day)}
                  />
                </>
              )
            )}
          </div>
        </div>
      )}

      {selectedMonthly && adjustingDay && (
        <AttendanceManualModal
          employeeId={selectedMonthly.employeeId}
          employeeName={selectedMonthly.fullName}
          employeeCode={selectedMonthly.employeeCode}
          day={adjustingDay}
          onClose={() => setAdjustingDay(null)}
          onSubmit={handleManualSubmit}
        />
      )}

      {importOpen && (
        <ExcelImportModal
          type="attendance"
          title={t('attendance.mgmtTitle')}
          onClose={() => setImportOpen(false)}
          onSuccess={loadSummary}
        />
      )}
    </ListPageLayout>
  );
}
