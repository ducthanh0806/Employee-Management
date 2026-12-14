import { useEffect, useRef, useState, type RefObject } from 'react';
import { createPortal } from 'react-dom';
import { useLanguage } from '../context/LanguageContext';
import type { Language } from '../i18n/translations';
import { formatDate, formatMonthYear } from '../utils/dateFormat';

interface PickerLocaleConfig {
  monthsShort: string[];
  weekdays: string[];
  thisMonth: string;
  today: string;
  clear: string;
  placeholder: string;
  formatMonth: (year: number, month: number) => string;
  formatDate: (year: number, month: number, day: number) => string;
}

const EN_MONTHS_FULL = [
  'January',
  'February',
  'March',
  'April',
  'May',
  'June',
  'July',
  'August',
  'September',
  'October',
  'November',
  'December',
];

const FR_MONTHS_FULL = [
  'Janvier',
  'Février',
  'Mars',
  'Avril',
  'Mai',
  'Juin',
  'Juillet',
  'Août',
  'Septembre',
  'Octobre',
  'Novembre',
  'Décembre',
];

function pad2(n: number): string {
  return String(n).padStart(2, '0');
}

const PICKER_LOCALES: Record<Language, PickerLocaleConfig> = {
  vi: {
    monthsShort: [
      'Th 1',
      'Th 2',
      'Th 3',
      'Th 4',
      'Th 5',
      'Th 6',
      'Th 7',
      'Th 8',
      'Th 9',
      'Th 10',
      'Th 11',
      'Th 12',
    ],
    weekdays: ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'],
    thisMonth: 'Tháng này',
    today: 'Hôm nay',
    clear: 'Xóa',
    placeholder: 'Chọn ngày',
    formatMonth: (y, m) => formatMonthYear(y, m),
    formatDate: (y, m, d) => formatDate(`${y}-${pad2(m)}-${pad2(d)}`),
  },
  en: {
    monthsShort: ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'],
    weekdays: ['Mo', 'Tu', 'We', 'Th', 'Fr', 'Sa', 'Su'],
    thisMonth: 'This month',
    today: 'Today',
    clear: 'Clear',
    placeholder: 'Select date',
    formatMonth: (y, m) => `${EN_MONTHS_FULL[m - 1] ?? m} ${y}`,
    formatDate: (y, m, d) => `${pad2(m)}/${pad2(d)}/${y}`,
  },
  fr: {
    monthsShort: [
      'Janv.',
      'Févr.',
      'Mars',
      'Avr.',
      'Mai',
      'Juin',
      'Juil.',
      'Août',
      'Sept.',
      'Oct.',
      'Nov.',
      'Déc.',
    ],
    weekdays: ['Lu', 'Ma', 'Me', 'Je', 'Ve', 'Sa', 'Di'],
    thisMonth: 'Ce mois-ci',
    today: "Aujourd'hui",
    clear: 'Effacer',
    placeholder: 'Choisir une date',
    formatMonth: (y, m) => `${FR_MONTHS_FULL[m - 1] ?? m} ${y}`,
    formatDate: (y, m, d) => `${pad2(d)}/${pad2(m)}/${y}`,
  },
  zh: {
    monthsShort: ['1月', '2月', '3月', '4月', '5月', '6月', '7月', '8月', '9月', '10月', '11月', '12月'],
    weekdays: ['一', '二', '三', '四', '五', '六', '日'],
    thisMonth: '本月',
    today: '今天',
    clear: '清除',
    placeholder: '选择日期',
    formatMonth: (y, m) => `${y}年${m}月`,
    formatDate: (y, m, d) => `${y}/${pad2(m)}/${pad2(d)}`,
  },
  ja: {
    monthsShort: ['1月', '2月', '3月', '4月', '5月', '6月', '7月', '8月', '9月', '10月', '11月', '12月'],
    weekdays: ['月', '火', '水', '木', '金', '土', '日'],
    thisMonth: '今月',
    today: '今日',
    clear: 'クリア',
    placeholder: '日付を選択',
    formatMonth: (y, m) => `${y}年${m}月`,
    formatDate: (y, m, d) => `${y}/${pad2(m)}/${pad2(d)}`,
  },
};

