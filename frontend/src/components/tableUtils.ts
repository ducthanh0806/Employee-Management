export type SortDirection = 'asc' | 'desc';

export interface SortState {
  field: string;
  direction: SortDirection;
}

export const DEFAULT_PAGE_SIZE = 10;
export const PAGE_SIZE_OPTIONS = [5, 10, 20, 50];

export function toggleSort(
  current: SortState | null,
  field: string,
  defaultDirection: SortDirection = 'asc',
): SortState {
  if (current && current.field === field) {
    return {
      field,
      direction: current.direction === 'asc' ? 'desc' : 'asc',
    };
  }
  return { field, direction: defaultDirection };
}

export function toSortParam(sort: SortState | null, fallback?: string): string | undefined {
  return sort ? `${sort.field},${sort.direction}` : fallback;
}

export function compareValues(a: unknown, b: unknown, direction: SortDirection): number {
  const normA = a === '' ? null : a;
  const normB = b === '' ? null : b;
  if (normA == null && normB == null) return 0;
  if (normA == null) return 1;
  if (normB == null) return -1;

  const mult = direction === 'asc' ? 1 : -1;
  if (typeof normA === 'number' && typeof normB === 'number') {
    return (normA - normB) * mult;
  }
  return String(normA).localeCompare(String(normB), 'vi', { numeric: true, sensitivity: 'base' }) * mult;
}

export function sortItems<T>(
  items: T[],
  sort: SortState | null,
  getValue: (item: T, field: string) => unknown,
): T[] {
  if (!sort) {
    return items;
  }
  return [...items].sort((a, b) =>
    compareValues(getValue(a, sort.field), getValue(b, sort.field), sort.direction),
  );
}

export function paginateItems<T>(
  items: T[],
  page: number,
  pageSize: number,
): {
  pageItems: T[];
  totalElements: number;
  totalPages: number;
  safePage: number;
} {
  const totalElements = items.length;
  const totalPages = Math.ceil(totalElements / pageSize);
  const safePage = totalPages === 0 ? 0 : Math.min(Math.max(0, page), totalPages - 1);
  const pageItems = items.slice(safePage * pageSize, (safePage + 1) * pageSize);
  return {
    pageItems,
    totalElements,
    totalPages,
    safePage,
  };
}
