import type { SortState } from './tableUtils';

interface SortableHeaderProps {
  label: string;
  field: string;
  sort: SortState | null;
  onSort: (field: string) => void;
  className?: string;
}

export function SortableHeader({
  label,
  field,
  sort,
  onSort,
  className,
}: SortableHeaderProps) {
  const isActive = sort?.field === field;
  const ariaSort = isActive ? (sort.direction === 'asc' ? 'ascending' : 'descending') : 'none';

  return (
    <th aria-sort={ariaSort} className={`sortable-th${className ? ` ${className}` : ''}`}>
      <button
        type="button"
        className={`sort-header-btn${isActive ? ' active' : ''}`}
        onClick={() => onSort(field)}
      >
        <span>{label}</span>
        <span
          className={`sort-icon ${isActive ? 'sort-icon-active' : 'sort-icon-inactive'}`}
          aria-hidden="true"
        >
          {isActive ? (sort.direction === 'asc' ? '▲' : '▼') : '⇅'}
        </span>
      </button>
    </th>
  );
}
