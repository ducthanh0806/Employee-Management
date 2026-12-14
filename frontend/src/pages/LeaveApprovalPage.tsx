import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { ApiException } from '../api/employeeApi';
import {
  approveLeaveRequest,
  bulkApproveLeaveRequests,
  cancelLeaveRequest,
  fetchLeavesForApproval,
  rejectLeaveRequest,
} from '../api/leaveApi';
import { emitNotificationsRefresh } from '../api/notificationApi';
import { ConfirmDialog } from '../components/ConfirmDialog';
import {
  formatLeaveMinutes,
  formatLeaveRange,
  getCurrentTimeHmInVn,
  getLeaveStatusBadgeClass,
  getTodayIsoInVn,
} from '../components/LeaveHelpers';
import { CustomSelect } from '../components/CustomSelect';
import { DataTableCard, ListPageLayout } from '../components/DataTableCard';
import { EmptyState } from '../components/EmptyState';
import { PaginationBar } from '../components/PaginationBar';
import { BanIcon, CheckIcon, XIcon } from '../components/ActionIcons';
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
import type { Department } from '../types/employee';
import type { LeaveRequestItem, LeaveStatus, LeaveType } from '../types/leave';
import {
  getBulkApproveGuardState,
  MAX_BULK_APPROVE_COUNT,
} from '../utils/bulkApproveGuard';

interface LeaveApprovalPageProps {
  departments: Department[];
}

interface ReviewModalState {
  item: LeaveRequestItem;
  action: 'APPROVE' | 'REJECT';
}

