import { useCallback, useEffect, useMemo, useState } from 'react';
import { ApiException } from '../api/employeeApi';
import { emitNotificationsRefresh } from '../api/notificationApi';
import {
  calculatePayroll,
  fetchPayrolls,
  finalizePayroll,
  updatePayroll,
} from '../api/payrollApi';
import { formatMinutesToHours } from '../components/AttendanceMonthlyView';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { MonthPicker } from '../components/CustomDatePicker';
import { CustomSelect } from '../components/CustomSelect';
import { DataTableCard, ListPageLayout } from '../components/DataTableCard';
import { EmptyState } from '../components/EmptyState';
import { ExcelImportModal } from '../components/ExcelImportModal';
import { PaginationBar } from '../components/PaginationBar';
import { PayrollEditModal } from '../components/PayrollEditModal';
import { LockIcon, PencilIcon } from '../components/ActionIcons';
import { RowActions } from '../components/RowActions';
import { SortableHeader } from '../components/SortableHeader';
import { formatMonthYear } from '../utils/dateFormat';
import {
  getNonZeroPayrollAllowanceParts,
  getNonZeroPayrollLeaveParts,
} from '../utils/payrollFormat';
import {
  DEFAULT_PAGE_SIZE,
  toggleSort,
  toSortParam,
  type SortState,
} from '../components/tableUtils';
import { useLanguage } from '../context/LanguageContext';
import type { Department } from '../types/employee';
import {
  formatVnd,
  type PayrollRecord,
  type PayrollStatus,
  type PayrollUpdateRequest,
} from '../types/payroll';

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

const MONTH_NOTICE_STORAGE_PREFIX = 'payroll_month_notice_dismissed_';

function readMonthNoticeDismissed(monthKey: string): boolean {
  try {
    return sessionStorage.getItem(`${MONTH_NOTICE_STORAGE_PREFIX}${monthKey}`) === '1';
  } catch {
    return false;
  }
}

function writeMonthNoticeDismissed(monthKey: string): void {
  try {
    sessionStorage.setItem(`${MONTH_NOTICE_STORAGE_PREFIX}${monthKey}`, '1');
  } catch {
    // Ignore storage errors
  }
}

interface PayrollManagementPageProps {
  departments: Department[];
}

