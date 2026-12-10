function pad2(n: number): string {
  return String(n).padStart(2, '0');
}

/**
 * Formats an ISO date string (YYYY-MM-DD or ISO timestamp) as dd/MM/yyyy.
 * Returns '—' when empty or invalid.
 */
export function formatDate(isoDate: string | null | undefined): string {
  if (!isoDate) return '—';
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(isoDate.trim());
  if (!match) return isoDate;
  return `${match[3]}/${match[2]}/${match[1]}`;
}

/**
 * Formats a (year, month) pair as MM/yyyy (e.g. 12/2026).
 */
export function formatMonthYear(year: number, month: number): string {
  if (!Number.isFinite(year) || !Number.isFinite(month) || month < 1 || month > 12) {
    return '—';
  }
  return `${pad2(month)}/${year}`;
}

/**
 * Formats a YYYY-MM string as MM/yyyy.
 */
export function formatMonthValue(ym: string | null | undefined): string {
  if (!ym) return '—';
  const match = /^(\d{4})-(\d{2})$/.exec(ym.trim());
  if (!match) return ym;
  return `${match[2]}/${match[1]}`;
}

/**
 * Formats an ISO date-time string as dd/MM/yyyy HH:mm.
 */
export function formatDateTime(isoDateTime: string | null | undefined): string {
  if (!isoDateTime) return '—';
  const match = /^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/.exec(isoDateTime.trim());
  if (!match) return isoDateTime;
  return `${match[3]}/${match[2]}/${match[1]} ${match[4]}:${match[5]}`;
}
