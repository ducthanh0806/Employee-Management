import { useMemo, useState } from 'react';
import { ApiException } from '../api/employeeApi';
import { useLanguage } from '../context/LanguageContext';
import type { CatalogRequest } from '../types/employee';
import { CatalogFormModal, type CatalogItem } from './CatalogFormModal';
import { ConfirmDialog } from './ConfirmDialog';
import { DataTableCard, ListPageLayout } from './DataTableCard';
import { EmptyState } from './EmptyState';
import { ExcelImportModal } from './ExcelImportModal';
import { PaginationBar } from './PaginationBar';
import { RowActions } from './RowActions';
import { SortableHeader } from './SortableHeader';
import {
  DEFAULT_PAGE_SIZE,
  paginateItems,
  sortItems,
  toggleSort,
  type SortState,
} from './tableUtils';

interface CatalogManagementPageProps {
  title: string;
  entityLabel: string;
  codePlaceholder: string;
  namePlaceholder: string;
  items: CatalogItem[];
  loading: boolean;
  readOnly?: boolean;
  onCreate: (payload: CatalogRequest) => Promise<void>;
  onUpdate: (id: number, payload: CatalogRequest) => Promise<void>;
  onDelete: (id: number) => Promise<void>;
  onViewEmployees?: (item: CatalogItem) => void;
  canViewEmployees?: (item: CatalogItem) => boolean;
  importType?: 'departments' | 'positions';
  onImportSuccess?: () => Promise<void>;
}

