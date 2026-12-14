import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { ApiException } from '../api/employeeApi';
import { fetchHolidays } from '../api/holidayApi';
import { cancelLeaveRequest, createLeaveRequest, fetchMyLeaves } from '../api/leaveApi';
import { emitNotificationsRefresh } from '../api/notificationApi';
import {
  addMinutesToHm,
  calculateHourlyLeaveMinutes,
  countWeekdaysInclusive,
  formatLeaveMinutes,
  formatLeaveRange,
  formatQuotaMinutes,
  getCurrentTimeHmInVn,
  getLeaveStatusBadgeClass,
  getTodayIsoInVn,
  LUNCH_END,
  LUNCH_START,
  WORK_END,
  WORK_START,
} from '../components/LeaveHelpers';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { DatePicker } from '../components/CustomDatePicker';
import { CustomSelect } from '../components/CustomSelect';
import { DataTableCard, PageScrollContainer } from '../components/DataTableCard';
import { EmptyState } from '../components/EmptyState';
import { XIcon } from '../components/ActionIcons';
import { PaginationBar } from '../components/PaginationBar';
import { RowActions } from '../components/RowActions';
import { SortableHeader } from '../components/SortableHeader';
import {
  DEFAULT_PAGE_SIZE,
  toggleSort,
  toSortParam,
  type SortState,
} from '../components/tableUtils';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import type {
  LeaveDurationType,
  LeaveRequestItem,
  LeaveStatus,
  LeaveType,
  MyLeaveResponse,
} from '../types/leave';

