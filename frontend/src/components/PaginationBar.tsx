import { useLanguage } from '../context/LanguageContext';
import { CustomSelect } from './CustomSelect';
import { PAGE_SIZE_OPTIONS } from './tableUtils';

interface PaginationBarProps {
  page: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
  itemLabel: string;
  loading?: boolean;
  pageSizeOptions?: number[];
  onPageChange: (nextPage: number) => void;
  onPageSizeChange: (nextSize: number) => void;
}

function buildPageItems(currentPage: number, totalPages: number): Array<number | 'ellipsis'> {
  if (totalPages <= 0) {
    return [];
  }
  if (totalPages <= 7) {
    return Array.from({ length: totalPages }, (_, i) => i);
  }

  const pages = new Set<number>([0, totalPages - 1]);
  for (let p = currentPage - 1; p <= currentPage + 1; p++) {
    if (p >= 0 && p < totalPages) {
      pages.add(p);
    }
  }

  const sorted = Array.from(pages).sort((a, b) => a - b);
  const result: Array<number | 'ellipsis'> = [];
  for (let i = 0; i < sorted.length; i++) {
    const p = sorted[i];
    if (i > 0 && p - sorted[i - 1] > 1) {
      result.push('ellipsis');
    }
    result.push(p);
  }
  return result;
}

export function PaginationBar({
  page,
  pageSize,
  totalElements,
  totalPages,
  itemLabel,
  loading = false,
  pageSizeOptions = PAGE_SIZE_OPTIONS,
  onPageChange,
  onPageSizeChange,
}: PaginationBarProps) {
  const { t } = useLanguage();
  const from = page * pageSize + 1;
  const to = Math.min((page + 1) * pageSize, totalElements);
  const pageItems = buildPageItems(page, totalPages);

  return (
    <div className="pagination">
      <div className="pagination-info">
        {totalElements === 0 ? (
          <span>{t('pagination.totalZero', { total: 0, item: itemLabel })}</span>
        ) : (
          <span>
            {t('pagination.showing', { from, to, total: totalElements, item: itemLabel })}
          </span>
        )}

        <div className="pagination-size">
          <CustomSelect
            size="sm"
            ariaLabel={t('pagination.rowsPerPageAria')}
            value={String(pageSize)}
            disabled={loading}
            options={pageSizeOptions.map((opt) => ({
              value: String(opt),
              label: t('pagination.perPage', { size: opt }),
            }))}
            onChange={(val) => onPageSizeChange(Number(val))}
          />
        </div>
      </div>

      <div className="pagination-controls">
        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={page <= 0 || loading}
          onClick={() => onPageChange(Math.max(0, page - 1))}
        >
          {t('pagination.prev')}
        </button>

        {totalPages > 0 &&
          pageItems.map((item, idx) =>
            item === 'ellipsis' ? (
              <span key={`ellipsis-${idx}`} className="pagination-ellipsis">
                ...
              </span>
            ) : (
              <button
                key={item}
                type="button"
                className={`btn btn-sm ${item === page ? 'btn-primary' : 'btn-secondary'}`}
                aria-current={item === page ? 'page' : undefined}
                disabled={loading}
                onClick={() => onPageChange(item)}
              >
                {item + 1}
              </button>
            ),
          )}

        <button
          type="button"
          className="btn btn-secondary btn-sm"
          disabled={page + 1 >= totalPages || loading}
          onClick={() => onPageChange(page + 1)}
        >
          {t('pagination.next')}
        </button>
      </div>
    </div>
  );
}