export function PayrollManagementPage({ departments }: PayrollManagementPageProps) {
  const { t } = useLanguage();
  const currentMonthValue = getCurrentMonthValue();

  const [monthValue, setMonthValue] = useState(currentMonthValue);
  const [keyword, setKeyword] = useState('');
  const [departmentId, setDepartmentId] = useState('');
  const [statusFilter, setStatusFilter] = useState<PayrollStatus | ''>('');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [sort, setSort] = useState<SortState | null>({
    field: 'employee.employeeCode',
    direction: 'asc',
  });

  const [rows, setRows] = useState<PayrollRecord[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [calculating, setCalculating] = useState(false);
  const [finalizingId, setFinalizingId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  const [editingRecord, setEditingRecord] = useState<PayrollRecord | null>(null);
  const [finalizeTarget, setFinalizeTarget] = useState<PayrollRecord | null>(null);
  const [importOpen, setImportOpen] = useState(false);
  const [noticeDismissed, setNoticeDismissed] = useState<boolean>(() =>
    readMonthNoticeDismissed(currentMonthValue),
  );

  const [yearStr, monthStr] = monthValue.split('-');
  const year = Number(yearStr);
  const month = Number(monthStr);
  const isSelectedMonthEnded = monthValue < currentMonthValue;

  const loadPayrolls = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const parsedDeptId = departmentId ? Number(departmentId) : undefined;
      const res = await fetchPayrolls({
        year,
        month,
        keyword,
        departmentId: parsedDeptId && !Number.isNaN(parsedDeptId) ? parsedDeptId : undefined,
        status: statusFilter || undefined,
        page,
        size: pageSize,
        sort: toSortParam(sort, 'employee.employeeCode,asc'),
      });
      if (res.totalPages > 0 && page >= res.totalPages) {
        setPage(res.totalPages - 1);
        return;
      }
      setRows(res.content);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(err instanceof ApiException ? err.message : 'Không thể tải bảng lương.');
    } finally {
      setLoading(false);
    }
  }, [year, month, keyword, departmentId, statusFilter, page, pageSize, sort]);

  useEffect(() => {
    loadPayrolls();
  }, [loadPayrolls]);

  const handleSort = (field: string) => {
    setSort((prev) => toggleSort(prev, field));
    setPage(0);
  };

  const handlePageSizeChange = (nextSize: number) => {
    setPageSize(nextSize);
    setPage(0);
  };

  const handleMonthChange = (nextMonth: string) => {
    if (!nextMonth) return;
    if (nextMonth > currentMonthValue) {
      setError('Không thể chọn tháng trong tương lai.');
      return;
    }
    setError(null);
    setSuccessMsg(null);
    setMonthValue(nextMonth);
    setNoticeDismissed(readMonthNoticeDismissed(nextMonth));
    setPage(0);
  };

  const handleDismissMonthNotice = () => {
    setNoticeDismissed(true);
    writeMonthNoticeDismissed(monthValue);
  };

  const handleCalculate = async () => {
    if (monthValue > currentMonthValue) {
      setError('Không thể tính lương cho tháng trong tương lai.');
      return;
    }
    setCalculating(true);
    setError(null);
    setSuccessMsg(null);
    try {
      const res = await calculatePayroll(year, month);
      setSuccessMsg(
        `Đã tính lương ${formatMonthYear(res.year, res.month)}: ${res.calculatedCount} bản ghi được tính/cập nhật, ${res.skippedFinalizedCount} bản ghi đã chốt được bỏ qua.`,
      );
      setPage(0);
      await loadPayrolls();
    } catch (err) {
      setError(err instanceof ApiException ? err.message : 'Không thể tính bảng lương.');
    } finally {
      setCalculating(false);
    }
  };

  const handleEditSave = async (id: number, payload: PayrollUpdateRequest) => {
    await updatePayroll(id, payload);
    setEditingRecord(null);
    setSuccessMsg('Đã cập nhật phụ cấp / thưởng / khấu trừ.');
    await loadPayrolls();
  };

  const handleConfirmFinalize = async () => {
    if (!finalizeTarget) return;
    const record = finalizeTarget;
    const recordMonthValue = `${record.year}-${String(record.month).padStart(2, '0')}`;
    if (recordMonthValue >= currentMonthValue) {
      setError(`Chỉ được chốt bảng lương sau khi kết thúc tháng ${formatMonthYear(record.year, record.month)}.`);
      setFinalizeTarget(null);
      return;
    }
    setFinalizingId(record.id);
    setError(null);
    setSuccessMsg(null);
    try {
      await finalizePayroll(record.id);
      setSuccessMsg(
        `Đã chốt bảng lương ${formatMonthYear(record.year, record.month)} cho ${record.employeeName}.`,
      );
      setFinalizeTarget(null);
      emitNotificationsRefresh();
      await loadPayrolls();
    } catch (err) {
      setError(err instanceof ApiException ? err.message : 'Không thể chốt bảng lương.');
    } finally {
      setFinalizingId(null);
    }
  };

  const pageTotals = useMemo(() => {
    let grossTotal = 0;
    let otTotal = 0;
    let netTotal = 0;
    let finalizedCount = 0;
    let draftCount = 0;
    for (const r of rows) {
      grossTotal += r.grossPay;
      otTotal += r.overtimePay;
      netTotal += r.netPay;
      if (r.status === 'FINALIZED') {
        finalizedCount += 1;
      } else {
        draftCount += 1;
      }
    }
    return { grossTotal, otTotal, netTotal, finalizedCount, draftCount };
  }, [rows]);

  return (
    <ListPageLayout>
      <div className="header">
        <h1>{t('payroll.mgmtTitle')}</h1>
        <div className="actions">
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => setImportOpen(true)}
          >
            {t('common.importExcel')}
          </button>
          <button
            type="button"
            className="btn btn-primary"
            disabled={calculating}
            onClick={handleCalculate}
          >
            {calculating ? t('payroll.calculating') : t('payroll.calculateBtn', { month, year })}
          </button>
        </div>
      </div>

      <div className="card">
        <div className="filters">
          <MonthPicker
            value={monthValue}
            max={currentMonthValue}
            ariaLabel={t('common.month')}
            onChange={handleMonthChange}
          />
          <input
            type="text"
            placeholder={t('leave.searchPlaceholder')}
            value={keyword}
            onChange={(e) => {
              setKeyword(e.target.value);
              setPage(0);
            }}
          />
          <CustomSelect
            value={departmentId}
            ariaLabel={t('common.allDepartments')}
            options={[
              { value: '', label: t('common.allDepartments') },
              ...departments.map((d) => ({ value: String(d.id), label: d.name })),
            ]}
            onChange={(val) => {
              setDepartmentId(val);
              setPage(0);
            }}
          />
          <CustomSelect
            value={statusFilter}
            ariaLabel={t('payroll.allStatuses')}
            options={[
              { value: '', label: t('payroll.allStatuses') },
              { value: 'DRAFT', label: t('payroll.statusDraft') },
              { value: 'FINALIZED', label: t('payroll.statusFinalized') },
            ]}
            onChange={(val) => {
              setStatusFilter(val as PayrollStatus | '');
              setPage(0);
            }}
          />
        </div>
      </div>

      {!isSelectedMonthEnded && !noticeDismissed && (
        <div className="callout-warning callout-warning-slim" role="status">
          <svg
            className="callout-warning-icon"
            width="16"
            height="16"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="2"
            aria-hidden="true"
          >
            <circle cx="12" cy="12" r="10" />
            <line x1="12" y1="8" x2="12" y2="12" />
            <line x1="12" y1="16" x2="12.01" y2="16" />
          </svg>
          <span className="callout-warning-text">
            {t('payroll.monthNotEnded', { month, year })}
          </span>
          <button
            type="button"
            className="callout-warning-close"
            aria-label={t('common.close')}
            title={t('common.close')}
            onClick={handleDismissMonthNotice}
          >
            ×
          </button>
        </div>
      )}

      {error && <div className="alert-error">{error}</div>}
      {successMsg && <div className="alert-success">{successMsg}</div>}

      {rows.length > 0 && (
        <div className="summary-strip">
          <div className="summary-strip-card">
            <span className="summary-strip-label">{t('payroll.summary.netTotal')}</span>
            <strong className="summary-strip-value">{formatVnd(pageTotals.netTotal)}</strong>
          </div>
          <div className="summary-strip-card">
            <div className="summary-strip-header">
              <span className="summary-strip-label">{t('payroll.summary.grossTotal')}</span>
              <span className="summary-strip-meta">OT: {formatVnd(pageTotals.otTotal)}</span>
            </div>
            <strong className="summary-strip-value">{formatVnd(pageTotals.grossTotal)}</strong>
          </div>
          <div className="summary-strip-card">
            <span className="summary-strip-label">{t('payroll.summary.finalizedCount')}</span>
            <strong className="summary-strip-value">
              {pageTotals.finalizedCount} / {pageTotals.draftCount}
            </strong>
          </div>
        </div>
      )}

      <DataTableCard
        ariaLabel={t('payroll.mgmtTitle')}
        stickyFirstCol
        scrollResetKey={`${page}-${pageSize}-${monthValue}-${keyword}-${departmentId}-${statusFilter}-${sort?.field ?? ''}-${sort?.direction ?? ''}`}
        footer={
          <PaginationBar
            page={page}
            pageSize={pageSize}
            totalElements={totalElements}
            totalPages={totalPages}
            itemLabel={t('payroll.unitRecord')}
            loading={loading}
            onPageChange={setPage}
            onPageSizeChange={handlePageSizeChange}
          />
        }
      >
        <table className="table-tabular payroll-table">
          <thead>
              <tr>
                <SortableHeader label={t('attendance.col.fullName')} field="employee.fullName" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('payroll.paidHours')} field="paidRegularMinutes" sort={sort} onSort={handleSort} className="col-num" />
                <SortableHeader label={t('payroll.holidays')} field="holidayDays" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('payroll.hourlySalary')} field="grossPay" sort={sort} onSort={handleSort} className="col-num" />
                <SortableHeader label={t('payroll.allowance')} field="allowance" sort={sort} onSort={handleSort} className="col-num" />
                <SortableHeader label={t('payroll.netPay')} field="netPay" sort={sort} onSort={handleSort} className="col-num" />
                <SortableHeader label={t('attendance.col.status')} field="status" sort={sort} onSort={handleSort} />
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
                      title={t('payroll.emptyMgmt', { month, year })}
                      description={t('payroll.emptyMgmtDesc')}
                    />
                  </td>
                </tr>
              ) : (
                <>
                  {rows.map((row) => {
                    const isFinalized = row.status === 'FINALIZED';
                    const rowMonthValue = `${row.year}-${String(row.month).padStart(2, '0')}`;
                    const isBeforeMonthEnd = rowMonthValue >= currentMonthValue;
                    const leaveParts = getNonZeroPayrollLeaveParts({
                      holidayDays: row.holidayDays,
                      paidLeaveMinutes: row.paidLeaveMinutes,
                      unpaidLeaveDays: row.unpaidLeaveDays,
                    });
                    const allowanceParts = getNonZeroPayrollAllowanceParts({
                      allowance: row.allowance,
                      bonus: row.bonus,
                      deduction: row.deduction,
                    });
                    const disabledReason = isBeforeMonthEnd
                      ? t('payroll.finalizeDisabledReason', {
                          month: row.month,
                          year: row.year,
                        })
                      : undefined;

                    return (
                      <tr key={row.id}>
                        <td>
                          <div className="cell-stack">
                            <span className="cell-primary">{row.employeeName}</span>
                            <span className="cell-secondary">{row.employeeCode}</span>
                          </div>
                        </td>
                        <td className="col-num">
                          <div className="cell-stack">
                            <span className="cell-nowrap">
                              {formatMinutesToHours(row.paidRegularMinutes)} /{' '}
                              {formatMinutesToHours(row.standardWorkingMinutes)}
                            </span>
                            <span className="cell-secondary cell-nowrap">
                              OT: {formatMinutesToHours(row.overtimeMinutes)}
                            </span>
                          </div>
                        </td>
                        <td>
                          {leaveParts.length === 0 ? (
                            <span className="cell-secondary">—</span>
                          ) : (
                            <div className="cell-stack">
                              {leaveParts.map((part) => (
                                <span key={part.key} className="cell-secondary cell-nowrap">
                                  {t(`payroll.${part.key}`)}:{' '}
                                  {part.key === 'paidLeave'
                                    ? formatMinutesToHours(part.value)
                                    : part.value}
                                </span>
                              ))}
                            </div>
                          )}
                        </td>
                        <td className="col-num">
                          <div className="cell-stack">
                            <span className="cell-primary cell-nowrap">{formatVnd(row.grossPay)}</span>
                            <span className="cell-secondary cell-nowrap">
                              OT: {formatVnd(row.overtimePay)}
                            </span>
                          </div>
                        </td>
                        <td className="col-num">
                          {allowanceParts.length === 0 ? (
                            <span className="cell-secondary">—</span>
                          ) : (
                            <div className="cell-stack">
                              {allowanceParts.map((part) => (
                                <span
                                  key={part.key}
                                  className={`${
                                    part.key === 'deduction' ? 'cell-secondary ' : ''
                                  }cell-nowrap`}
                                >
                                  {t(`payroll.${part.key}`)}: {formatVnd(part.value)}
                                </span>
                              ))}
                            </div>
                          )}
                        </td>
                        <td className="cell-nowrap col-num">
                          <strong>{formatVnd(row.netPay)}</strong>
                        </td>
                        <td>
                          <span
                            className={`badge ${isFinalized ? 'badge-active' : 'badge-warning'}`}
                          >
                            {isFinalized ? t('payroll.finalizedBadge') : t('payroll.draftBadge')}
                          </span>
                        </td>
                        <td>
                          {isFinalized ? (
                            <span className="cell-secondary">{t('payroll.locked')}</span>
                          ) : (
                            <RowActions
                              ariaLabel={t('common.actions')}
                              actions={[
                                {
                                  key: 'edit',
                                  label: `${t('common.edit')}: ${row.employeeName}`,
                                  icon: <PencilIcon />,
                                  onClick: () => setEditingRecord(row),
                                },
                                {
                                  key: 'finalize',
                                  label:
                                    finalizingId === row.id
                                      ? t('payroll.finalizing')
                                      : `${t('payroll.finalizeBtn')}: ${row.employeeName}`,
                                  icon: <LockIcon />,
                                  variant: 'primary',
                                  disabled: finalizingId === row.id || isBeforeMonthEnd,
                                  disabledReason,
                                  onClick: () => setFinalizeTarget(row),
                                },
                              ]}
                            />
                          )}
                        </td>
                      </tr>
                    );
                  })}
                  <tr className="table-summary-row">
                    <td colSpan={3}>{t('payroll.summary.scopeNote')}</td>
                    <td className="col-num cell-nowrap">{formatVnd(pageTotals.grossTotal)}</td>
                    <td />
                    <td className="col-num cell-nowrap">{formatVnd(pageTotals.netTotal)}</td>
                    <td colSpan={2} />
                  </tr>
                </>
              )}
          </tbody>
        </table>
      </DataTableCard>

      {editingRecord && (
        <PayrollEditModal
          record={editingRecord}
          onClose={() => setEditingRecord(null)}
          onSubmit={handleEditSave}
        />
      )}

      {importOpen && (
        <ExcelImportModal
          type="payroll"
          title={t('payroll.mgmtTitle')}
          onClose={() => setImportOpen(false)}
          onSuccess={loadPayrolls}
        />
      )}

      <ConfirmDialog
        open={finalizeTarget !== null}
        title={t('payroll.confirmFinalizeTitle')}
        message={
          finalizeTarget
            ? t('payroll.confirmFinalize', {
                month: finalizeTarget.month,
                year: finalizeTarget.year,
                name: finalizeTarget.employeeName,
                code: finalizeTarget.employeeCode,
              })
            : ''
        }
        targetLabel={
          finalizeTarget
            ? `${finalizeTarget.employeeName} (${finalizeTarget.employeeCode}) · ${formatMonthYear(finalizeTarget.year, finalizeTarget.month)} · ${formatVnd(finalizeTarget.netPay)}`
            : undefined
        }
        confirmLabel={t('payroll.finalizeBtn')}
        variant="primary"
        loading={finalizingId !== null}
        onConfirm={handleConfirmFinalize}
        onCancel={() => setFinalizeTarget(null)}
      />
    </ListPageLayout>
  );
}