export function MyLeavePage() {
  const { user } = useAuth();
  const { t } = useLanguage();
  const isAdmin = user?.role === 'ADMIN';
  const todayIso = getTodayIsoInVn();
  const currentTimeHm = getCurrentTimeHmInVn();

  const [leaveType, setLeaveType] = useState<LeaveType>('ANNUAL');
  const [startDate, setStartDate] = useState(todayIso);
  const [endDate, setEndDate] = useState(todayIso);
  const [startTime, setStartTime] = useState('16:00');
  const [endTime, setEndTime] = useState('10:00');
  const [reason, setReason] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const [filterStatus, setFilterStatus] = useState<LeaveStatus | ''>('');
  const [filterType, setFilterType] = useState<LeaveType | ''>('');
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [sort, setSort] = useState<SortState | null>(null);

  const [holidayDates, setHolidayDates] = useState<string[]>([]);
  const [data, setData] = useState<MyLeaveResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [cancellingId, setCancellingId] = useState<number | null>(null);
  const [cancelTarget, setCancelTarget] = useState<LeaveRequestItem | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  const selectedYear = Number(startDate.slice(0, 4));

  useEffect(() => {
    if (!selectedYear || Number.isNaN(selectedYear)) {
      setHolidayDates([]);
      return;
    }
    let cancelled = false;
    fetchHolidays(selectedYear)
      .then((items) => {
        if (!cancelled) {
          setHolidayDates(items.map((h) => h.holidayDate));
        }
      })
      .catch(() => {
        if (!cancelled) {
          setHolidayDates([]);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [selectedYear]);

  const holidayDateSet = useMemo(() => new Set(holidayDates), [holidayDates]);

  const loadMyLeaves = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await fetchMyLeaves({
        status: filterStatus || undefined,
        leaveType: filterType || undefined,
        page,
        size: pageSize,
        sort: toSortParam(sort, 'createdAt,desc'),
      });
      if (res.requests.totalPages > 0 && page >= res.requests.totalPages) {
        setPage(res.requests.totalPages - 1);
        return;
      }
      setData(res);
    } catch (err) {
      setError(
        err instanceof ApiException ? err.message : 'Không thể tải danh sách đơn nghỉ phép.',
      );
    } finally {
      setLoading(false);
    }
  }, [filterStatus, filterType, page, pageSize, sort]);

  useEffect(() => {
    loadMyLeaves();
  }, [loadMyLeaves]);

  const handleSort = (field: string) => {
    setSort((prev) => toggleSort(prev, field));
    setPage(0);
  };

  const handlePageSizeChange = (nextSize: number) => {
    setPageSize(nextSize);
    setPage(0);
  };

  const isHourlyType =
    leaveType === 'LATE_ARRIVAL' || leaveType === 'EARLY_DEPARTURE' || leaveType === 'EMERGENCY';
  const effectiveDurationType: LeaveDurationType = isHourlyType ? 'HOURLY' : 'FULL_DAY';
  const effectiveEndDate = isHourlyType ? startDate : endDate;
  const effectiveStartTime = leaveType === 'LATE_ARRIVAL' ? WORK_START : startTime;
  const effectiveEndTime = leaveType === 'EARLY_DEPARTURE' ? WORK_END : endTime;

  const estimatedDays = countWeekdaysInclusive(startDate, effectiveEndDate, holidayDateSet);
  const estimatedHourlyMinutes =
    effectiveDurationType === 'HOURLY' && estimatedDays === 1
      ? calculateHourlyLeaveMinutes(effectiveStartTime, effectiveEndTime)
      : 0;

  const lateThresholdHint = useMemo(() => {
    if (leaveType !== 'LATE_ARRIVAL' || !effectiveEndTime) return '';
    const base =
      effectiveEndTime >= LUNCH_START && effectiveEndTime < LUNCH_END
        ? LUNCH_END
        : effectiveEndTime;
    return addMinutesToHm(base, 15);
  }, [leaveType, effectiveEndTime]);

  const earlyThresholdHint = useMemo(() => {
    if (leaveType !== 'EARLY_DEPARTURE' || !effectiveStartTime) return '';
    const base =
      effectiveStartTime > LUNCH_START && effectiveStartTime <= LUNCH_END
        ? LUNCH_START
        : effectiveStartTime;
    return addMinutesToHm(base, -15);
  }, [leaveType, effectiveStartTime]);

  const handleLeaveTypeChange = (nextType: LeaveType) => {
    setLeaveType(nextType);
    if (nextType === 'LATE_ARRIVAL') {
      setStartTime(WORK_START);
      setEndTime('10:00');
      setEndDate(startDate);
    } else if (nextType === 'EARLY_DEPARTURE') {
      setStartTime('16:00');
      setEndTime(WORK_END);
      setEndDate(startDate);
    } else if (nextType === 'EMERGENCY') {
      setStartTime('10:00');
      setEndTime('11:30');
      setEndDate(startDate);
    }
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setSuccessMsg(null);

    if (effectiveDurationType === 'FULL_DAY') {
      if (!startDate || !endDate) {
        setError('Vui lòng chọn ngày bắt đầu và ngày kết thúc.');
        return;
      }
      if (startDate < todayIso) {
        setError('Ngày bắt đầu nghỉ phải từ hôm nay trở đi.');
        return;
      }
      if (endDate < startDate) {
        setError('Ngày kết thúc không được nhỏ hơn ngày bắt đầu.');
        return;
      }
      if (startDate.slice(0, 4) !== endDate.slice(0, 4)) {
        setError('Đơn nghỉ phép không được vắt qua hai năm khác nhau.');
        return;
      }
      if (estimatedDays <= 0) {
        setError('Khoảng thời gian nghỉ phải có ít nhất 1 ngày làm việc (không tính cuối tuần và ngày lễ).');
        return;
      }
    } else {
      if (!startDate) {
        setError('Vui lòng chọn ngày áp dụng.');
        return;
      }
      if (startDate < todayIso) {
        setError('Ngày nghỉ phải từ hôm nay trở đi.');
        return;
      }
      if (estimatedDays !== 1) {
        setError('Đơn nghỉ theo giờ chỉ áp dụng vào ngày làm việc (không tính cuối tuần và ngày lễ).');
        return;
      }
      if (!effectiveStartTime || !effectiveEndTime || effectiveEndTime <= effectiveStartTime) {
        setError('Khung giờ không hợp lệ (giờ kết thúc phải sau giờ bắt đầu).');
        return;
      }
      if (effectiveStartTime < WORK_START || effectiveEndTime > WORK_END) {
        setError(`Khung giờ phải nằm trong giờ hành chính (${WORK_START} – ${WORK_END}).`);
        return;
      }
      if (
        (leaveType === 'LATE_ARRIVAL' && effectiveEndTime >= WORK_END) ||
        (leaveType === 'EARLY_DEPARTURE' && effectiveStartTime <= WORK_START)
      ) {
        setError('Đơn xin đi muộn / về sớm phải ngắn hơn 1 ngày làm việc (8 giờ).');
        return;
      }
      if (estimatedHourlyMinutes <= 0) {
        setError('Thời lượng nghỉ phải lớn hơn 0 phút (không tính khung giờ nghỉ trưa 12:00 – 13:00).');
        return;
      }
    }

    if (!reason.trim()) {
      setError('Vui lòng nhập lý do.');
      return;
    }

    setSubmitting(true);
    try {
      await createLeaveRequest({
        leaveType,
        durationType: effectiveDurationType,
        startDate,
        endDate: effectiveEndDate,
        startTime: effectiveDurationType === 'HOURLY' ? effectiveStartTime : null,
        endTime: effectiveDurationType === 'HOURLY' ? effectiveEndTime : null,
        reason: reason.trim(),
      });
      setReason('');
      setPage(0);
      setSuccessMsg('Gửi đơn thành công.');
      emitNotificationsRefresh();
      await loadMyLeaves();
    } catch (err) {
      setError(err instanceof ApiException ? err.message : 'Không thể gửi đơn nghỉ phép.');
    } finally {
      setSubmitting(false);
    }
  };

  const canCancelItem = (item: LeaveRequestItem): boolean => {
    if (item.status === 'PENDING') {
      return true;
    }
    if (item.status === 'APPROVED') {
      if (item.durationType === 'HOURLY') {
        return (
          item.startDate > todayIso ||
          (item.startDate === todayIso && !!item.startTime && currentTimeHm < item.startTime.slice(0, 5))
        );
      }
      return item.startDate > todayIso;
    }
    return false;
  };

  const handleConfirmCancel = async () => {
    if (!cancelTarget) return;
    setCancellingId(cancelTarget.id);
    setError(null);
    setSuccessMsg(null);
    try {
      await cancelLeaveRequest(cancelTarget.id);
      setSuccessMsg('Đã hủy đơn nghỉ phép.');
      setCancelTarget(null);
      emitNotificationsRefresh();
      await loadMyLeaves();
    } catch (err) {
      setError(err instanceof ApiException ? err.message : 'Không thể hủy đơn nghỉ phép.');
    } finally {
      setCancellingId(null);
    }
  };

  const requests = data?.requests.content ?? [];
  const totalPages = data?.requests.totalPages ?? 0;
  const totalElements = data?.requests.totalElements ?? 0;

  return (
    <PageScrollContainer>
      <div className="header">
        <h1>{t('leave.myTitle')}</h1>
      </div>

      {error && <div className="alert-error">{error}</div>}
      {successMsg && <div className="alert-success">{successMsg}</div>}

      {data && (
        <div className="leave-stats-grid">
          <div className="stat-card">
            <span className="stat-label">{t('leave.quotaCard', { year: data.year })}</span>
            <strong className="stat-value">
              {data.annualQuota} {t('common.days')}
            </strong>
            <span className="stat-sub">{t('leave.noCarryOver')}</span>
          </div>
          <div className="stat-card">
            <span className="stat-label">{t('leave.usedAnnual')}</span>
            <strong className="stat-value">{formatQuotaMinutes(data.usedAnnualMinutes)}</strong>
            <span className="stat-sub">
              {t('leave.pendingAnnual', { value: formatQuotaMinutes(data.pendingAnnualMinutes) })}
            </span>
          </div>
          <div className="stat-card">
            <span className="stat-label">{t('leave.remainingAnnual')}</span>
            <strong className="stat-value">
              {formatQuotaMinutes(data.remainingAnnualMinutes)}
            </strong>
            <span className="stat-sub">
              {t('leave.availableAnnual', {
                value: formatQuotaMinutes(data.availableAnnualMinutes),
              })}
            </span>
          </div>
        </div>
      )}

      {!isAdmin && (
        <div className="card">
          <h2 className="section-title">{t('leave.formTitle')}</h2>
          <form onSubmit={handleSubmit}>
            <div className="form-grid">
              <div className="form-group">
                <label htmlFor="leave-type">{t('leave.typeLabel')}</label>
                <CustomSelect
                  id="leave-type"
                  value={leaveType}
                  options={[
                    { value: 'ANNUAL', label: t('leave.typeOption.ANNUAL') },
                    { value: 'SICK', label: t('leave.typeOption.SICK') },
                    { value: 'UNPAID', label: t('leave.typeOption.UNPAID') },
                    { value: 'LATE_ARRIVAL', label: t('leave.typeOption.LATE_ARRIVAL') },
                    { value: 'EARLY_DEPARTURE', label: t('leave.typeOption.EARLY_DEPARTURE') },
                    { value: 'EMERGENCY', label: t('leave.typeOption.EMERGENCY') },
                  ]}
                  onChange={(val) => handleLeaveTypeChange(val as LeaveType)}
                />
              </div>

              {!isHourlyType ? (
                <>
                  <div className="form-group">
                    <label>{t('leave.workdaysLabel')}</label>
                    <input
                      type="text"
                      value={
                        estimatedDays > 0
                          ? `${estimatedDays} ${t('common.days')}`
                          : `0 ${t('common.days')}`
                      }
                      disabled
                    />
                  </div>

                  <div className="form-group">
                    <label htmlFor="leave-start">{t('leave.fromDate')}</label>
                    <DatePicker
                      id="leave-start"
                      min={todayIso}
                      value={startDate}
                      allowClear={false}
                      ariaLabel={t('leave.fromDate')}
                      onChange={(nextStart) => {
                        setStartDate(nextStart);
                        if (endDate < nextStart) {
                          setEndDate(nextStart);
                        }
                      }}
                    />
                  </div>

                  <div className="form-group">
                    <label htmlFor="leave-end">{t('leave.toDate')}</label>
                    <DatePicker
                      id="leave-end"
                      min={startDate || todayIso}
                      value={endDate}
                      allowClear={false}
                      ariaLabel={t('leave.toDate')}
                      onChange={setEndDate}
                    />
                  </div>
                </>
              ) : (
                <>
                  <div className="form-group">
                    <label htmlFor="leave-start">{t('leave.applyDate')}</label>
                    <DatePicker
                      id="leave-start"
                      min={todayIso}
                      value={startDate}
                      allowClear={false}
                      ariaLabel={t('leave.applyDate')}
                      onChange={(val) => {
                        setStartDate(val);
                        setEndDate(val);
                      }}
                    />
                  </div>

                  {leaveType === 'LATE_ARRIVAL' ? (
                    <div className="form-group">
                      <label htmlFor="leave-end-time">{t('leave.lateEndTime')}</label>
                      <input
                        id="leave-end-time"
                        type="time"
                        min="08:31"
                        max="17:29"
                        value={endTime}
                        onChange={(e) => setEndTime(e.target.value)}
                        required
                      />
                    </div>
                  ) : leaveType === 'EARLY_DEPARTURE' ? (
                    <div className="form-group">
                      <label htmlFor="leave-start-time">{t('leave.earlyStartTime')}</label>
                      <input
                        id="leave-start-time"
                        type="time"
                        min="08:31"
                        max="17:29"
                        value={startTime}
                        onChange={(e) => setStartTime(e.target.value)}
                        required
                      />
                    </div>
                  ) : (
                    <>
                      <div className="form-group">
                        <label htmlFor="leave-start-time">{t('leave.fromTime')}</label>
                        <input
                          id="leave-start-time"
                          type="time"
                          min={WORK_START}
                          max={WORK_END}
                          value={startTime}
                          onChange={(e) => setStartTime(e.target.value)}
                          required
                        />
                      </div>

                      <div className="form-group">
                        <label htmlFor="leave-end-time">{t('leave.toTime')}</label>
                        <input
                          id="leave-end-time"
                          type="time"
                          min={WORK_START}
                          max={WORK_END}
                          value={endTime}
                          onChange={(e) => setEndTime(e.target.value)}
                          required
                        />
                      </div>
                    </>
                  )}

                  <div className="form-group">
                    <label>
                      {leaveType === 'LATE_ARRIVAL'
                        ? t('leave.durationLate')
                        : leaveType === 'EARLY_DEPARTURE'
                          ? t('leave.durationEarly')
                          : t('leave.durationEmergency')}
                    </label>
                    <input
                      type="text"
                      value={
                        estimatedDays !== 1
                          ? 'Ngày chọn là T7/CN hoặc ngày lễ'
                          : estimatedHourlyMinutes > 0
                            ? formatLeaveMinutes(estimatedHourlyMinutes)
                            : '0 phút (chọn lại khung giờ)'
                      }
                      disabled
                    />
                    {leaveType === 'LATE_ARRIVAL' && lateThresholdHint && (
                      <span className="helper-note">
                        {t('leave.lateHint', { time: lateThresholdHint })}
                      </span>
                    )}
                    {leaveType === 'EARLY_DEPARTURE' && earlyThresholdHint && (
                      <span className="helper-note">
                        {t('leave.earlyHint', { time: earlyThresholdHint })}
                      </span>
                    )}
                    {leaveType === 'EMERGENCY' && (
                      <span className="helper-note">{t('leave.emergencyHint')}</span>
                    )}
                  </div>
                </>
              )}

              <div className="form-group full-width">
                <label htmlFor="leave-reason">{t('leave.reason')}</label>
                <textarea
                  id="leave-reason"
                  rows={4}
                  maxLength={500}
                  value={reason}
                  onChange={(e) => setReason(e.target.value)}
                  placeholder={t('leave.reasonPlaceholder')}
                  required
                />
              </div>
            </div>

            <div className="modal-footer">
              <button type="submit" className="btn btn-primary" disabled={submitting}>
                {submitting ? t('leave.submitting') : t('leave.submit')}
              </button>
            </div>
          </form>
        </div>
      )}

      <DataTableCard
        embedded
        stickyLastCol={false}
        ariaLabel={t('leave.listTitle')}
        scrollResetKey={`${page}-${pageSize}-${filterStatus}-${filterType}-${sort?.field ?? ''}-${sort?.direction ?? ''}`}
        header={
          <div className="attendance-today-header">
            <h2>{t('leave.listTitle')}</h2>
            <div className="filters">
              <CustomSelect
                value={filterStatus}
                ariaLabel={t('common.allStatuses')}
                options={[
                  { value: '', label: t('common.allStatuses') },
                  { value: 'PENDING', label: t('leave.status.PENDING') },
                  { value: 'APPROVED', label: t('leave.status.APPROVED') },
                  { value: 'REJECTED', label: t('leave.status.REJECTED') },
                  { value: 'CANCELLED', label: t('leave.status.CANCELLED') },
                ]}
                onChange={(val) => {
                  setFilterStatus(val as LeaveStatus | '');
                  setPage(0);
                }}
              />
              <CustomSelect
                value={filterType}
                ariaLabel={t('leave.allTypes')}
                options={[
                  { value: '', label: t('leave.allTypes') },
                  { value: 'ANNUAL', label: t('leave.type.ANNUAL') },
                  { value: 'SICK', label: t('leave.type.SICK') },
                  { value: 'UNPAID', label: t('leave.type.UNPAID') },
                  { value: 'LATE_ARRIVAL', label: t('leave.type.LATE_ARRIVAL') },
                  { value: 'EARLY_DEPARTURE', label: t('leave.type.EARLY_DEPARTURE') },
                  { value: 'EMERGENCY', label: t('leave.type.EMERGENCY') },
                ]}
                onChange={(val) => {
                  setFilterType(val as LeaveType | '');
                  setPage(0);
                }}
              />
            </div>
          </div>
        }
        footer={
          <PaginationBar
            page={page}
            pageSize={pageSize}
            totalElements={totalElements}
            totalPages={totalPages}
            itemLabel={t('leave.unitRequest')}
            loading={loading}
            onPageChange={setPage}
            onPageSizeChange={handlePageSizeChange}
          />
        }
      >
        <table>
          <thead>
              <tr>
                <SortableHeader label={t('leave.typeLabel')} field="leaveType" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('leave.col.time')} field="startDate" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('leave.col.duration')} field="leaveMinutes" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('leave.reason')} field="reason" sort={sort} onSort={handleSort} />
                <SortableHeader label={t('leave.col.status')} field="status" sort={sort} onSort={handleSort} />
                <th>{t('leave.col.reviewer')}</th>
                <th>{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={7}>{t('common.loading')}</td>
                </tr>
              ) : requests.length === 0 ? (
                <tr>
                  <td colSpan={7}>
                    <EmptyState
                      title={t('leave.emptyMine')}
                      description={t('leave.emptyMineDesc')}
                    />
                  </td>
                </tr>
              ) : (
                requests.map((item) => (
                  <tr key={item.id}>
                    <td>
                      {item.leaveType === 'EMERGENCY' ? (
                        <span className="badge badge-urgent">
                          {t(`leave.type.${item.leaveType}`)}
                        </span>
                      ) : (
                        <span className="cell-primary">{t(`leave.type.${item.leaveType}`)}</span>
                      )}
                    </td>
                    <td>{formatLeaveRange(item)}</td>
                    <td>{formatLeaveMinutes(item.leaveMinutes)}</td>
                    <td className="col-wrap">{item.reason}</td>
                    <td>
                      <span className={`badge ${getLeaveStatusBadgeClass(item.status)}`}>
                        {t(`leave.status.${item.status}`)}
                      </span>
                    </td>
                    <td>
                      {item.reviewerName ? (
                        <div className="cell-stack">
                          <span className="cell-primary">{item.reviewerName}</span>
                          {item.reviewNote && (
                            <span className="cell-secondary">{item.reviewNote}</span>
                          )}
                        </div>
                      ) : (
                        '—'
                      )}
                    </td>
                    <td>
                      <RowActions
                        ariaLabel={t('common.actions')}
                        actions={
                          canCancelItem(item)
                            ? [
                                {
                                  key: 'cancel',
                                  label:
                                    cancellingId === item.id
                                      ? t('leave.cancelling')
                                      : `${t('leave.cancelBtn')}: ${formatLeaveRange(item)}`,
                                  icon: <XIcon />,
                                  variant: 'danger',
                                  disabled: cancellingId === item.id,
                                  disabledReason:
                                    cancellingId === item.id ? t('leave.cancelling') : undefined,
                                  onClick: () => setCancelTarget(item),
                                },
                              ]
                            : []
                        }
                      />
                    </td>
                  </tr>
                ))
              )}
          </tbody>
        </table>
      </DataTableCard>

      <ConfirmDialog
        open={cancelTarget !== null}
        title={t('leave.confirmCancelTitle')}
        message={
          cancelTarget
            ? cancelTarget.status === 'APPROVED'
              ? t('leave.confirmCancelMyApproved', { range: formatLeaveRange(cancelTarget) })
              : t('leave.confirmCancelMyPending', { range: formatLeaveRange(cancelTarget) })
            : ''
        }
        targetLabel={
          cancelTarget
            ? `${t(`leave.type.${cancelTarget.leaveType}`)} · ${formatLeaveRange(cancelTarget)}`
            : undefined
        }
        confirmLabel={t('leave.cancelBtn')}
        variant="danger"
        loading={cancellingId !== null}
        onConfirm={handleConfirmCancel}
        onCancel={() => setCancelTarget(null)}
      />
    </PageScrollContainer>
  );
}