export function LeaveApprovalPage({ departments }: LeaveApprovalPageProps) {
  const { user } = useAuth();
  const { t } = useLanguage();
  const isAdmin = user?.role === 'ADMIN';
  const isManager = user?.role === 'MANAGER';
  const todayIso = getTodayIsoInVn();
  const currentTimeHm = getCurrentTimeHmInVn();

  const [departmentId, setDepartmentId] = useState(() =>
    isManager && user?.departmentId != null ? String(user.departmentId) : '',
  );
  const [status, setStatus] = useState<LeaveStatus | ''>('PENDING');
  const [leaveType, setLeaveType] = useState<LeaveType | ''>('');
  const [keyword, setKeyword] = useState('');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [sort, setSort] = useState<SortState | null>(null);

  const [rows, setRows] = useState<LeaveRequestItem[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  const [reviewModal, setReviewModal] = useState<ReviewModalState | null>(null);
  const [reviewNote, setReviewNote] = useState('');
  const [reviewError, setReviewError] = useState<string | null>(null);
  const [actionLoading, setActionLoading] = useState(false);
  const [selectedIds, setSelectedIds] = useState<number[]>([]);
  const [bulkNotice, setBulkNotice] = useState<string | null>(null);
  const [bulkApproving, setBulkApproving] = useState(false);
  const [bulkConfirmOpen, setBulkConfirmOpen] = useState(false);
  const [revokeTarget, setRevokeTarget] = useState<LeaveRequestItem | null>(null);

  const bulkGuard = getBulkApproveGuardState(selectedIds.length);

  const effectiveDeptId =
    isManager && user?.departmentId != null ? String(user.departmentId) : departmentId;

  const loadLeaves = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const parsedDeptId = effectiveDeptId ? Number(effectiveDeptId) : undefined;
      const res = await fetchLeavesForApproval({
        departmentId: parsedDeptId && !Number.isNaN(parsedDeptId) ? parsedDeptId : undefined,
        status: status || undefined,
        leaveType: leaveType || undefined,
        keyword,
        page,
        size: pageSize,
        sort: toSortParam(sort, 'createdAt,desc'),
      });
      if (res.totalPages > 0 && page >= res.totalPages) {
        setPage(res.totalPages - 1);
        return;
      }
      setRows(res.content);
      setSelectedIds([]);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(
        err instanceof ApiException ? err.message : 'Không thể tải danh sách đơn nghỉ phép.',
      );
    } finally {
      setLoading(false);
    }
  }, [effectiveDeptId, status, leaveType, keyword, page, pageSize, sort]);

  useEffect(() => {
    loadLeaves();
  }, [loadLeaves]);

  const handleSort = (field: string) => {
    setSort((prev) => toggleSort(prev, field));
    setPage(0);
  };

  const handlePageSizeChange = (nextSize: number) => {
    setPageSize(nextSize);
    setPage(0);
  };

  const canReviewItem = (item: LeaveRequestItem): boolean => {
    if (item.status !== 'PENDING' || !user) {
      return false;
    }
    if (item.employeeId === user.employeeId) {
      return false;
    }
    if (isAdmin) {
      return true;
    }
    if (isManager) {
      return (
        item.departmentId === user.departmentId &&
        (item.employeeRole === null || item.employeeRole === 'EMPLOYEE')
      );
    }
    return false;
  };

  const canCancelApprovedItem = (item: LeaveRequestItem): boolean => {
    if (item.status !== 'APPROVED' || !user) {
      return false;
    }
    const beforeStart =
      item.durationType === 'HOURLY'
        ? item.startDate > todayIso ||
          (item.startDate === todayIso && !!item.startTime && currentTimeHm < item.startTime.slice(0, 5))
        : item.startDate > todayIso;
    if (!beforeStart) {
      return false;
    }
    if (isAdmin) {
      return true;
    }
    if (isManager) {
      return (
        item.departmentId === user.departmentId &&
        (item.employeeRole === null || item.employeeRole === 'EMPLOYEE')
      );
    }
    return false;
  };

  const openReviewModal = (item: LeaveRequestItem, action: 'APPROVE' | 'REJECT') => {
    setReviewModal({ item, action });
    setReviewNote('');
    setReviewError(null);
    setError(null);
    setSuccessMsg(null);
  };

  const closeReviewModal = () => {
    setReviewModal(null);
    setReviewError(null);
  };

  const handleReviewSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!reviewModal) return;

    setActionLoading(true);
    setReviewError(null);
    setSuccessMsg(null);
    try {
      if (reviewModal.action === 'APPROVE') {
        await approveLeaveRequest(reviewModal.item.id, { reviewNote });
        setSuccessMsg(`Đã duyệt đơn nghỉ phép của ${reviewModal.item.employeeName}.`);
      } else {
        await rejectLeaveRequest(reviewModal.item.id, { reviewNote });
        setSuccessMsg(`Đã từ chối đơn nghỉ phép của ${reviewModal.item.employeeName}.`);
      }
      closeReviewModal();
      emitNotificationsRefresh();
      await loadLeaves();
    } catch (err) {
      setReviewError(
        err instanceof ApiException ? err.message : 'Không thể xử lý đơn nghỉ phép.',
      );
    } finally {
      setActionLoading(false);
    }
  };

  const handleConfirmRevoke = async () => {
    if (!revokeTarget) return;
    setActionLoading(true);
    setError(null);
    setSuccessMsg(null);
    try {
      await cancelLeaveRequest(revokeTarget.id);
      setSuccessMsg(`Đã hủy đơn nghỉ phép của ${revokeTarget.employeeName}.`);
      setRevokeTarget(null);
      emitNotificationsRefresh();
      await loadLeaves();
    } catch (err) {
      setError(err instanceof ApiException ? err.message : 'Không thể hủy đơn nghỉ phép.');
    } finally {
      setActionLoading(false);
    }
  };

  const reviewableRowIds = useMemo(
    () => rows.filter((item) => canReviewItem(item)).map((item) => item.id),
    [rows, user, isAdmin, isManager],
  );
  const allReviewableSelected =
    reviewableRowIds.length > 0 && reviewableRowIds.every((id) => selectedIds.includes(id));

  const toggleSelectAll = () => {
    if (allReviewableSelected) {
      setSelectedIds([]);
    } else {
      setSelectedIds(reviewableRowIds);
    }
  };

  const toggleSelectRow = (id: number) => {
    setSelectedIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id],
    );
  };

  const handleBulkApprove = async () => {
    if (!bulkGuard.canSubmit || bulkApproving) return;
    setBulkApproving(true);
    setError(null);
    setSuccessMsg(null);
    setBulkNotice(null);
    try {
      const result = await bulkApproveLeaveRequests({
        ids: selectedIds,
        reviewNote: null,
      });
      if (result.succeeded > 0) {
        setSuccessMsg(
          t('leave.bulkApproveSummary', {
            succeeded: result.succeeded,
            total: result.total,
          }),
        );
        emitNotificationsRefresh();
      }
      if (result.failed > 0) {
        const details = result.results
          .filter((item) => !item.success)
          .map((item) => {
            const matchedRow = rows.find((row) => row.id === item.id);
            const name = matchedRow
              ? `${matchedRow.employeeName} (${matchedRow.employeeCode})`
              : `#${item.id}`;
            return t('leave.bulkApproveFailedItem', {
              id: item.id,
              name,
              reason: item.message,
            });
          })
          .join('; ');
        setBulkNotice(
          t('leave.bulkApprovePartial', {
            failed: result.failed,
            total: result.total,
            details,
          }),
        );
      }
      await loadLeaves();
    } catch (err) {
      setError(
        err instanceof ApiException ? err.message : t('leave.bulkApproveError'),
      );
    } finally {
      setBulkApproving(false);
      setBulkConfirmOpen(false);
    }
  };

  return (
    <ListPageLayout>
      <div className="header">
        <h1>
          {t('leave.approvalTitle')}
          {isManager && user ? ` — ${user.departmentName}` : ''}
        </h1>
      </div>

      <div className="card">
        <div className="filters">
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
            ariaLabel={t('common.allStatuses')}
            options={[
              { value: '', label: t('common.allStatuses') },
              { value: 'PENDING', label: t('leave.status.PENDING') },
              { value: 'APPROVED', label: t('leave.status.APPROVED') },
              { value: 'REJECTED', label: t('leave.status.REJECTED') },
              { value: 'CANCELLED', label: t('leave.status.CANCELLED') },
            ]}
            onChange={(val) => {
              setStatus(val as LeaveStatus | '');
              setPage(0);
            }}
          />
          <CustomSelect
            value={leaveType}
            ariaLabel={t('leave.allTypes')}
            options={[
              { value: '', label: t('leave.allTypes') },
              { value: 'ANNUAL', label: t('leave.type.ANNUAL') },
              { value: 'SICK', label: t('leave.type.SICK') },
              { value: 'UNPAID', label: t('leave.type.UNPAID') },
              { value: 'LATE_ARRIVAL', label: t('leave.type.LATE_ARRIVAL') },
              { value: 'EARLY_DEPARTURE', label: t('leave.type.EARLY_DEPARTURE') },
              { value: 'EMERGENCY', label: t('leave.type.EMERGENCY') },
            ]}
            onChange={(val) => {
              setLeaveType(val as LeaveType | '');
              setPage(0);
            }}
          />
        </div>
      </div>

      {error && <div className="alert-error">{error}</div>}
      {successMsg && <div className="alert-success">{successMsg}</div>}
      {bulkNotice && <div className="alert-warning">{bulkNotice}</div>}

      {selectedIds.length > 0 && (
        <div className="bulk-action-bar" role="region" aria-label={t('leave.selectedCount', { count: selectedIds.length })}>
          <div className="bulk-action-meta">
            <span className="bulk-action-info">
              {t('leave.selectedCount', { count: selectedIds.length })}
            </span>
            {bulkGuard.exceedsLimit && (
              <span className="bulk-action-limit-hint" role="alert">
                {t('leave.bulkApproveMaxHint', { max: MAX_BULK_APPROVE_COUNT })}
              </span>
            )}
          </div>
          <div className="bulk-action-buttons">
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              disabled={bulkApproving}
              onClick={() => {
                setSelectedIds([]);
                setBulkNotice(null);
                setBulkConfirmOpen(false);
              }}
            >
              {t('leave.clearSelection')}
            </button>
            <button
              type="button"
              className="btn btn-primary btn-sm"
              disabled={bulkApproving || !bulkGuard.canSubmit}
              title={
                bulkGuard.exceedsLimit
                  ? t('leave.bulkApproveMaxHint', { max: MAX_BULK_APPROVE_COUNT })
                  : undefined
              }
              onClick={() => {
                if (bulkGuard.canSubmit && !bulkApproving) {
                  setBulkConfirmOpen(true);
                }
              }}
            >
              {bulkApproving
                ? t('leave.bulkApproving')
                : t('leave.bulkApproveBtn', { count: selectedIds.length })}
            </button>
          </div>
        </div>
      )}

      <DataTableCard
        ariaLabel={t('leave.approvalTitle')}
        scrollResetKey={`${page}-${pageSize}-${effectiveDeptId}-${status}-${leaveType}-${keyword}-${sort?.field ?? ''}-${sort?.direction ?? ''}`}
        footer={
          <PaginationBar
            page={page}
            pageSize={pageSize}
            totalElements={totalElements}
            totalPages={totalPages}
            itemLabel={t('leave.unitRequest')}
            loading={loading}
            onPageChange={setPage}
            onPageSizeChange={handlePageSizeChange}
          />
        }
      >
        <table>
          <thead>
              <tr>
                <th className="table-checkbox-col">
                  <input
                    type="checkbox"
                    aria-label={t('common.all')}
                    checked={allReviewableSelected}
                    disabled={reviewableRowIds.length === 0}
                    onChange={toggleSelectAll}
                  />
                </th>
                <SortableHeader label={t('leave.col.employee')} field="employee.fullName" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('employees.col.dept')} field="employee.department.name" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('leave.typeLabel')} field="leaveType" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('leave.col.time')} field="startDate" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('leave.col.duration')} field="leaveMinutes" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('leave.reason')} field="reason" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('leave.col.status')} field="status" sort={sort} onSort={handleSort} />
                <th>{t('leave.col.process')}</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={9}>{t('common.loading')}</td>
                </tr>
              ) : rows.length === 0 ? (
                <tr>
                  <td colSpan={9}>
                    <EmptyState
                      title={t('leave.emptyApproval')}
                      description={t('leave.emptyApprovalDesc')}
                    />
                  </td>
                </tr>
              ) : (
                rows.map((item) => {
                  const reviewable = canReviewItem(item);
                  const revocable = canCancelApprovedItem(item);
                  const rowActions: RowActionItem[] = [];
                  if (reviewable) {
                    rowActions.push({
                      key: 'approve',
                      label: `${t('leave.approveBtn')}: ${item.employeeName}`,
                      icon: <CheckIcon size={17} />,
                      variant: 'success',
                      prominent: true,
                      onClick: () => openReviewModal(item, 'APPROVE'),
                    });
                    rowActions.push({
                      key: 'reject',
                      label: `${t('leave.rejectBtn')}: ${item.employeeName}`,
                      icon: <XIcon size={17} />,
                      variant: 'danger',
                      prominent: true,
                      onClick: () => openReviewModal(item, 'REJECT'),
                    });
                  }
                  if (revocable) {
                    rowActions.push({
                      key: 'revoke',
                      label: `${t('leave.cancelApprovedBtn')}: ${item.employeeName}`,
                      icon: <BanIcon />,
                      variant: 'danger',
                      disabled: actionLoading,
                      disabledReason: actionLoading ? t('leave.processing') : undefined,
                      onClick: () => setRevokeTarget(item),
                    });
                  }
                  return (
                    <tr key={item.id}>
                      <td className="table-checkbox-col">
                        <input
                          type="checkbox"
                          aria-label={`${item.employeeName} (${item.employeeCode})`}
                          disabled={!reviewable}
                          checked={selectedIds.includes(item.id)}
                          onChange={() => toggleSelectRow(item.id)}
                        />
                      </td>
                      <td>
                        <div className="cell-stack">
                          <span className="cell-primary">{item.employeeName}</span>
                          <span className="cell-secondary">{item.employeeCode}</span>
                        </div>
                      </td>
                      <td>{item.departmentName}</td>
                      <td>
                        {item.leaveType === 'EMERGENCY' ? (
                          <span className="badge badge-urgent">
                            {t(`leave.type.${item.leaveType}`)}
                          </span>
                        ) : (
                          t(`leave.type.${item.leaveType}`)
                        )}
                      </td>
                      <td>{formatLeaveRange(item)}</td>
                      <td>{formatLeaveMinutes(item.leaveMinutes)}</td>
                      <td className="col-wrap">{item.reason}</td>
                      <td>
                        <div className="cell-stack">
                          <div>
                            <span className={`badge ${getLeaveStatusBadgeClass(item.status)}`}>
                              {t(`leave.status.${item.status}`)}
                            </span>
                          </div>
                          {item.reviewerName && (
                            <span className="cell-secondary">
                              {item.reviewerName}
                              {item.reviewNote ? `: ${item.reviewNote}` : ''}
                            </span>
                          )}
                        </div>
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

      {reviewModal && (
        <div className="modal-backdrop">
          <div className="modal">
            <div className="modal-header">
              <h2>
                {reviewModal.action === 'APPROVE'
                  ? t('leave.reviewApproveTitle', { name: reviewModal.item.employeeName })
                  : t('leave.reviewRejectTitle', { name: reviewModal.item.employeeName })}
              </h2>
              <button
                type="button"
                className="modal-close-btn"
                onClick={closeReviewModal}
                aria-label={t('common.close')}
                title={t('common.close')}
              >
                ×
              </button>
            </div>

            {reviewError && <div className="alert-error">{reviewError}</div>}

            <div className="detail-grid" style={{ marginBottom: 12 }}>
              <div className="detail-item">
                <label>{t('leave.typeLabel')}</label>
                <span>{t(`leave.type.${reviewModal.item.leaveType}`)}</span>
              </div>
              <div className="detail-item">
                <label>{t('leave.col.time')}</label>
                <span>
                  {formatLeaveRange(reviewModal.item)} ({formatLeaveMinutes(reviewModal.item.leaveMinutes)})
                </span>
              </div>
              <div className="detail-item full-width">
                <label>{t('leave.reason')}</label>
                <span>{reviewModal.item.reason}</span>
              </div>
            </div>

            <form onSubmit={handleReviewSubmit}>
              <div className="form-group">
                <label htmlFor="review-note">{t('leave.reviewNoteLabel')}</label>
                <textarea
                  id="review-note"
                  rows={4}
                  maxLength={255}
                  value={reviewNote}
                  onChange={(e) => setReviewNote(e.target.value)}
                  placeholder={t('leave.reviewNotePlaceholder')}
                />
              </div>

              <div className="modal-footer">
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={closeReviewModal}
                >
                  {t('common.cancel')}
                </button>
                <button
                  type="submit"
                  className={
                    reviewModal.action === 'APPROVE' ? 'btn btn-primary' : 'btn btn-danger'
                  }
                  disabled={actionLoading}
                >
                  {actionLoading
                    ? t('leave.processing')
                    : reviewModal.action === 'APPROVE'
                      ? t('leave.confirmApprove')
                      : t('leave.confirmReject')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
      <ConfirmDialog
        open={bulkConfirmOpen && bulkGuard.canSubmit}
        title={t('leave.bulkApproveConfirmTitle')}
        message={t('leave.bulkApproveConfirmMessage', { count: selectedIds.length })}
        confirmLabel={bulkApproving ? t('leave.bulkApproving') : t('leave.confirmApprove')}
        variant="primary"
        loading={bulkApproving}
        onConfirm={handleBulkApprove}
        onCancel={() => setBulkConfirmOpen(false)}
      />
      <ConfirmDialog
        open={revokeTarget !== null}
        title={t('leave.confirmRevokeTitle')}
        message={
          revokeTarget
            ? t('leave.confirmRevokeApproved', {
                name: revokeTarget.employeeName,
                range: formatLeaveRange(revokeTarget),
              })
            : ''
        }
        targetLabel={
          revokeTarget
            ? `${revokeTarget.employeeName} (${revokeTarget.employeeCode}) · ${formatLeaveRange(revokeTarget)}`
            : undefined
        }
        confirmLabel={t('leave.cancelApprovedBtn')}
        variant="danger"
        loading={actionLoading}
        onConfirm={handleConfirmRevoke}
        onCancel={() => setRevokeTarget(null)}
      />
    </ListPageLayout>
  );
}
