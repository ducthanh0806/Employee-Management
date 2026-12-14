import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useLanguage } from '../context/LanguageContext';
import { formatDate } from '../utils/dateFormat';
import {
  computeHorizontalScrollState,
  type HorizontalScrollState,
} from '../utils/scrollShadow';
import type {
  AttendanceDayDetail,
  AttendanceDayState,
  AttendanceMonthlySummary,
} from '../types/attendance';
import { PencilIcon, PlusIcon } from './ActionIcons';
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

const DAY_OF_WEEK_ORDER: Record<string, number> = {
  MONDAY: 1,
  TUESDAY: 2,
  WEDNESDAY: 3,
  THURSDAY: 4,
  FRIDAY: 5,
  SATURDAY: 6,
  SUNDAY: 7,
};

export const DAY_OF_WEEK_LABEL: Record<string, string> = {
  MONDAY: 'Thứ 2',
  TUESDAY: 'Thứ 3',
  WEDNESDAY: 'Thứ 4',
  THURSDAY: 'Thứ 5',
  FRIDAY: 'Thứ 6',
  SATURDAY: 'Thứ 7',
  SUNDAY: 'Chủ nhật',
};

export const DAY_STATE_LABEL: Record<AttendanceDayState, string> = {
  PRESENT: 'Đúng giờ',
  LATE: 'Đi trễ',
  EARLY_LEAVE: 'Về sớm',
  LATE_AND_EARLY: 'Trễ & về sớm',
  WEEKEND_WORK: 'Làm cuối tuần',
  HOLIDAY_WORK: 'Làm ngày lễ',
  ON_LEAVE: 'Nghỉ phép',
  HOLIDAY: 'Ngày lễ',
  WEEKEND_OFF: 'Cuối tuần',
  PENDING: 'Chưa chấm công',
  ABSENT: 'Vắng mặt',
  NOT_APPLICABLE: '—',
};

export function getDayStateBadgeClass(state: AttendanceDayState): string {
  switch (state) {
    case 'PRESENT':
      return 'badge-active';
    case 'LATE':
    case 'EARLY_LEAVE':
    case 'LATE_AND_EARLY':
      return 'badge-warning';
    case 'ON_LEAVE':
      return 'badge-leave';
    case 'HOLIDAY':
      return 'badge-holiday';
    case 'WEEKEND_WORK':
    case 'HOLIDAY_WORK':
      return 'badge-overtime';
    case 'ABSENT':
      return 'badge-resigned';
    case 'PENDING':
      return 'badge-pending';
    default:
      return 'badge-muted';
  }
}

export function formatMinutesToHours(minutes: number): string {
  if (!minutes) return '0p';
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  if (h === 0) return `${m}p`;
  if (m === 0) return `${h}g`;
  return `${h}g ${m}p`;
}

interface AttendanceSummaryCardsProps {
  summary: AttendanceMonthlySummary;
}

export function AttendanceSummaryCards({ summary }: AttendanceSummaryCardsProps) {
  const { t } = useLanguage();
  return (
    <div className="stats-grid">
      <div className="stat-card stat-card-primary">
        <div className="stat-card-top">
          <span className="stat-label">{t('attendance.card.workedStandard')}</span>
        </div>
        <strong className="stat-value">
          {summary.workedDays} / {summary.standardWorkingDays}
        </strong>
      </div>
      <div className="stat-card stat-card-success">
        <div className="stat-card-top">
          <span className="stat-label">{t('attendance.card.onTime')}</span>
        </div>
        <strong className="stat-value">
          {summary.presentOnTimeDays} {t('common.days')}
        </strong>
      </div>
      <div className="stat-card stat-card-warning">
        <div className="stat-card-top">
          <span className="stat-label">{t('attendance.card.late')}</span>
        </div>
        <strong className="stat-value stat-warning">
          {summary.lateDays} {t('common.days')}
        </strong>
      </div>
      <div className="stat-card stat-card-warning">
        <div className="stat-card-top">
          <span className="stat-label">{t('attendance.card.early')}</span>
        </div>
        <strong className="stat-value stat-warning">
          {summary.earlyLeaveDays} {t('common.days')}
        </strong>
      </div>
      <div className="stat-card stat-card-danger">
        <div className="stat-card-top">
          <span className="stat-label">{t('attendance.card.absent')}</span>
        </div>
        <strong className="stat-value stat-danger">
          {summary.absentDays} {t('common.days')}
        </strong>
      </div>
    </div>
  );
}