function toYearMonth(year: number, month: number): string {
  return `${year}-${pad2(month)}`;
}

function toIsoDate(year: number, month: number, day: number): string {
  return `${year}-${pad2(month)}-${pad2(day)}`;
}

function parseYearMonth(value: string): { year: number; month: number } {
  const match = /^(\d{4})-(\d{2})$/.exec(value);
  if (match) {
    const year = Number(match[1]);
    const month = Number(match[2]);
    if (month >= 1 && month <= 12) {
      return { year, month };
    }
  }
  const now = new Date();
  return { year: now.getFullYear(), month: now.getMonth() + 1 };
}

function parseIsoDate(value: string): { year: number; month: number; day: number } | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  if (!match) return null;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  if (month < 1 || month > 12 || day < 1 || day > 31) return null;
  return { year, month, day };
}

function useDismissPopover(
  open: boolean,
  wrapperRef: RefObject<HTMLDivElement | null>,
  popoverRef: RefObject<HTMLDivElement | null>,
  triggerRef: RefObject<HTMLButtonElement | null>,
  onClose: () => void,
) {
  useEffect(() => {
    if (!open) return;

    const handleMouseDown = (event: MouseEvent) => {
      const target = event.target as Node;
      const inWrapper = wrapperRef.current?.contains(target) ?? false;
      const inPopover = popoverRef.current?.contains(target) ?? false;
      if (!inWrapper && !inPopover) {
        onClose();
      }
    };

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.stopPropagation();
        onClose();
        triggerRef.current?.focus();
      }
    };

    const handleScroll = (event: Event) => {
      const target = event.target as Node | null;
      if (popoverRef.current && target && popoverRef.current.contains(target)) {
        return;
      }
      onClose();
    };

    const handleResize = () => {
      onClose();
    };

    document.addEventListener('mousedown', handleMouseDown);
    document.addEventListener('keydown', handleKeyDown);
    window.addEventListener('scroll', handleScroll, true);
    window.addEventListener('resize', handleResize);
    return () => {
      document.removeEventListener('mousedown', handleMouseDown);
      document.removeEventListener('keydown', handleKeyDown);
      window.removeEventListener('scroll', handleScroll, true);
      window.removeEventListener('resize', handleResize);
    };
  }, [open, wrapperRef, popoverRef, triggerRef, onClose]);
}

function computeFixedPopoverPosition(
  el: HTMLElement | null,
  estimatedHeight: number,
  estimatedWidth: number,
): { top: number; left: number } {
  if (!el || typeof window === 'undefined') return { top: 8, left: 8 };
  const rect = el.getBoundingClientRect();
  const spaceBelow = window.innerHeight - rect.bottom;
  const spaceAbove = rect.top;
  const openUp = spaceBelow < estimatedHeight && spaceAbove > spaceBelow;
  const top = openUp
    ? Math.max(8, rect.top - estimatedHeight - 6)
    : Math.min(rect.bottom + 6, Math.max(8, window.innerHeight - estimatedHeight - 8));
  const left = Math.max(
    8,
    Math.min(
      rect.left + estimatedWidth > window.innerWidth - 8
        ? rect.right - estimatedWidth
        : rect.left,
      window.innerWidth - estimatedWidth - 8,
    ),
  );
  return { top, left };
}

function CalendarIcon() {
  return (
    <svg
      className="custom-picker-icon"
      width="16"
      height="16"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <rect x="3" y="4" width="18" height="18" rx="2" ry="2" />
      <line x1="16" y1="2" x2="16" y2="6" />
      <line x1="8" y1="2" x2="8" y2="6" />
      <line x1="3" y1="10" x2="21" y2="10" />
    </svg>
  );
}

