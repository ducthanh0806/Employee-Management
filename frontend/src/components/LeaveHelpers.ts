import type { LeaveRequestItem, LeaveStatus, LeaveType } from '../types/leave';
import { formatDate } from '../utils/dateFormat';

export const WORK_START = '08:30';
export const WORK_END = '17:30';
export const LUNCH_START = '12:00';
export const LUNCH_END = '13:00';
export const STANDARD_MINUTES_PER_DAY = 480;

export const LEAVE_TYPE_LABEL: Record<LeaveType, string> = {
  ANNUAL: 'Phép năm',
  SICK: 'Nghỉ ốm',
  UNPAID: 'Không lương',
  LATE_ARRIVAL: 'Xin đi muộn',
  EARLY_DEPARTURE: 'Xin về sớm',
  EMERGENCY: 'Nghỉ khẩn cấp',
};

export const LEAVE_STATUS_LABEL: Record<LeaveStatus, string> = {
  PENDING: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  REJECTED: 'Từ chối',
  CANCELLED: 'Đã hủy',
};

export function getLeaveStatusBadgeClass(status: LeaveStatus): string {
  switch (status) {
    case 'APPROVED':
      return 'badge-active';
    case 'PENDING':
      return 'badge-warning';
    case 'REJECTED':
      return 'badge-resigned';
    case 'CANCELLED':
      return 'badge-muted';
  }
}

export function getTodayIsoInVn(): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
  }).format(new Date());
}

export function getCurrentTimeHmInVn(): string {
  return new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Asia/Ho_Chi_Minh',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(new Date());
}

function parseTimeToMinutes(timeStr: string): number | null {
  if (!timeStr) return null;
  const parts = timeStr.split(':');
  if (parts.length < 2) return null;
  const h = Number(parts[0]);
  const m = Number(parts[1]);
  if (Number.isNaN(h) || Number.isNaN(m) || h < 0 || h > 23 || m < 0 || m > 59) {
    return null;
  }
  return h * 60 + m;
}

export function calculateHourlyLeaveMinutes(startTime: string, endTime: string): number {
  const start = parseTimeToMinutes(startTime);
  const end = parseTimeToMinutes(endTime);
  const lunchStart = parseTimeToMinutes(LUNCH_START)!;
  const lunchEnd = parseTimeToMinutes(LUNCH_END)!;
  if (start == null || end == null || end <= start) {
    return 0;
  }
  const overlapStart = Math.max(start, lunchStart);
  const overlapEnd = Math.min(end, lunchEnd);
  const lunchOverlap = overlapEnd > overlapStart ? overlapEnd - overlapStart : 0;
  return Math.max(0, end - start - lunchOverlap);
}

export function addMinutesToHm(timeStr: string, deltaMinutes: number): string {
  const base = parseTimeToMinutes(timeStr);
  if (base == null) return '';
  const total = Math.max(0, Math.min(23 * 60 + 59, base + deltaMinutes));
  const h = String(Math.floor(total / 60)).padStart(2, '0');
  const m = String(total % 60).padStart(2, '0');
  return `${h}:${m}`;
}

export function formatLeaveMinutes(minutes: number): string {
  if (!minutes || minutes <= 0) {
    return '0 phút';
  }
  if (minutes >= STANDARD_MINUTES_PER_DAY && minutes % STANDARD_MINUTES_PER_DAY === 0) {
    const days = minutes / STANDARD_MINUTES_PER_DAY;
    return `${days} ngày`;
  }
  if (minutes > STANDARD_MINUTES_PER_DAY) {
    const days = Math.floor(minutes / STANDARD_MINUTES_PER_DAY);
    const remMin = minutes % STANDARD_MINUTES_PER_DAY;
    const remHours = Math.floor(remMin / 60);
    const remMins = remMin % 60;
    const parts: string[] = [`${days} ngày`];
    if (remHours > 0) parts.push(`${remHours} giờ`);
    if (remMins > 0) parts.push(`${remMins} phút`);
    return parts.join(' ');
  }
  const hours = Math.floor(minutes / 60);
  const mins = minutes % 60;
  if (hours === 0) return `${mins} phút`;
  if (mins === 0) return `${hours} giờ`;
  return `${hours} giờ ${mins} phút`;
}

export function formatQuotaMinutes(minutes: number): string {
  if (!minutes || minutes <= 0) {
    return '0 ngày';
  }
  return formatLeaveMinutes(minutes);
}

export function formatLeaveRange(item: LeaveRequestItem): string {
  const startFormatted = formatDate(item.startDate);
  const endFormatted = formatDate(item.endDate);
  if (item.durationType === 'HOURLY' && item.startTime && item.endTime) {
    return `${startFormatted} (${item.startTime.slice(0, 5)} – ${item.endTime.slice(0, 5)})`;
  }
  return item.startDate === item.endDate
    ? startFormatted
    : `${startFormatted} → ${endFormatted}`;
}

export function countWeekdaysInclusive(
  startIso: string,
  endIso: string,
  holidayDates?: ReadonlySet<string>,
): number {
  if (!startIso || !endIso || endIso < startIso) {
    return 0;
  }
  const [sy, sm, sd] = startIso.split('-').map(Number);
  const [ey, em, ed] = endIso.split('-').map(Number);
  if (!sy || !sm || !sd || !ey || !em || !ed) {
    return 0;
  }
  const cursor = new Date(Date.UTC(sy, sm - 1, sd));
  const end = new Date(Date.UTC(ey, em - 1, ed));
  let count = 0;
  while (cursor <= end) {
    const day = cursor.getUTCDay();
    if (day !== 0 && day !== 6) {
      const iso = cursor.toISOString().slice(0, 10);
      if (!holidayDates || !holidayDates.has(iso)) {
        count += 1;
      }
    }
    cursor.setUTCDate(cursor.getUTCDate() + 1);
  }
  return count;
}