interface AttendanceDaysTableProps {
  days: AttendanceDayDetail[];
  hireDate: string;
  todayIso: string;
  canAdjust?: boolean;
  onAdjust?: (day: AttendanceDayDetail) => void;
  initialSelectedDate?: string | null;
  canEditPersonalNote?: boolean;
  onSavePersonalNote?: (workDate: string, note: string | null) => Promise<void>;
}

function formatDayNote(day: AttendanceDayDetail): string | null {
  const holidayName = day.holidayName;
  const note = day.record?.note;
  if (holidayName && note) return `${holidayName} — ${note}`;
  return holidayName || note || null;
}

const WEEKDAY_KEYS = [
  'MONDAY',
  'TUESDAY',
  'WEDNESDAY',
  'THURSDAY',
  'FRIDAY',
  'SATURDAY',
  'SUNDAY',
] as const;

function getCalendarCellClass(state: AttendanceDayState): string {
  switch (state) {
    case 'PRESENT':
      return 'cal-state-present';
    case 'LATE':
    case 'EARLY_LEAVE':
    case 'LATE_AND_EARLY':
      return 'cal-state-warning';
    case 'ABSENT':
      return 'cal-state-absent';
    case 'ON_LEAVE':
      return 'cal-state-leave';
    case 'HOLIDAY':
      return 'cal-state-holiday';
    case 'HOLIDAY_WORK':
    case 'WEEKEND_WORK':
      return 'cal-state-overtime';
    case 'PENDING':
      return 'cal-state-pending';
    default:
      return 'cal-state-muted';
  }
}

function isMissingCheckOut(day: AttendanceDayDetail): boolean {
  return Boolean(
    day.record &&
      day.record.checkInTime &&
      !day.record.checkOutTime &&
      day.record.status !== 'ON_LEAVE',
  );
}