export function CatalogManagementPage({
  title,
  entityLabel,
  codePlaceholder,
  namePlaceholder,
  items,
  loading,
  readOnly = false,
  onCreate,
  onUpdate,
  onDelete,
  onViewEmployees,
  canViewEmployees,
  importType,
  onImportSuccess,
}: CatalogManagementPageProps) {
  const { t } = useLanguage();
  const [search, setSearch] = useState('');
  const [sort, setSort] = useState<SortState | null>({ field: 'code', direction: 'asc' });
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [error, setError] = useState<string | null>(null);
  const [formItem, setFormItem] = useState<CatalogItem | null | undefined>(undefined);
  const [importOpen, setImportOpen] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState<CatalogItem | null>(null);
  const [deleting, setDeleting] = useState(false);

  const filteredItems = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return items;
    return items.filter(
      (item) =>
        item.code.toLowerCase().includes(q) || item.name.toLowerCase().includes(q),
    );
  }, [items, search]);

  const sortedItems = useMemo(
    () =>
      sortItems(filteredItems, sort, (item, field) => {
        switch (field) {
          case 'code':
            return item.code;
          case 'name':
            return item.name;
          case 'description':
            return item.description ?? null;
          case 'employeeCount':
            return item.employeeCount;
          default:
            return null;
        }
      }),
    [filteredItems, sort],
  );

  const { pageItems, totalElements, totalPages, safePage } = useMemo(
    () => paginateItems(sortedItems, page, pageSize),
    [sortedItems, page, pageSize],
  );

  const handleSort = (field: string) => {
    setSort((prev) => toggleSort(prev, field));
    setPage(0);
  };

  const handlePageSizeChange = (nextSize: number) => {
    setPageSize(nextSize);
    setPage(0);
  };

  const handleSave = async (payload: CatalogRequest, id?: number) => {
    setError(null);
    if (id) {
      await onUpdate(id, payload);
    } else {
      await onCreate(payload);
    }
    setFormItem(undefined);
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    setError(null);
    try {
      await onDelete(deleteTarget.id);
      setDeleteTarget(null);
    } catch (err) {
      if (err instanceof ApiException) {
        setError(err.message);
      } else {
        setError(`Không thể xóa ${entityLabel}.`);
      }
    } finally {
      setDeleting(false);
    }
  };

  return (
    <ListPageLayout>
      <div className="header">
        <h1>{title}</h1>
        {!readOnly && (
          <div className="actions">
            {importType && (
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => setImportOpen(true)}
              >
                {t('common.importExcel')}
              </button>
            )}
            <button className="btn btn-primary" onClick={() => setFormItem(null)}>
              {t('catalog.addBtn', { entity: entityLabel })}
            </button>
          </div>
        )}
      </div>

      <div className="card">
        <div className="filters">
          <input
            type="text"
            placeholder={t('catalog.searchPlaceholder', { entity: entityLabel })}
            value={search}
            onChange={(e) => {
              setSearch(e.target.value);
              setPage(0);
            }}
          />
        </div>
      </div>

      {error && <div className="alert-error">{error}</div>}

      <DataTableCard
        ariaLabel={title}
        scrollResetKey={`${safePage}-${pageSize}-${search}-${sort?.field ?? ''}-${sort?.direction ?? ''}`}
        footer={
          <PaginationBar
            page={safePage}
            pageSize={pageSize}
            totalElements={totalElements}
            totalPages={totalPages}
            itemLabel={entityLabel}
            loading={loading}
            onPageChange={setPage}
            onPageSizeChange={handlePageSizeChange}
          />
        }
      >
        <table>
          <thead>
              <tr>
                <SortableHeader label={t('catalog.col.code')} field="code" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('catalog.col.name', { entity: entityLabel })} field="name" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('catalog.col.description')} field="description" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('catalog.col.count')} field="employeeCount" sort={sort} onSort={handleSort} className="col-num" />
                <th>{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={5}>{t('common.loading')}</td>
                </tr>
              ) : pageItems.length === 0 ? (
                <tr>
                  <td colSpan={5}>
                    <EmptyState
                      title={t('catalog.empty', { entity: entityLabel })}
                      description={t('catalog.emptyDesc', { entity: entityLabel })}
                    />
                  </td>
                </tr>
              ) : (
                pageItems.map((item) => {
                  const canView = Boolean(
                    onViewEmployees && (!canViewEmployees || canViewEmployees(item)),
                  );
                  const menuItems = [];
                  if (!readOnly && canView) {
                    menuItems.push({
                      key: 'edit',
                      label: t('common.edit'),
                      onClick: () => setFormItem(item),
                    });
                  }
                  if (!readOnly) {
                    menuItems.push({
                      key: 'delete',
                      label: t('common.delete'),
                      danger: true,
                      onClick: () => setDeleteTarget(item),
                    });
                  }

                  const primaryAction = canView
                    ? {
                        label: t('catalog.viewEmployees'),
                        variant: 'secondary' as const,
                        onClick: () => onViewEmployees!(item),
                        title: t('catalog.viewEmployeesFiltered', { name: item.name }),
                      }
                    : !readOnly
                      ? {
                          label: t('common.edit'),
                          variant: 'outlined' as const,
                          onClick: () => setFormItem(item),
                          title: `${t('common.edit')} ${item.name}`,
                        }
                      : undefined;

                  return (
                    <tr key={item.id}>
                      <td>
                        <span className="cell-primary">{item.code}</span>
                      </td>
                      <td>
                        {canView ? (
                          <button
                            type="button"
                            className="link-button"
                            onClick={() => onViewEmployees!(item)}
                            title={t('catalog.viewEmployeesFiltered', { name: item.name })}
                          >
                            {item.name}
                          </button>
                        ) : (
                          item.name
                        )}
                      </td>
                      <td>{item.description || '—'}</td>
                      <td className="col-num">
                        {canView ? (
                          <button
                            type="button"
                            className="badge badge-count badge-count-btn"
                            onClick={() => onViewEmployees!(item)}
                            title={t('catalog.viewEmployeesFiltered', { name: item.name })}
                            aria-label={t('catalog.viewEmployeesFiltered', { name: item.name })}
                          >
                            {item.employeeCount}
                          </button>
                        ) : (
                          <span className="badge badge-count">{item.employeeCount}</span>
                        )}
                      </td>
                      <td>
                        <RowActions primary={primaryAction} items={menuItems} />
                      </td>
                    </tr>
                  );
                })
              )}
          </tbody>
        </table>
      </DataTableCard>

      {formItem !== undefined && (
        <CatalogFormModal
          entityLabel={entityLabel}
          codePlaceholder={codePlaceholder}
          namePlaceholder={namePlaceholder}
          item={formItem}
          onClose={() => setFormItem(undefined)}
          onSubmit={handleSave}
        />
      )}

      {importOpen && importType && (
        <ExcelImportModal
          type={importType}
          title={title}
          onClose={() => setImportOpen(false)}
          onSuccess={async () => {
            if (onImportSuccess) {
              await onImportSuccess();
            }
          }}
        />
      )}

      <ConfirmDialog
        open={deleteTarget !== null}
        title={t('catalog.confirmDeleteTitle', { entity: entityLabel })}
        message={
          deleteTarget
            ? t('catalog.confirmDelete', { entity: entityLabel, name: deleteTarget.name })
            : ''
        }
        targetLabel={deleteTarget ? `${deleteTarget.code} — ${deleteTarget.name}` : undefined}
        confirmLabel={t('common.delete')}
        variant="danger"
        loading={deleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </ListPageLayout>
  );
}
