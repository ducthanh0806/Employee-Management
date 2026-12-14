import { useCallback, useEffect, useState } from 'react';
import { ApiException } from '../api/employeeApi';
import { emitNotificationsRefresh } from '../api/notificationApi';
import { fetchPasswordResetRequests, resetPasswordByRequest } from '../api/passwordApi';
import { CustomSelect } from '../components/CustomSelect';
import { DataTableCard, ListPageLayout } from '../components/DataTableCard';
import { EmptyState } from '../components/EmptyState';
import { KeyRoundIcon } from '../components/ActionIcons';
import { PaginationBar } from '../components/PaginationBar';
import { RowActions } from '../components/RowActions';
import { SortableHeader } from '../components/SortableHeader';
import { TempPasswordModal } from '../components/TempPasswordModal';
import { formatDateTime } from '../utils/dateFormat';
import {
  DEFAULT_PAGE_SIZE,
  toggleSort,
  toSortParam,
  type SortState,
} from '../components/tableUtils';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import type { PasswordResetRequestItem, PasswordResetStatus } from '../types/auth';

function getStatusBadgeClass(status: PasswordResetStatus): string {
  switch (status) {
    case 'PENDING':
      return 'badge-warning';
    case 'COMPLETED':
      return 'badge-active';
    case 'EXPIRED':
    default:
      return 'badge-neutral';
  }
}

export function PasswordResetRequestsPage() {
  const { user } = useAuth();
  const { t } = useLanguage();

  const [status, setStatus] = useState<PasswordResetStatus | ''>('PENDING');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [sort, setSort] = useState<SortState | null>(null);

  const [rows, setRows] = useState<PasswordResetRequestItem[]>([]);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [selectedRequest, setSelectedRequest] = useState<PasswordResetRequestItem | null>(null);

  const loadRequests = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await fetchPasswordResetRequests({
        status: status || undefined,
        page,
        size: pageSize,
        sort: toSortParam(sort, 'requestedAt,desc'),
      });
      if (res.totalPages > 0 && page >= res.totalPages) {
        setPage(res.totalPages - 1);
        return;
      }
      setRows(res.content);
      setTotalPages(res.totalPages);
      setTotalElements(res.totalElements);
    } catch (err) {
      setError(err instanceof ApiException ? err.message : t('pwdRequests.loadError'));
    } finally {
      setLoading(false);
    }
  }, [status, page, pageSize, sort, t]);

  useEffect(() => {
    void loadRequests();
  }, [loadRequests]);

  const handleSort = (field: string) => {
    setSort((prev) => toggleSort(prev, field));
    setPage(0);
  };

  const handlePageSizeChange = (nextSize: number) => {
    setPageSize(nextSize);
    setPage(0);
  };

  const renderStatusLabel = (s: PasswordResetStatus): string => {
    switch (s) {
      case 'PENDING':
        return t('pwdRequests.statusPending');
      case 'COMPLETED':
        return t('pwdRequests.statusCompleted');
      case 'EXPIRED':
        return t('pwdRequests.statusExpired');
    }
  };

  const handleConfirmReset = async () => {
    if (!selectedRequest) {
      throw new Error('No request selected');
    }
    try {
      const result = await resetPasswordByRequest(selectedRequest.id);
      emitNotificationsRefresh();
      void loadRequests();
      return result;
    } catch (err) {
      if (err instanceof ApiException && err.status === 409) {
        emitNotificationsRefresh();
        void loadRequests();
      }
      throw err;
    }
  };

  return (
    <ListPageLayout>
      <div className="header">
        <h1>{t('pwdRequests.title')}</h1>
      </div>

      <div className="card">
        <div className="filters">
          <CustomSelect
            value={status}
            ariaLabel={t('common.allStatuses')}
            options={[
              { value: '', label: t('common.allStatuses') },
              { value: 'PENDING', label: t('pwdRequests.statusPending') },
              { value: 'COMPLETED', label: t('pwdRequests.statusCompleted') },
              { value: 'EXPIRED', label: t('pwdRequests.statusExpired') },
            ]}
            onChange={(val) => {
              setStatus(val as PasswordResetStatus | '');
              setPage(0);
            }}
          />
        </div>
      </div>

      {error && <div className="alert-error">{error}</div>}

      <DataTableCard
        ariaLabel={t('pwdRequests.title')}
        scrollResetKey={`${page}-${pageSize}-${status}-${sort?.field ?? ''}-${sort?.direction ?? ''}`}
        footer={
          <PaginationBar
            page={page}
            pageSize={pageSize}
            totalElements={totalElements}
            totalPages={totalPages}
            itemLabel={t('pwdRequests.unit')}
            loading={loading}
            onPageChange={setPage}
            onPageSizeChange={handlePageSizeChange}
          />
        }
      >
        <table>
          <thead>
              <tr>
                <SortableHeader
                  label={t('pwdRequests.colCode')}
                  field="targetUser.username"
                  sort={sort}
                  onSort={handleSort}
                />
                <th>{t('pwdRequests.colName')}</th>
                <th>{t('pwdRequests.colDept')}</th>
                <SortableHeader
                  label={t('pwdRequests.colRequestedAt')}
                  field="requestedAt"
                  sort={sort}
                  onSort={handleSort}
                />
                <SortableHeader
                  label={t('pwdRequests.colStatus')}
                  field="status"
                  sort={sort}
                  onSort={handleSort}
                />
                <th>{t('pwdRequests.colActions')}</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={6}>{t('common.loading')}</td>
                </tr>
              ) : rows.length === 0 ? (
                <tr>
                  <td colSpan={6}>
                    <EmptyState
                      title={t('pwdRequests.empty')}
                      description={t('pwdRequests.emptyDesc')}
                    />
                  </td>
                </tr>
              ) : (
                rows.map((item) => {
                  const canReset =
                    item.status === 'PENDING' && item.targetUserId !== user?.userId;
                  return (
                    <tr key={item.id}>
                      <td>
                        <span className="cell-primary">{item.employeeCode}</span>
                      </td>
                      <td>{item.fullName}</td>
                      <td>{item.departmentName || '—'}</td>
                      <td>{formatDateTime(item.requestedAt)}</td>
                      <td>
                        <span className={`badge ${getStatusBadgeClass(item.status)}`}>
                          {renderStatusLabel(item.status)}
                        </span>
                      </td>
                      <td>
                        {canReset ? (
                          <RowActions
                            ariaLabel={t('pwdRequests.colActions')}
                            actions={[
                              {
                                key: 'reset',
                                label: `${t('pwdRequests.resetBtn')}: ${item.fullName}`,
                                icon: <KeyRoundIcon />,
                                variant: 'primary',
                                onClick: () => setSelectedRequest(item),
                              },
                            ]}
                          />
                        ) : item.status === 'COMPLETED' && item.processedByName ? (
                          <span className="helper-note">
                            {t('pwdRequests.processedBy', { name: item.processedByName })}
                          </span>
                        ) : (
                          <span className="row-actions-empty">—</span>
                        )}
                      </td>
                    </tr>
                  );
                })
              )}
          </tbody>
        </table>
      </DataTableCard>

      {selectedRequest && (
        <TempPasswordModal
          targetName={selectedRequest.fullName}
          targetCode={selectedRequest.employeeCode}
          onConfirm={handleConfirmReset}
          onClose={() => setSelectedRequest(null)}
        />
      )}
    </ListPageLayout>
  );
}