export function AttendanceDaysTable({
  days,
  hireDate,
  todayIso,
  canAdjust = false,
  onAdjust,
  initialSelectedDate = null,
  canEditPersonalNote = false,
  onSavePersonalNote,
}: AttendanceDaysTableProps) {
  const { t } = useLanguage();
  const [searchParams, setSearchParams] = useSearchParams();
  const [viewMode, setViewMode] = useState<'calendar' | 'list'>('calendar');
  const [selectedDate, setSelectedDate] = useState<string | null>(() => {
    if (initialSelectedDate && days.some((d) => d.date === initialSelectedDate)) {
      return initialSelectedDate;
    }
    return null;
  });
  const [sort, setSort] = useState<SortState | null>({ field: 'date', direction: 'asc' });
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [personalNoteDraft, setPersonalNoteDraft] = useState('');
  const [savingPersonalNote, setSavingPersonalNote] = useState(false);
  const [personalNoteError, setPersonalNoteError] = useState<string | null>(null);
  const [personalNoteFeedback, setPersonalNoteFeedback] = useState<string | null>(null);
  const listScrollRef = useRef<HTMLDivElement | null>(null);
  const [listScrollState, setListScrollState] = useState<HorizontalScrollState>({
    isScrolledLeft: false,
    canScrollRight: false,
  });

  const updateListScrollState = useCallback(() => {
    const el = listScrollRef.current;
    if (!el) return;
    const next = computeHorizontalScrollState(
      el.scrollLeft,
      el.clientWidth,
      el.scrollWidth,
    );
    setListScrollState((prev) =>
      prev.isScrolledLeft === next.isScrolledLeft &&
      prev.canScrollRight === next.canScrollRight
        ? prev
        : next,
    );
  }, []);

  useEffect(() => {
    if (initialSelectedDate && days.some((d) => d.date === initialSelectedDate)) {
      setSelectedDate(initialSelectedDate);
      setViewMode('calendar');
    }
  }, [initialSelectedDate, days]);

  const effectiveSelectedDay = useMemo(() => {
    if (!selectedDate || days.length === 0) return null;
    return days.find((d) => d.date === selectedDate) ?? null;
  }, [days, selectedDate]);

  const closeDayModal = useCallback(() => {
    setSelectedDate(null);
    if (searchParams.has('date')) {
      const next = new URLSearchParams(searchParams);
      next.delete('date');
      setSearchParams(next, { replace: true });
    }
  }, [searchParams, setSearchParams]);

  useEffect(() => {
    if (!effectiveSelectedDay) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.stopPropagation();
        closeDayModal();
      }
    };
    document.addEventListener('keydown', handleKeyDown, true);
    return () => document.removeEventListener('keydown', handleKeyDown, true);
  }, [effectiveSelectedDay, closeDayModal]);

  useEffect(() => {
    setPersonalNoteDraft(effectiveSelectedDay?.personalNote ?? '');
    setPersonalNoteError(null);
    setPersonalNoteFeedback(null);
  }, [effectiveSelectedDay?.date, effectiveSelectedDay?.personalNote]);

  const handleSaveNote = async (nextNote: string | null) => {
    if (!effectiveSelectedDay || !onSavePersonalNote) return;
    setSavingPersonalNote(true);
    setPersonalNoteError(null);
    setPersonalNoteFeedback(null);
    try {
      await onSavePersonalNote(effectiveSelectedDay.date, nextNote);
      setPersonalNoteFeedback(
        nextNote && nextNote.trim()
          ? t('attendance.personalNoteSaved')
          : t('attendance.personalNoteCleared'),
      );
    } catch (err) {
      setPersonalNoteError(
        err instanceof Error ? err.message : t('attendance.personalNoteSaveError'),
      );
    } finally {
      setSavingPersonalNote(false);
    }
  };

  const calendarSlots = useMemo(() => {
    if (days.length === 0) return [];
    const leadingEmpty = (DAY_OF_WEEK_ORDER[days[0].dayOfWeek] ?? 1) - 1;
    const totalWithLeading = leadingEmpty + days.length;
    const trailingEmpty = (7 - (totalWithLeading % 7)) % 7;
    const slots: Array<AttendanceDayDetail | null> = [];
    for (let i = 0; i < leadingEmpty; i += 1) {
      slots.push(null);
    }
    for (const day of days) {
      slots.push(day);
    }
    for (let i = 0; i < trailingEmpty; i += 1) {
      slots.push(null);
    }
    return slots;
  }, [days]);

  const sortedDays = useMemo(
    () =>
      sortItems(days, sort, (day, field) => {
        const rec = day.record;
        switch (field) {
          case 'date':
            return day.date;
          case 'dayOfWeek':
            return DAY_OF_WEEK_ORDER[day.dayOfWeek] ?? 99;
          case 'checkInTime':
            return rec?.checkInTime ?? null;
          case 'checkOutTime':
            return rec?.checkOutTime ?? null;
          case 'workMinutes':
            return rec ? rec.workMinutes : null;
          case 'overtimeMinutes':
            return rec && rec.overtimeMinutes > 0 ? rec.overtimeMinutes : null;
          case 'lateMinutes':
            return rec && rec.lateMinutes > 0 ? rec.lateMinutes : null;
          case 'earlyLeaveMinutes':
            return rec && rec.earlyLeaveMinutes > 0 ? rec.earlyLeaveMinutes : null;
          case 'dayState':
            return DAY_STATE_LABEL[day.dayState] ?? day.dayState;
          case 'note':
            return formatDayNote(day);
          default:
            return null;
        }
      }),
    [days, sort],
  );

  const { pageItems, totalElements, totalPages, safePage } = useMemo(
    () => paginateItems(sortedDays, page, pageSize),
    [sortedDays, page, pageSize],
  );

  const handleSort = (field: string) => {
    setSort((prev) => toggleSort(prev, field));
    setPage(0);
  };

  const handlePageSizeChange = (nextSize: number) => {
    setPageSize(nextSize);
    setPage(0);
  };

  useEffect(() => {
    if (viewMode === 'list' && listScrollRef.current) {
      listScrollRef.current.scrollTop = 0;
    }
    updateListScrollState();
  }, [viewMode, safePage, pageSize, sort, updateListScrollState]);

  useEffect(() => {
    if (viewMode !== 'list') return;
    const el = listScrollRef.current;
    if (!el) return;
    updateListScrollState();
    const handleScroll = () => updateListScrollState();
    el.addEventListener('scroll', handleScroll, { passive: true });
    window.addEventListener('resize', handleScroll);

    let observer: ResizeObserver | null = null;
    if (typeof ResizeObserver !== 'undefined') {
      observer = new ResizeObserver(handleScroll);
      observer.observe(el);
      const tableEl = el.querySelector('table');
      if (tableEl) observer.observe(tableEl);
    }
    return () => {
      el.removeEventListener('scroll', handleScroll);
      window.removeEventListener('resize', handleScroll);
      observer?.disconnect();
    };
  }, [viewMode, updateListScrollState]);

  const selectedRec = effectiveSelectedDay?.record ?? null;
  const selectedAdjustable =
    effectiveSelectedDay !== null &&
    canAdjust &&
    !!onAdjust &&
    effectiveSelectedDay.date <= todayIso &&
    effectiveSelectedDay.date >= hireDate;

  return (
    <>
      <div className="attendance-view-toolbar">
        {viewMode === 'calendar' ? (
          <div className="calendar-legend">
            <span className="calendar-legend-item">
              <span className="calendar-dot dot-present" />
              {t('attendance.legend.present')}
            </span>
            <span className="calendar-legend-item">
              <span className="calendar-dot dot-warning" />
              {t('attendance.legend.warning')}
            </span>
            <span className="calendar-legend-item">
              <span className="calendar-dot dot-leave" />
              {t('attendance.legend.leave')}
            </span>
            <span className="calendar-legend-item">
              <span className="calendar-dot dot-holiday" />
              {t('attendance.legend.holiday')}
            </span>
            <span className="calendar-legend-item">
              <span className="calendar-dot dot-overtime" />
              {t('attendance.legend.overtime')}
            </span>
            <span className="calendar-legend-item">
              <span className="calendar-dot dot-absent" />
              {t('attendance.legend.absent')}
            </span>
            <span className="calendar-legend-item">
              <span className="calendar-dot dot-muted" />
              {t('attendance.legend.muted')}
            </span>
          </div>
        ) : (
          <div />
        )}

        <div className="view-toggle" role="group" aria-label={t('attendance.viewCalendar')}>
          <button
            type="button"
            className={`view-toggle-btn ${viewMode === 'calendar' ? 'active' : ''}`}
            onClick={() => setViewMode('calendar')}
          >
            {t('attendance.viewCalendar')}
          </button>
          <button
            type="button"
            className={`view-toggle-btn ${viewMode === 'list' ? 'active' : ''}`}
            onClick={() => setViewMode('list')}
          >
            {t('attendance.viewList')}
          </button>
        </div>
      </div>

      {viewMode === 'calendar' ? (
        <>
          <div className="attendance-calendar-scroll">
            <div className="attendance-calendar-weekdays">
              {WEEKDAY_KEYS.map((dayKey, idx) => (
                <div
                  key={dayKey}
                  className={`calendar-weekday ${idx >= 5 ? 'is-weekend' : ''}`}
                >
                  {t(`attendance.weekday.${dayKey}`)}
                </div>
              ))}
            </div>

            <div className="attendance-calendar-grid">
              {calendarSlots.map((day, idx) => {
                if (!day) {
                  return <div key={`empty-${idx}`} className="calendar-cell-empty" />;
                }
                const rec = day.record;
                const dayNumber = Number(day.date.slice(8, 10));
                const isToday = day.date === todayIso;
                const isSelected = effectiveSelectedDay?.date === day.date;
                const isFuture = day.date > todayIso;
                const isBeforeHire = day.date < hireDate;
                const cellAdjustable = canAdjust && !!onAdjust && !isFuture && !isBeforeHire;
                const showInlineAdjustBtn =
                  cellAdjustable && (rec !== null || (!day.weekend && !day.holiday));
                const missingCheckOut = isMissingCheckOut(day);

                return (
                  <div
                    key={day.date}
                    role="button"
                    tabIndex={0}
                    className={`calendar-cell ${getCalendarCellClass(day.dayState)} ${
                      isToday ? 'is-today' : ''
                    } ${isFuture ? 'is-future' : ''} ${isSelected ? 'is-selected' : ''}`}
                    onClick={() => setSelectedDate(day.date)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') {
                        e.preventDefault();
                        setSelectedDate(day.date);
                      }
                    }}
                  >
                    <div className="calendar-cell-top">
                      <span className="calendar-day-num">
                        {dayNumber}
                        {isToday && <span className="calendar-today-tag">{t('common.today')}</span>}
                      </span>
                    </div>

                    <div className="calendar-cell-body">
                      {rec && (rec.checkInTime || rec.checkOutTime) && (
                        <>
                          <div className="calendar-time">
                            {rec.checkInTime ? rec.checkInTime.slice(0, 5) : '—'} –{' '}
                            {rec.checkOutTime ? rec.checkOutTime.slice(0, 5) : '—'}
                          </div>
                          {missingCheckOut && (
                            <span className="calendar-missing-checkout-tag">
                              {t('attendance.notCheckedOut')}
                            </span>
                          )}
                        </>
                      )}
                      {day.holiday ? (
                        <div
                          className="calendar-holiday-tag"
                          title={day.holidayName || t('attendance.state.HOLIDAY')}
                        >
                          {day.holidayName || t('attendance.state.HOLIDAY')}
                        </div>
                      ) : day.dayState === 'ON_LEAVE' ? (
                        <div className="calendar-leave-tag">{t('attendance.state.ON_LEAVE')}</div>
                      ) : day.dayState === 'PENDING' ? (
                        <div className="calendar-status-pending">{t('attendance.state.PENDING')}</div>
                      ) : null}
                    </div>

                    {showInlineAdjustBtn && (
                      <div className="calendar-cell-footer">
                        <button
                          type="button"
                          className="calendar-cell-action-btn"
                          onClick={(e) => {
                            e.stopPropagation();
                            onAdjust!(day);
                          }}
                        >
                          {rec ? t('attendance.editDay') : t('attendance.addDay')}
                        </button>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          </div>

          {effectiveSelectedDay && (
            <div
              className="modal-backdrop modal-backdrop-nested"
              onClick={closeDayModal}
            >
              <div
                className="modal calendar-day-modal"
                role="dialog"
                aria-modal="true"
                onClick={(e) => e.stopPropagation()}
              >
                <div className="modal-header">
                  <div className="calendar-detail-title">
                    <strong>
                      {t(`attendance.weekday.${effectiveSelectedDay.dayOfWeek}`)},{' '}
                      {formatDate(effectiveSelectedDay.date)}
                    </strong>
                    <span
                      className={`badge ${getDayStateBadgeClass(effectiveSelectedDay.dayState)}`}
                    >
                      {t(`attendance.state.${effectiveSelectedDay.dayState}`)}
                    </span>
                    {isMissingCheckOut(effectiveSelectedDay) && (
                      <span className="badge badge-missing-checkout">
                        {t('attendance.notCheckedOut')}
                      </span>
                    )}
                    {selectedRec?.manualAdjusted && (
                      <span className="badge badge-muted">{t('attendance.manualAdjusted')}</span>
                    )}
                  </div>

                  <div className="actions">
                    {selectedAdjustable && (
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        onClick={() => {
                          closeDayModal();
                          onAdjust(effectiveSelectedDay);
                        }}
                      >
                        {selectedRec ? t('attendance.editDay') : t('attendance.addDay')}
                      </button>
                    )}
                    <button
                      type="button"
                      className="modal-close-btn"
                      onClick={closeDayModal}
                      aria-label={t('common.close')}
                      title={t('common.close')}
                    >
                      ×
                    </button>
                  </div>
                </div>

                {canAdjust && !!onAdjust && !selectedAdjustable && (
                  <div className="calendar-locked-banner">
                    {effectiveSelectedDay.date > todayIso
                      ? t('attendance.futureLockedNote')
                      : t('attendance.beforeHireLockedNote', { hireDate: formatDate(hireDate) })}
                  </div>
                )}

                <div className="detail-grid">
                  <div className="detail-item">
                    <label>Check-in / Check-out</label>
                    <strong>
                      {selectedRec && (selectedRec.checkInTime || selectedRec.checkOutTime)
                        ? `${selectedRec.checkInTime ? selectedRec.checkInTime.slice(0, 5) : '—'} – ${
                            selectedRec.checkOutTime ? selectedRec.checkOutTime.slice(0, 5) : '—'
                          }`
                        : '—'}
                    </strong>
                  </div>
                  <div className="detail-item">
                    <label>{t('attendance.workRegularOt')}</label>
                    <span>
                      {selectedRec
                        ? `${formatMinutesToHours(selectedRec.workMinutes)} (${formatMinutesToHours(
                            selectedRec.regularMinutes,
                          )} • OT ${formatMinutesToHours(selectedRec.overtimeMinutes)})`
                        : '—'}
                    </span>
                  </div>
                  <div className="detail-item">
                    <label>{t('attendance.lateEarly')}</label>
                    <span>
                      {selectedRec &&
                      (selectedRec.lateMinutes > 0 || selectedRec.earlyLeaveMinutes > 0)
                        ? `${selectedRec.lateMinutes}m • ${selectedRec.earlyLeaveMinutes}m`
                        : '—'}
                    </span>
                  </div>
                  <div className="detail-item">
                    <label>{t('attendance.noteHoliday')}</label>
                    <span>{formatDayNote(effectiveSelectedDay) || '—'}</span>
                  </div>
                  {selectedRec?.adjustedByName && (
                    <div className="detail-item full-width">
                      <label>{t('attendance.adjustedBy')}</label>
                      <span>{selectedRec.adjustedByName}</span>
                    </div>
                  )}
                </div>

                {canEditPersonalNote && onSavePersonalNote ? (
                  <div className="calendar-personal-note-section">
                    <div className="form-group">
                      <label htmlFor="calendar-personal-note-input">
                        {t('attendance.personalNoteLabel')}
                      </label>
                      <textarea
                        id="calendar-personal-note-input"
                        rows={4}
                        maxLength={500}
                        value={personalNoteDraft}
                        onChange={(e) => setPersonalNoteDraft(e.target.value)}
                        placeholder={t('attendance.personalNotePlaceholder')}
                        disabled={savingPersonalNote}
                      />
                      <span className="helper-note">{t('attendance.personalNoteHint')}</span>
                    </div>
                    {personalNoteError && <div className="error-text">{personalNoteError}</div>}
                    {personalNoteFeedback && (
                      <div className="calendar-personal-note-feedback">{personalNoteFeedback}</div>
                    )}
                    <div className="calendar-personal-note-actions">
                      {effectiveSelectedDay.personalNote && (
                        <button
                          type="button"
                          className="btn btn-secondary btn-sm"
                          disabled={savingPersonalNote}
                          onClick={() => void handleSaveNote(null)}
                        >
                          {t('attendance.personalNoteClear')}
                        </button>
                      )}
                      <button
                        type="button"
                        className="btn btn-primary btn-sm"
                        disabled={savingPersonalNote}
                        onClick={() => void handleSaveNote(personalNoteDraft)}
                      >
                        {savingPersonalNote
                          ? t('attendance.personalNoteSaving')
                          : t('attendance.personalNoteSave')}
                      </button>
                    </div>
                  </div>
                ) : (
                  effectiveSelectedDay.personalNote && (
                    <div className="calendar-personal-note-section">
                      <div className="detail-item full-width">
                        <label>{t('attendance.personalNoteLabel')}</label>
                        <span>{effectiveSelectedDay.personalNote}</span>
                      </div>
                    </div>
                  )
                )}
              </div>
            </div>
          )}
        </>
      ) : (
        <>
          <div
            className={`attendance-days-scroll-wrap${
              listScrollState.canScrollRight ? ' can-scroll-right' : ''
            }`}
          >
            <div
              ref={listScrollRef}
              className={`${
                canAdjust
                  ? 'table-wrapper table-wrapper-sticky'
                  : 'table-wrapper table-wrapper-sticky table-no-sticky-last-col'
              } data-table-scroll attendance-days-scroll${
                listScrollState.isScrolledLeft ? ' is-scrolled-left' : ''
              }${listScrollState.canScrollRight ? ' can-scroll-right' : ''}`}
              tabIndex={0}
              role="region"
              aria-label={t('attendance.viewList')}
            >
              <table className="table-tabular">
                <thead>
                  <tr>
                    <SortableHeader label={t('attendance.col.date')} field="date" sort={sort} onSort={handleSort} />
                    <SortableHeader label={t('attendance.col.dayOfWeek')} field="dayOfWeek" sort={sort} onSort={handleSort} />
                    <SortableHeader label="Check-in" field="checkInTime" sort={sort} onSort={handleSort} />
                    <SortableHeader label="Check-out" field="checkOutTime" sort={sort} onSort={handleSort} />
                    <SortableHeader label={t('attendance.col.work')} field="workMinutes" sort={sort} onSort={handleSort} />
                    <SortableHeader label={t('attendance.col.overtime')} field="overtimeMinutes" sort={sort} onSort={handleSort} />
                    <SortableHeader label={t('attendance.card.late')} field="lateMinutes" sort={sort} onSort={handleSort} />
                    <SortableHeader label={t('attendance.card.early')} field="earlyLeaveMinutes" sort={sort} onSort={handleSort} />
                    <SortableHeader label={t('attendance.col.status')} field="dayState" sort={sort} onSort={handleSort} />
                    <SortableHeader label={t('attendance.col.note')} field="note" sort={sort} onSort={handleSort} />
                    {canAdjust && <th>{t('common.actions')}</th>}
                  </tr>
                </thead>
                <tbody>
                  {pageItems.map((day) => {
                    const rec = day.record;
                    const adjustable =
                      canAdjust && onAdjust && day.date <= todayIso && day.date >= hireDate;

                    return (
                      <tr
                        key={day.date}
                        className={day.weekend || day.holiday ? 'row-weekend' : undefined}
                      >
                        <td>{formatDate(day.date)}</td>
                        <td>{t(`attendance.weekday.${day.dayOfWeek}`)}</td>
                        <td>{rec?.checkInTime ? rec.checkInTime.slice(0, 5) : '—'}</td>
                        <td>{rec?.checkOutTime ? rec.checkOutTime.slice(0, 5) : '—'}</td>
                        <td>{rec ? formatMinutesToHours(rec.workMinutes) : '—'}</td>
                        <td>
                          {rec && rec.overtimeMinutes > 0
                            ? formatMinutesToHours(rec.overtimeMinutes)
                            : '—'}
                        </td>
                        <td>{rec && rec.lateMinutes > 0 ? `${rec.lateMinutes}p` : '—'}</td>
                        <td>{rec && rec.earlyLeaveMinutes > 0 ? `${rec.earlyLeaveMinutes}p` : '—'}</td>
                        <td>
                          <span className={`badge ${getDayStateBadgeClass(day.dayState)}`}>
                            {t(`attendance.state.${day.dayState}`)}
                          </span>
                          {isMissingCheckOut(day) && (
                            <span className="badge badge-missing-checkout" style={{ marginLeft: 4 }}>
                              {t('attendance.notCheckedOut')}
                            </span>
                          )}
                          {rec?.manualAdjusted && (
                            <span className="badge badge-muted" style={{ marginLeft: 4 }}>
                              {t('attendance.manualAdjusted')}
                            </span>
                          )}
                        </td>
                        <td>
                          <div>{formatDayNote(day) || (day.personalNote ? '' : '—')}</div>
                          {day.personalNote && (
                            <div className="helper-note calendar-list-personal-note">
                              {day.personalNote}
                            </div>
                          )}
                        </td>
                        {canAdjust && (
                          <td>
                            <RowActions
                              ariaLabel={t('common.actions')}
                              actions={
                                adjustable
                                  ? [
                                      {
                                        key: 'adjust',
                                        label: `${rec ? t('attendance.editDay') : t('attendance.addDay')}: ${formatDate(day.date)}`,
                                        icon: rec ? <PencilIcon /> : <PlusIcon />,
                                        onClick: () => onAdjust(day),
                                      },
                                    ]
                                  : []
                              }
                            />
                          </td>
                        )}
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </div>

          <PaginationBar
            page={safePage}
            pageSize={pageSize}
            totalElements={totalElements}
            totalPages={totalPages}
            itemLabel={t('common.day')}
            onPageChange={setPage}
            onPageSizeChange={handlePageSizeChange}
          />
        </>
      )}
    </>
  );
}
