import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  checkInAttendance,
  checkOutAttendance,
  fetchMyMonthlyAttendance,
  fetchTodayAttendance,
  saveMyCalendarNote,
} from '../api/attendanceApi';
import { ApiException } from '../api/employeeApi';
import { emitNotificationsRefresh } from '../api/notificationApi';
import {
  AttendanceDaysTable,
  AttendanceSummaryCards,
  formatMinutesToHours,
  getDayStateBadgeClass,
} from '../components/AttendanceMonthlyView';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { MonthPicker } from '../components/CustomDatePicker';
import { PageScrollContainer } from '../components/DataTableCard';
import { useLanguage } from '../context/LanguageContext';
import type { AttendanceToday, EmployeeMonthlyAttendance } from '../types/attendance';
import { formatDate } from '../utils/dateFormat';

function getCurrentMonthValue(): string {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
    month: '2-digit',
  }).formatToParts(new Date());
  const y = parts.find((p) => p.type === 'year')?.value ?? '2026';
  const m = parts.find((p) => p.type === 'month')?.value ?? '01';
  return `${y}-${m}`;
}

function getTodayIsoInVn(): string {
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
  }).format(new Date());
}

export function MyAttendancePage() {
  const { t } = useLanguage();
  const [searchParams] = useSearchParams();
  const dateParamRaw = searchParams.get('date');
  const dateParam = dateParamRaw && /^\d{4}-\d{2}-\d{2}$/.test(dateParamRaw) ? dateParamRaw : null;

  const [monthValue, setMonthValue] = useState(() =>
    dateParam ? dateParam.slice(0, 7) : getCurrentMonthValue(),
  );
  const [todayData, setTodayData] = useState<AttendanceToday | null>(null);
  const [monthlyData, setMonthlyData] = useState<EmployeeMonthlyAttendance | null>(null);
  const [note, setNote] = useState('');
  const [loading, setLoading] = useState(true);
  const [actionLoading, setActionLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);
  const [checkOutConfirmTime, setCheckOutConfirmTime] = useState<string | null>(null);

  const [yearStr, monthStr] = monthValue.split('-');
  const year = Number(yearStr);
  const month = Number(monthStr);

  useEffect(() => {
    if (dateParam) {
      setMonthValue(dateParam.slice(0, 7));
    }
  }, [dateParam]);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [todayRes, monthlyRes] = await Promise.all([
        fetchTodayAttendance(),
        fetchMyMonthlyAttendance(year, month),
      ]);
      setTodayData(todayRes);
      setMonthlyData(monthlyRes);
    } catch (err) {
      setError(
        err instanceof ApiException ? err.message : t('attendance.loadError'),
      );
    } finally {
      setLoading(false);
    }
  }, [year, month, t]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleCheckIn = async () => {
    setActionLoading(true);
    setError(null);
    setSuccessMsg(null);
    try {
      await checkInAttendance(note);
      setNote('');
      setSuccessMsg(t('attendance.checkInSuccess'));
      emitNotificationsRefresh();
      await loadData();
    } catch (err) {
      setError(err instanceof ApiException ? err.message : t('attendance.checkInError'));
    } finally {
      setActionLoading(false);
    }
  };

  const handleCheckOutClick = () => {
    const nowTimeInVn = new Intl.DateTimeFormat('vi-VN', {
      timeZone: 'Asia/Ho_Chi_Minh',
      hour: '2-digit',
      minute: '2-digit',
      hour12: false,
    }).format(new Date());
    setCheckOutConfirmTime(nowTimeInVn);
  };

  const handleConfirmCheckOut = async () => {
    setActionLoading(true);
    setError(null);
    setSuccessMsg(null);
    try {
      await checkOutAttendance(note);
      setNote('');
      setCheckOutConfirmTime(null);
      setSuccessMsg(t('attendance.checkOutSuccess'));
      emitNotificationsRefresh();
      await loadData();
    } catch (err) {
      setError(err instanceof ApiException ? err.message : t('attendance.checkOutError'));
    } finally {
      setActionLoading(false);
    }
  };

  const handleSavePersonalNote = async (workDate: string, nextNote: string | null) => {
    const saved = await saveMyCalendarNote(workDate, nextNote);
    setMonthlyData((prev) =>
      prev
        ? {
            ...prev,
            days: prev.days.map((d) =>
              d.date === workDate ? { ...d, personalNote: saved.note } : d,
            ),
          }
        : prev,
    );
    emitNotificationsRefresh();
  };

  return (
    <PageScrollContainer>
      <div className="header">
        <div>
          <h1>{t('attendance.myTitle')}</h1>
          <p className="attendance-page-subtitle">{t('attendance.mySubtitle')}</p>
        </div>
        <div className="filters">
          <label htmlFor="my-attendance-month" className="helper-note">
            {t('common.month')}:
          </label>
          <MonthPicker
            id="my-attendance-month"
            value={monthValue}
            ariaLabel={t('common.month')}
            onChange={(val) => {
              if (val) setMonthValue(val);
            }}
          />
        </div>
      </div>

      {error && <div className="alert-error">{error}</div>}
      {successMsg && <div className="alert-success">{successMsg}</div>}

      {todayData && (
        <div className="card attendance-today-card">
          <div className="attendance-today-header">
            <div>
              <div className="attendance-today-title-row">
                <h2>{t('attendance.todayTitle', { date: formatDate(todayData.workDate) })}</h2>
                {todayData.record ? (
                  <span className={`badge ${getDayStateBadgeClass(todayData.record.status)}`}>
                    {t(`attendance.state.${todayData.record.status}`)}
                  </span>
                ) : todayData.holiday ? (
                  <span className={`badge ${getDayStateBadgeClass('HOLIDAY')}`}>
                    {t('attendance.state.HOLIDAY')}
                  </span>
                ) : null}
              </div>
              <p className="helper-note">
                {t('attendance.scheduleInfo', {
                  start: todayData.workStart.slice(0, 5),
                  end: todayData.workEnd.slice(0, 5),
                  grace: todayData.graceMinutes,
                })}
                {todayData.weekend ? t('attendance.weekendTag') : ''}
                {todayData.holiday
                  ? t('attendance.holidayTag', { name: todayData.holidayName ?? '' })
                  : ''}
              </p>
            </div>
            <div className="actions">
              <button
                type="button"
                className="btn btn-primary btn-with-icon"
                disabled={!todayData.canCheckIn || actionLoading}
                onClick={handleCheckIn}
              >
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <path d="M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4" />
                  <polyline points="10 17 15 12 10 7" />
                  <line x1="15" y1="12" x2="3" y2="12" />
                </svg>
                <span>{t('attendance.checkIn')}</span>
              </button>
              <button
                type="button"
                className={`btn btn-with-icon ${todayData.canCheckOut ? 'btn-primary' : 'btn-secondary'}`}
                disabled={!todayData.canCheckOut || actionLoading}
                onClick={handleCheckOutClick}
              >
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
                  <polyline points="16 17 21 12 16 7" />
                  <line x1="21" y1="12" x2="9" y2="12" />
                </svg>
                <span>{t('attendance.checkOut')}</span>
              </button>
            </div>
          </div>

          <div className="attendance-today-body">
            <div className="attendance-today-metrics">
              <div className="attendance-metric-box">
                <span className="attendance-metric-label">{t('attendance.checkInTime')}</span>
                <strong className="attendance-metric-value">
                  {todayData.record?.checkInTime
                    ? todayData.record.checkInTime.slice(0, 5)
                    : t('attendance.notCheckedIn')}
                </strong>
              </div>
              <div className="attendance-metric-box">
                <span className="attendance-metric-label">{t('attendance.checkOutTime')}</span>
                <strong
                  className={`attendance-metric-value${
                    todayData.record?.checkOutTime ? '' : ' is-muted'
                  }`}
                >
                  {todayData.record?.checkOutTime
                    ? todayData.record.checkOutTime.slice(0, 5)
                    : t('attendance.notCheckedOut')}
                </strong>
              </div>
              <div className="attendance-metric-box">
                <span className="attendance-metric-label">{t('attendance.todayStatus')}</span>
                <div>
                  {todayData.record ? (
                    <span className={`badge ${getDayStateBadgeClass(todayData.record.status)}`}>
                      {t(`attendance.state.${todayData.record.status}`)}
                    </span>
                  ) : todayData.holiday ? (
                    <span className={`badge ${getDayStateBadgeClass('HOLIDAY')}`}>
                      {t('attendance.state.HOLIDAY')}
                    </span>
                  ) : (
                    <span>{t('attendance.noRecord')}</span>
                  )}
                </div>
              </div>
              <div className="attendance-metric-box">
                <span className="attendance-metric-label">{t('attendance.metricsSummary')}</span>
                <span className="attendance-metric-sub">
                  {todayData.record
                    ? `${formatMinutesToHours(todayData.record.workMinutes)} • OT ${formatMinutesToHours(todayData.record.overtimeMinutes)} • ${todayData.record.lateMinutes}m • ${todayData.record.earlyLeaveMinutes}m`
                    : '—'}
                </span>
              </div>
            </div>

            {(todayData.canCheckIn || todayData.canCheckOut) && (
              <div className="form-group" style={{ marginTop: 14 }}>
                <label htmlFor="today-note">{t('attendance.noteLabel')}</label>
                <textarea
                  id="today-note"
                  rows={3}
                  maxLength={255}
                  value={note}
                  onChange={(e) => setNote(e.target.value)}
                  placeholder={t('attendance.notePlaceholder')}
                />
              </div>
            )}
          </div>
        </div>
      )}

      {loading && !monthlyData ? (
        <div className="card">{t('attendance.loadingMonthly')}</div>
      ) : (
        monthlyData && (
          <>
            <AttendanceSummaryCards summary={monthlyData.summary} />

            <div className="card">
              <h2 style={{ marginTop: 0, fontSize: 18 }}>
                {t('attendance.monthlyTableTitle', {
                  month: monthlyData.month,
                  year: monthlyData.year,
                })}
              </h2>
              <AttendanceDaysTable
                key={`${monthlyData.year}-${monthlyData.month}`}
                days={monthlyData.days}
                hireDate={monthlyData.hireDate}
                todayIso={todayData?.workDate ?? getTodayIsoInVn()}
                initialSelectedDate={dateParam}
                canEditPersonalNote
                onSavePersonalNote={handleSavePersonalNote}
              />
            </div>
          </>
        )
      )}

      <ConfirmDialog
        open={checkOutConfirmTime !== null}
        title={t('attendance.checkOutTitle')}
        message={
          checkOutConfirmTime
            ? t('attendance.checkOutConfirm', { time: checkOutConfirmTime })
            : ''
        }
        targetLabel={todayData ? formatDate(todayData.workDate) : undefined}
        confirmLabel={t('attendance.checkOut')}
        variant="primary"
        loading={actionLoading}
        onConfirm={handleConfirmCheckOut}
        onCancel={() => setCheckOutConfirmTime(null)}
      />
    </PageScrollContainer>
  );
}
