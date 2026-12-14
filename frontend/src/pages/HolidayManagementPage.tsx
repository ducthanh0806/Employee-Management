import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { ApiException } from '../api/employeeApi';
import { createHoliday, deleteHoliday, fetchHolidays, updateHoliday } from '../api/holidayApi';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { DatePicker } from '../components/CustomDatePicker';
import { CustomSelect } from '../components/CustomSelect';
import { DataTableCard, ListPageLayout } from '../components/DataTableCard';
import { EmptyState } from '../components/EmptyState';
import { ExcelImportModal } from '../components/ExcelImportModal';
import { PaginationBar } from '../components/PaginationBar';
import { PencilIcon, TrashIcon } from '../components/ActionIcons';
import { RowActions } from '../components/RowActions';
import { SortableHeader } from '../components/SortableHeader';
import { formatDate } from '../utils/dateFormat';
import {
  DEFAULT_PAGE_SIZE,
  paginateItems,
  sortItems,
  toggleSort,
  type SortState,
} from '../components/tableUtils';
import type { Holiday } from '../types/holiday';
import { useLanguage } from '../context/LanguageContext';

function getCurrentYearInVn(): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
  }).format(new Date());
}

export function HolidayManagementPage() {
  const { t } = useLanguage();
  const [yearFilter, setYearFilter] = useState<string>(getCurrentYearInVn);
  const [holidays, setHolidays] = useState<Holiday[]>([]);
  const [sort, setSort] = useState<SortState | null>({ field: 'holidayDate', direction: 'asc' });
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  const [holidayDate, setHolidayDate] = useState('');
  const [name, setName] = useState('');
  const [formErrors, setFormErrors] = useState<Record<string, string>>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [importOpen, setImportOpen] = useState(false);
  const [editTarget, setEditTarget] = useState<Holiday | null>(null);
  const [editDate, setEditDate] = useState('');
  const [editName, setEditName] = useState('');
  const [editErrors, setEditErrors] = useState<Record<string, string>>({});
  const [editSubmitError, setEditSubmitError] = useState<string | null>(null);
  const [editSubmitting, setEditSubmitting] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState<Holiday | null>(null);
  const [deleting, setDeleting] = useState(false);

  const yearOptions = useMemo(() => {
    const currentYear = Number(getCurrentYearInVn());
    const startYear = currentYear + 2;
    const list: { value: string; label: string }[] = [
      { value: '', label: t('holidays.allYears') },
    ];
    for (let y = startYear; y >= 2020; y -= 1) {
      list.push({ value: String(y), label: String(y) });
    }
    return list;
  }, [t]);

  const loadHolidays = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const parsedYear = yearFilter.trim() ? Number(yearFilter.trim()) : undefined;
      if (parsedYear !== undefined && (Number.isNaN(parsedYear) || parsedYear < 2000 || parsedYear > 2100)) {
        setError('Năm lọc không hợp lệ (2000 - 2100).');
        setHolidays([]);
        return;
      }
      const data = await fetchHolidays(parsedYear);
      setHolidays(data);
    } catch (err) {
      setError(err instanceof ApiException ? err.message : 'Không thể tải danh sách ngày lễ.');
    } finally {
      setLoading(false);
    }
  }, [yearFilter]);

  useEffect(() => {
    loadHolidays();
  }, [loadHolidays]);

  useEffect(() => {
    if (!editTarget) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !editSubmitting) {
        setEditTarget(null);
      }
    };
    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [editTarget, editSubmitting]);

  const sortedHolidays = useMemo(
    () =>
      sortItems(holidays, sort, (item, field) => {
        switch (field) {
          case 'holidayDate':
            return item.holidayDate;
          case 'name':
            return item.name;
          default:
            return null;
        }
      }),
    [holidays, sort],
  );

  const { pageItems, totalElements, totalPages, safePage } = useMemo(
    () => paginateItems(sortedHolidays, page, pageSize),
    [sortedHolidays, page, pageSize],
  );

  const handleSort = (field: string) => {
    setSort((prev) => toggleSort(prev, field));
    setPage(0);
  };

  const handlePageSizeChange = (nextSize: number) => {
    setPageSize(nextSize);
    setPage(0);
  };

  const handleAdd = async (e: FormEvent) => {
    e.preventDefault();
    setSubmitError(null);
    setSuccessMsg(null);

    const nextErrors: Record<string, string> = {};
    if (!holidayDate) nextErrors.holidayDate = 'Ngày lễ không được để trống';
    if (!name.trim()) nextErrors.name = 'Tên ngày lễ không được để trống';
    if (name.trim().length > 150) nextErrors.name = 'Tên ngày lễ tối đa 150 ký tự';

    if (Object.keys(nextErrors).length > 0) {
      setFormErrors(nextErrors);
      return;
    }

    setFormErrors({});
    setSubmitting(true);
    try {
      const created = await createHoliday({
        holidayDate,
        name: name.trim(),
      });
      setHolidayDate('');
      setName('');
      setSuccessMsg(`Đã thêm ngày lễ "${created.name}" (${formatDate(created.holidayDate)}).`);
      await loadHolidays();
    } catch (err) {
      if (err instanceof ApiException) {
        if (err.status === 409) {
          setSubmitError(err.message || `Ngày lễ ${holidayDate} đã tồn tại.`);
        } else {
          setSubmitError(err.message);
        }
        if (err.fieldErrors) {
          setFormErrors(err.fieldErrors);
        }
      } else {
        setSubmitError('Không thể thêm ngày lễ. Vui lòng thử lại.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  const openEditModal = (item: Holiday) => {
    setEditTarget(item);
    setEditDate(item.holidayDate);
    setEditName(item.name);
    setEditErrors({});
    setEditSubmitError(null);
  };

  const handleEditSubmit = async (e: FormEvent) => {
    e.preventDefault();
    if (!editTarget) return;
    setEditSubmitError(null);
    setSuccessMsg(null);

    const nextErrors: Record<string, string> = {};
    if (!editDate) nextErrors.holidayDate = 'Ngày lễ không được để trống';
    if (!editName.trim()) nextErrors.name = 'Tên ngày lễ không được để trống';
    if (editName.trim().length > 150) nextErrors.name = 'Tên ngày lễ tối đa 150 ký tự';

    if (Object.keys(nextErrors).length > 0) {
      setEditErrors(nextErrors);
      return;
    }

    setEditErrors({});
    setEditSubmitting(true);
    try {
      const updated = await updateHoliday(editTarget.id, {
        holidayDate: editDate,
        name: editName.trim(),
      });
      setEditTarget(null);
      setSuccessMsg(`Đã cập nhật ngày lễ "${updated.name}" (${formatDate(updated.holidayDate)}).`);
      await loadHolidays();
    } catch (err) {
      if (err instanceof ApiException) {
        if (err.status === 409) {
          setEditSubmitError(err.message || `Ngày lễ ${editDate} đã tồn tại.`);
        } else {
          setEditSubmitError(err.message);
        }
        if (err.fieldErrors) {
          setEditErrors(err.fieldErrors);
        }
      } else {
        setEditSubmitError('Không thể cập nhật ngày lễ. Vui lòng thử lại.');
      }
    } finally {
      setEditSubmitting(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    setError(null);
    setSuccessMsg(null);
    try {
      await deleteHoliday(deleteTarget.id);
      setSuccessMsg(
        `Đã xóa ngày lễ "${deleteTarget.name}" (${formatDate(deleteTarget.holidayDate)}).`,
      );
      setDeleteTarget(null);
      await loadHolidays();
    } catch (err) {
      setError(err instanceof ApiException ? err.message : 'Không thể xóa ngày lễ.');
    } finally {
      setDeleting(false);
    }
  };

  return (
    <ListPageLayout>
      <div className="header">
        <h1>{t('holidays.title')}</h1>
        <button
          type="button"
          className="btn btn-secondary"
          onClick={() => setImportOpen(true)}
        >
          {t('common.importExcel')}
        </button>
      </div>

      <div className="card">
        <h2 className="section-title">{t('holidays.addTitle')}</h2>
        {submitError && <div className="alert-error">{submitError}</div>}
        {successMsg && <div className="alert-success">{successMsg}</div>}

        <form onSubmit={handleAdd}>
          <div className="form-grid">
            <div className="form-group">
              <label htmlFor="holiday-date">{t('holidays.dateLabel')}</label>
              <DatePicker
                id="holiday-date"
                value={holidayDate}
                ariaLabel={t('holidays.dateLabel')}
                onChange={setHolidayDate}
              />
              {formErrors.holidayDate && <span className="error-text">{formErrors.holidayDate}</span>}
            </div>

            <div className="form-group">
              <label htmlFor="holiday-name">{t('holidays.nameLabel')}</label>
              <input
                id="holiday-name"
                type="text"
                maxLength={150}
                placeholder="VD: Ngày Quốc khánh 2/9"
                value={name}
                onChange={(e) => setName(e.target.value)}
              />
              {formErrors.name && <span className="error-text">{formErrors.name}</span>}
            </div>
          </div>

          <div className="modal-footer">
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? t('common.saving') : t('holidays.addBtn')}
            </button>
          </div>
        </form>
      </div>

      <DataTableCard
        ariaLabel={t('holidays.title')}
        scrollResetKey={`${safePage}-${pageSize}-${yearFilter}-${sort?.field ?? ''}-${sort?.direction ?? ''}`}
        header={
          <>
            <div className="filters">
              <label htmlFor="holiday-year-filter" className="helper-note">
                {t('holidays.filterYearLabel')}
              </label>
              <CustomSelect
                id="holiday-year-filter"
                value={yearFilter}
                ariaLabel={t('holidays.filterYearLabel')}
                options={yearOptions}
                onChange={(val) => {
                  setYearFilter(val);
                  setPage(0);
                }}
              />
              {yearFilter && (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => {
                    setYearFilter('');
                    setPage(0);
                  }}
                >
                  {t('holidays.viewAll')}
                </button>
              )}
            </div>

            {error && (
              <div className="alert-error" style={{ marginTop: 12, marginBottom: 0 }}>
                {error}
              </div>
            )}
          </>
        }
        footer={
          <PaginationBar
            page={safePage}
            pageSize={pageSize}
            totalElements={totalElements}
            totalPages={totalPages}
            itemLabel={t('holidays.unit')}
            loading={loading}
            onPageChange={setPage}
            onPageSizeChange={handlePageSizeChange}
          />
        }
      >
        <table>
          <thead>
              <tr>
                <SortableHeader label={t('holidays.col.date')} field="holidayDate" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('holidays.col.name')} field="name" sort={sort} onSort={handleSort} />
                <th>{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={3}>{t('common.loading')}</td>
                </tr>
              ) : pageItems.length === 0 ? (
                <tr>
                  <td colSpan={3}>
                    <EmptyState
                      title={t('holidays.empty')}
                      description={t('holidays.emptyDesc')}
                    />
                  </td>
                </tr>
              ) : (
                pageItems.map((item) => (
                  <tr key={item.id}>
                    <td>
                      <span className="cell-primary">{formatDate(item.holidayDate)}</span>
                    </td>
                    <td>{item.name}</td>
                    <td>
                      <RowActions
                        ariaLabel={t('common.actions')}
                        actions={[
                          {
                            key: 'edit',
                            label: `${t('common.edit')}: ${item.name}`,
                            icon: <PencilIcon />,
                            onClick: () => openEditModal(item),
                          },
                          {
                            key: 'delete',
                            label: `${t('common.delete')}: ${item.name}`,
                            icon: <TrashIcon />,
                            variant: 'danger',
                            onClick: () => setDeleteTarget(item),
                          },
                        ]}
                      />
                    </td>
                  </tr>
                ))
              )}
          </tbody>
        </table>
      </DataTableCard>

      {editTarget && (
        <div
          className="modal-backdrop"
          onClick={() => {
            if (!editSubmitting) setEditTarget(null);
          }}
        >
          <div
            className="modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="holiday-edit-title"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="modal-header">
              <h2 id="holiday-edit-title">{t('holidays.editTitle')}</h2>
              <button
                type="button"
                className="modal-close-btn"
                disabled={editSubmitting}
                onClick={() => setEditTarget(null)}
                aria-label={t('common.close')}
                title={t('common.close')}
              >
                ×
              </button>
            </div>

            {editSubmitError && <div className="alert-error">{editSubmitError}</div>}

            <form onSubmit={handleEditSubmit}>
              <div className="form-grid">
                <div className="form-group">
                  <label htmlFor="holiday-edit-date">{t('holidays.dateLabel')}</label>
                  <DatePicker
                    id="holiday-edit-date"
                    value={editDate}
                    ariaLabel={t('holidays.dateLabel')}
                    onChange={setEditDate}
                  />
                  {editErrors.holidayDate && (
                    <span className="error-text">{editErrors.holidayDate}</span>
                  )}
                </div>

                <div className="form-group">
                  <label htmlFor="holiday-edit-name">{t('holidays.nameLabel')}</label>
                  <input
                    id="holiday-edit-name"
                    type="text"
                    maxLength={150}
                    value={editName}
                    onChange={(e) => setEditName(e.target.value)}
                  />
                  {editErrors.name && <span className="error-text">{editErrors.name}</span>}
                </div>
              </div>

              <div className="modal-footer">
                <button
                  type="button"
                  className="btn btn-secondary"
                  disabled={editSubmitting}
                  onClick={() => setEditTarget(null)}
                >
                  {t('common.cancel')}
                </button>
                <button type="submit" className="btn btn-primary" disabled={editSubmitting}>
                  {editSubmitting ? t('common.saving') : t('common.save')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {importOpen && (
        <ExcelImportModal
          type="holidays"
          title={t('holidays.title')}
          onClose={() => setImportOpen(false)}
          onSuccess={loadHolidays}
        />
      )}

      <ConfirmDialog
        open={deleteTarget !== null}
        title={t('holidays.confirmDeleteTitle')}
        message={
          deleteTarget
            ? t('holidays.confirmDelete', {
                name: deleteTarget.name,
                date: formatDate(deleteTarget.holidayDate),
              })
            : ''
        }
        targetLabel={
          deleteTarget
            ? `${formatDate(deleteTarget.holidayDate)} — ${deleteTarget.name}`
            : undefined
        }
        confirmLabel={t('common.delete')}
        variant="danger"
        loading={deleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </ListPageLayout>
  );
}