function ChevronLeftIcon() {
  return (
    <svg
      width="15"
      height="15"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2.2"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <polyline points="15 18 9 12 15 6" />
    </svg>
  );
}

function ChevronRightIcon() {
  return (
    <svg
      width="15"
      height="15"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2.2"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <polyline points="9 18 15 12 9 6" />
    </svg>
  );
}

export interface MonthPickerProps {
  value: string;
  onChange: (value: string) => void;
  min?: string;
  max?: string;
  id?: string;
  disabled?: boolean;
  className?: string;
  ariaLabel?: string;
}

export function MonthPicker({
  value,
  onChange,
  min,
  max,
  id,
  disabled = false,
  className,
  ariaLabel,
}: MonthPickerProps) {
  const { language } = useLanguage();
  const locale = PICKER_LOCALES[language] ?? PICKER_LOCALES.vi;

  const parsed = parseYearMonth(value);
  const now = new Date();
  const currentYear = now.getFullYear();
  const currentMonth = now.getMonth() + 1;
  const currentYm = toYearMonth(currentYear, currentMonth);

  const [open, setOpen] = useState(false);
  const [view, setView] = useState<'months' | 'years'>('months');
  const [displayYear, setDisplayYear] = useState(parsed.year);
  const [yearRangeStart, setYearRangeStart] = useState(() => Math.floor(parsed.year / 12) * 12);
  const [coords, setCoords] = useState({ top: 0, left: 0 });
  const wrapperRef = useRef<HTMLDivElement | null>(null);
  const triggerRef = useRef<HTMLButtonElement | null>(null);
  const popoverRef = useRef<HTMLDivElement | null>(null);

  useDismissPopover(open, wrapperRef, popoverRef, triggerRef, () => setOpen(false));

  const isMonthDisabled = (ym: string) => Boolean((min && ym < min) || (max && ym > max));
  const isYearDisabled = (y: number) =>
    Boolean((min && toYearMonth(y, 12) < min) || (max && toYearMonth(y, 1) > max));

  const handleToggle = () => {
    if (disabled) return;
    if (!open) {
      setCoords(computeFixedPopoverPosition(wrapperRef.current, 300, 280));
      setDisplayYear(parsed.year);
      setYearRangeStart(Math.floor(parsed.year / 12) * 12);
      setView('months');
    }
    setOpen((prev) => !prev);
  };

  const displayLabel = value ? locale.formatMonth(parsed.year, parsed.month) : '';
  const thisMonthDisabled = isMonthDisabled(currentYm);

  const monthPopover =
    open && typeof document !== 'undefined'
      ? createPortal(
          <div
            ref={popoverRef}
            className="custom-picker-popover custom-picker-popover-portal"
            role="dialog"
            aria-label={ariaLabel}
            style={{ top: coords.top, left: coords.left }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="custom-picker-header">
              <button
                type="button"
                className="custom-picker-nav-btn"
                onClick={() => {
                  if (view === 'months') {
                    setDisplayYear((y) => y - 1);
                  } else {
                    setYearRangeStart((s) => s - 12);
                  }
                }}
              >
                <ChevronLeftIcon />
              </button>

              <button
                type="button"
                className="custom-picker-title-btn"
                onClick={() => {
                  if (view === 'months') {
                    setYearRangeStart(Math.floor(displayYear / 12) * 12);
                    setView('years');
                  } else {
                    setView('months');
                  }
                }}
              >
                {view === 'months' ? displayYear : `${yearRangeStart} – ${yearRangeStart + 11}`}
              </button>

              <button
                type="button"
                className="custom-picker-nav-btn"
                onClick={() => {
                  if (view === 'months') {
                    setDisplayYear((y) => y + 1);
                  } else {
                    setYearRangeStart((s) => s + 12);
                  }
                }}
              >
                <ChevronRightIcon />
              </button>
            </div>

            {view === 'months' ? (
              <div className="custom-picker-month-grid">
                {locale.monthsShort.map((label, idx) => {
                  const m = idx + 1;
                  const ym = toYearMonth(displayYear, m);
                  const isSelected = ym === value;
                  const isCurrent = ym === currentYm;
                  const itemDisabled = isMonthDisabled(ym);
                  return (
                    <button
                      key={ym}
                      type="button"
                      disabled={itemDisabled}
                      className={`custom-picker-month-btn${isSelected ? ' active' : ''}${
                        isCurrent ? ' today' : ''
                      }`}
                      onClick={() => {
                        if (itemDisabled) return;
                        onChange(ym);
                        setOpen(false);
                        triggerRef.current?.focus();
                      }}
                    >
                      {label}
                    </button>
                  );
                })}
              </div>
            ) : (
              <div className="custom-picker-month-grid">
                {Array.from({ length: 12 }, (_, idx) => {
                  const y = yearRangeStart + idx;
                  const isSelected = y === parsed.year;
                  const isCurrent = y === currentYear;
                  const itemDisabled = isYearDisabled(y);
                  return (
                    <button
                      key={y}
                      type="button"
                      disabled={itemDisabled}
                      className={`custom-picker-month-btn${isSelected ? ' active' : ''}${
                        isCurrent ? ' today' : ''
                      }`}
                      onClick={() => {
                        if (itemDisabled) return;
                        setDisplayYear(y);
                        setView('months');
                      }}
                    >
                      {y}
                    </button>
                  );
                })}
              </div>
            )}

            <div className="custom-picker-footer">
              <span />
              <button
                type="button"
                className="custom-picker-footer-btn"
                disabled={thisMonthDisabled}
                onClick={() => {
                  if (thisMonthDisabled) return;
                  onChange(currentYm);
                  setOpen(false);
                  triggerRef.current?.focus();
                }}
              >
                {locale.thisMonth}
              </button>
            </div>
          </div>,
          document.body,
        )
      : null;

  return (
    <div ref={wrapperRef} className={`custom-picker${className ? ` ${className}` : ''}`}>
      <button
        ref={triggerRef}
        id={id}
        type="button"
        className={`custom-picker-trigger${open ? ' open' : ''}`}
        disabled={disabled}
        aria-label={ariaLabel}
        aria-haspopup="dialog"
        aria-expanded={open}
        onClick={handleToggle}
      >
        <span className="custom-picker-value">{displayLabel}</span>
        <CalendarIcon />
      </button>

      {monthPopover}
    </div>
  );
}

export interface DatePickerProps {
  value: string;
  onChange: (value: string) => void;
  min?: string;
  max?: string;
  id?: string;
  disabled?: boolean;
  allowClear?: boolean;
  placeholder?: string;
  className?: string;
  ariaLabel?: string;
}

export function DatePicker({
  value,
  onChange,
  min,
  max,
  id,
  disabled = false,
  allowClear = true,
  placeholder,
  className,
  ariaLabel,
}: DatePickerProps) {
  const { language } = useLanguage();
  const locale = PICKER_LOCALES[language] ?? PICKER_LOCALES.vi;

  const parsed = parseIsoDate(value);
  const now = new Date();
  const todayYear = now.getFullYear();
  const todayMonth = now.getMonth() + 1;
  const todayDay = now.getDate();
  const todayIso = toIsoDate(todayYear, todayMonth, todayDay);

  const initialYear = parsed?.year ?? todayYear;
  const initialMonth = parsed?.month ?? todayMonth;

  const [open, setOpen] = useState(false);
  const [view, setView] = useState<'days' | 'months' | 'years'>('days');
  const [viewYear, setViewYear] = useState(initialYear);
  const [viewMonth, setViewMonth] = useState(initialMonth);
  const [yearRangeStart, setYearRangeStart] = useState(() => Math.floor(initialYear / 12) * 12);
  const [coords, setCoords] = useState({ top: 0, left: 0 });
  const wrapperRef = useRef<HTMLDivElement | null>(null);
  const triggerRef = useRef<HTMLButtonElement | null>(null);
  const popoverRef = useRef<HTMLDivElement | null>(null);

  useDismissPopover(open, wrapperRef, popoverRef, triggerRef, () => setOpen(false));

  const isDateDisabled = (iso: string) => Boolean((min && iso < min) || (max && iso > max));
  const minYm = min ? min.slice(0, 7) : undefined;
  const maxYm = max ? max.slice(0, 7) : undefined;
  const isMonthDisabled = (ym: string) => Boolean((minYm && ym < minYm) || (maxYm && ym > maxYm));
  const isYearDisabled = (y: number) =>
    Boolean((minYm && toYearMonth(y, 12) < minYm) || (maxYm && toYearMonth(y, 1) > maxYm));

  const handleToggle = () => {
    if (disabled) return;
    if (!open) {
      setCoords(computeFixedPopoverPosition(wrapperRef.current, 355, 300));
      const base = parseIsoDate(value);
      const y = base?.year ?? todayYear;
      const m = base?.month ?? todayMonth;
      setViewYear(y);
      setViewMonth(m);
      setYearRangeStart(Math.floor(y / 12) * 12);
      setView('days');
    }
    setOpen((prev) => !prev);
  };

  const handlePrev = () => {
    if (view === 'days') {
      if (viewMonth === 1) {
        setViewYear((y) => y - 1);
        setViewMonth(12);
      } else {
        setViewMonth((m) => m - 1);
      }
    } else if (view === 'months') {
      setViewYear((y) => y - 1);
    } else {
      setYearRangeStart((s) => s - 12);
    }
  };

  const handleNext = () => {
    if (view === 'days') {
      if (viewMonth === 12) {
        setViewYear((y) => y + 1);
        setViewMonth(1);
      } else {
        setViewMonth((m) => m + 1);
      }
    } else if (view === 'months') {
      setViewYear((y) => y + 1);
    } else {
      setYearRangeStart((s) => s + 12);
    }
  };

  const handleHeaderTitleClick = () => {
    if (view === 'days') {
      setView('months');
    } else if (view === 'months') {
      setYearRangeStart(Math.floor(viewYear / 12) * 12);
      setView('years');
    } else {
      setView('months');
    }
  };

  const firstWeekday = (new Date(viewYear, viewMonth - 1, 1).getDay() + 6) % 7;
  const dayCells = Array.from({ length: 42 }, (_, idx) => {
    const d = new Date(viewYear, viewMonth - 1, 1 - firstWeekday + idx);
    const y = d.getFullYear();
    const m = d.getMonth() + 1;
    const day = d.getDate();
    return {
      iso: toIsoDate(y, m, day),
      day,
      isOutside: y !== viewYear || m !== viewMonth,
    };
  });

  const displayLabel = parsed
    ? locale.formatDate(parsed.year, parsed.month, parsed.day)
    : placeholder ?? locale.placeholder;
  const todayDisabled = isDateDisabled(todayIso);

  const datePopover =
    open && typeof document !== 'undefined'
      ? createPortal(
          <div
            ref={popoverRef}
            className="custom-picker-popover custom-datepicker-popover custom-picker-popover-portal"
            role="dialog"
            aria-label={ariaLabel}
            style={{ top: coords.top, left: coords.left }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="custom-picker-header">
              <button type="button" className="custom-picker-nav-btn" onClick={handlePrev}>
                <ChevronLeftIcon />
              </button>

              <button type="button" className="custom-picker-title-btn" onClick={handleHeaderTitleClick}>
                {view === 'days'
                  ? locale.formatMonth(viewYear, viewMonth)
                  : view === 'months'
                    ? viewYear
                    : `${yearRangeStart} – ${yearRangeStart + 11}`}
              </button>

              <button type="button" className="custom-picker-nav-btn" onClick={handleNext}>
                <ChevronRightIcon />
              </button>
            </div>

            {view === 'days' && (
              <>
                <div className="custom-picker-weekdays">
                  {locale.weekdays.map((wd) => (
                    <span key={wd} className="custom-picker-weekday">
                      {wd}
                    </span>
                  ))}
                </div>
                <div className="custom-picker-day-grid">
                  {dayCells.map((cell) => {
                    const isSelected = cell.iso === value;
                    const isToday = cell.iso === todayIso;
                    const itemDisabled = isDateDisabled(cell.iso);
                    return (
                      <button
                        key={cell.iso}
                        type="button"
                        disabled={itemDisabled}
                        className={`custom-picker-day-btn${cell.isOutside ? ' outside' : ''}${
                          isToday ? ' today' : ''
                        }${isSelected ? ' active' : ''}`}
                        onClick={() => {
                          if (itemDisabled) return;
                          onChange(cell.iso);
                          setOpen(false);
                          triggerRef.current?.focus();
                        }}
                      >
                        {cell.day}
                      </button>
                    );
                  })}
                </div>
              </>
            )}

            {view === 'months' && (
              <div className="custom-picker-month-grid">
                {locale.monthsShort.map((label, idx) => {
                  const m = idx + 1;
                  const ym = toYearMonth(viewYear, m);
                  const isSelected = parsed?.year === viewYear && parsed?.month === m;
                  const isCurrent = todayYear === viewYear && todayMonth === m;
                  const itemDisabled = isMonthDisabled(ym);
                  return (
                    <button
                      key={ym}
                      type="button"
                      disabled={itemDisabled}
                      className={`custom-picker-month-btn${isSelected ? ' active' : ''}${
                        isCurrent ? ' today' : ''
                      }`}
                      onClick={() => {
                        if (itemDisabled) return;
                        setViewMonth(m);
                        setView('days');
                      }}
                    >
                      {label}
                    </button>
                  );
                })}
              </div>
            )}

            {view === 'years' && (
              <div className="custom-picker-month-grid">
                {Array.from({ length: 12 }, (_, idx) => {
                  const y = yearRangeStart + idx;
                  const isSelected = parsed?.year === y;
                  const isCurrent = todayYear === y;
                  const itemDisabled = isYearDisabled(y);
                  return (
                    <button
                      key={y}
                      type="button"
                      disabled={itemDisabled}
                      className={`custom-picker-month-btn${isSelected ? ' active' : ''}${
                        isCurrent ? ' today' : ''
                      }`}
                      onClick={() => {
                        if (itemDisabled) return;
                        setViewYear(y);
                        setView('months');
                      }}
                    >
                      {y}
                    </button>
                  );
                })}
              </div>
            )}

            <div className="custom-picker-footer">
              {allowClear && value ? (
                <button
                  type="button"
                  className="custom-picker-footer-btn"
                  onClick={() => {
                    onChange('');
                    setOpen(false);
                    triggerRef.current?.focus();
                  }}
                >
                  {locale.clear}
                </button>
              ) : (
                <span />
              )}
              <button
                type="button"
                className="custom-picker-footer-btn"
                disabled={todayDisabled}
                onClick={() => {
                  if (todayDisabled) return;
                  onChange(todayIso);
                  setOpen(false);
                  triggerRef.current?.focus();
                }}
              >
                {locale.today}
              </button>
            </div>
          </div>,
          document.body,
        )
      : null;

  return (
    <div ref={wrapperRef} className={`custom-picker${className ? ` ${className}` : ''}`}>
      <button
        ref={triggerRef}
        id={id}
        type="button"
        className={`custom-picker-trigger${open ? ' open' : ''}`}
        disabled={disabled}
        aria-label={ariaLabel}
        aria-haspopup="dialog"
        aria-expanded={open}
        onClick={handleToggle}
      >
        <span className={`custom-picker-value${!parsed ? ' custom-picker-placeholder' : ''}`}>
          {displayLabel}
        </span>
        <CalendarIcon />
      </button>

      {datePopover}
    </div>
  );
}
