import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { exportEmployees, fetchDashboard, triggerBlobDownload } from '../api/dashboardApi';
import { ApiException } from '../api/employeeApi';
import { CustomSelect } from '../components/CustomSelect';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import type { DashboardData } from '../types/dashboard';
import { formatMonthYear } from '../utils/dateFormat';

function getCurrentYearMonthInVn(): { year: number; month: number } {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
    month: '2-digit',
  }).formatToParts(new Date());
  const year = Number(parts.find((p) => p.type === 'year')?.value ?? new Date().getFullYear());
  const month = Number(parts.find((p) => p.type === 'month')?.value ?? new Date().getMonth() + 1);
  return { year, month };
}

/**
 * Computes a clean integer 4-interval Y-axis scale and tick list from maxCount.
 */
function computeYAxisScale(maxCount: number): { yMax: number; ticks: number[] } {
  if (maxCount <= 0) {
    return { yMax: 4, ticks: [4, 3, 2, 1, 0] };
  }
  const rawStep = maxCount / 4;
  const magnitude = 10 ** Math.floor(Math.log10(rawStep));
  const normalized = rawStep / magnitude;
  let niceFactor = 10;
  if (normalized <= 1) {
    niceFactor = 1;
  } else if (normalized <= 2) {
    niceFactor = 2;
  } else if (normalized <= 2.5) {
    niceFactor = 2.5;
  } else if (normalized <= 5) {
    niceFactor = 5;
  }
  const step = Math.max(1, Math.ceil(niceFactor * magnitude));
  const yMax = step * 4;
  return {
    yMax,
    ticks: [yMax, step * 3, step * 2, step, 0],
  };
}

export function DashboardPage() {
  const { user } = useAuth();
  const { t } = useLanguage();
  const isManager = user?.role === 'MANAGER';
  const canExport = user?.role === 'ADMIN' || isManager;

  const current = getCurrentYearMonthInVn();
  const [year, setYear] = useState<number>(current.year);
  const [month, setMonth] = useState<number | ''>(current.month);

  const [data, setData] = useState<DashboardData | null>(null);
  const [loading, setLoading] = useState(false);
  const [exporting, setExporting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [toastMsg, setToastMsg] = useState<string | null>(null);
  const toastTimerRef = useRef<number | null>(null);

  useEffect(() => {
    return () => {
      if (toastTimerRef.current !== null) {
        window.clearTimeout(toastTimerRef.current);
      }
    };
  }, []);

  const minYear = Math.min(2020, current.year - 5);
  const yearOptions: number[] = [];
  for (let y = current.year; y >= minYear; y--) {
    yearOptions.push(y);
  }

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await fetchDashboard(year, month === '' ? null : month);
      setData(res);
    } catch (err) {
      if (err instanceof ApiException) {
        setError(err.message);
      } else {
        setError(t('dashboard.loadError'));
      }
    } finally {
      setLoading(false);
    }
  }, [year, month, t]);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  const handleYearChange = (nextYear: number) => {
    if (nextYear > current.year) {
      return;
    }
    setYear(nextYear);
    if (nextYear === current.year && month !== '' && month > current.month) {
      setMonth(current.month);
    }
  };

  const handleMonthChange = (raw: string) => {
    if (raw === '') {
      setMonth('');
      return;
    }
    const nextMonth = Number(raw);
    if (Number.isNaN(nextMonth) || nextMonth < 1 || nextMonth > 12) {
      return;
    }
    if (year === current.year && nextMonth > current.month) {
      return;
    }
    setMonth(nextMonth);
  };

  const handleExport = async () => {
    setExporting(true);
    setError(null);
    try {
      const result = await exportEmployees({
        departmentId: isManager && user?.departmentId ? user.departmentId : undefined,
        includeDepartmentChart: true,
      });
      triggerBlobDownload(result.blob, result.filename);
      setToastMsg(t('dashboard.exportSuccess', { filename: result.filename }));
      if (toastTimerRef.current !== null) {
        window.clearTimeout(toastTimerRef.current);
      }
      toastTimerRef.current = window.setTimeout(() => {
        setToastMsg(null);
      }, 2600);
    } catch (err) {
      if (err instanceof ApiException) {
        setError(err.message);
      } else {
        setError(t('dashboard.exportError'));
      }
    } finally {
      setExporting(false);
    }
  };

  const periodLabel = data
    ? data.month != null
      ? formatMonthYear(data.year, data.month)
      : t('dashboard.periodYear', { year: data.year })
    : month !== ''
      ? formatMonthYear(year, month)
      : t('dashboard.periodYear', { year });

  const topDepartment = useMemo(() => {
    if (!data || data.byDepartment.length === 0) return null;
    let best = data.byDepartment[0];
    for (const dept of data.byDepartment) {
      if (dept.activeCount > best.activeCount) {
        best = dept;
      }
    }
    return best.activeCount > 0 ? best : null;
  }, [data]);

  return (
    <div className="dash-page page-scroll-content">
      <div className="dash-header">
        <div className="dash-title-group">
          <h1>{t('dashboard.title')}</h1>
          <p className="dash-subtitle">
            {t('dashboard.subtitle', { period: periodLabel })}
          </p>
        </div>

        {canExport && (
          <button
            type="button"
            className="btn btn-primary btn-with-icon"
            disabled={exporting}
            onClick={handleExport}
            title={t('dashboard.exportTooltip')}
          >
            <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
              <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
              <polyline points="7 10 12 15 17 10" />
              <line x1="12" y1="15" x2="12" y2="3" />
            </svg>
            <span>{exporting ? t('common.exporting') : t('common.exportExcel')}</span>
          </button>
        )}
      </div>

      <div className="card dash-filter-card">
        <div className="dashboard-filters">
          <div className="dashboard-filter-group">
            <label htmlFor="dashboard-year">{t('dashboard.year')}</label>
            <CustomSelect
              id="dashboard-year"
              value={String(year)}
              options={yearOptions.map((y) => ({ value: String(y), label: String(y) }))}
              onChange={(val) => handleYearChange(Number(val))}
            />
          </div>

          <div className="dashboard-filter-group">
            <label htmlFor="dashboard-month">{t('dashboard.monthPeriod')}</label>
            <CustomSelect
              id="dashboard-month"
              value={month === '' ? '' : String(month)}
              options={[
                { value: '', label: t('dashboard.wholeYear') },
                ...Array.from({ length: 12 }, (_, idx) => idx + 1).map((m) => ({
                  value: String(m),
                  label: t('dashboard.monthLabel', { month: m }),
                  disabled: year === current.year && m > current.month,
                })),
              ]}
              onChange={handleMonthChange}
            />
          </div>
        </div>

        <div className="dash-period-chip">
          <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
            <rect x="3" y="4" width="18" height="18" rx="2" ry="2" />
            <line x1="16" y1="2" x2="16" y2="6" />
            <line x1="8" y1="2" x2="8" y2="6" />
            <line x1="3" y1="10" x2="21" y2="10" />
          </svg>
          <span>{t('dashboard.reportPeriod', { period: periodLabel })}</span>
        </div>
      </div>

      {error && <div className="alert-error">{error}</div>}

      {loading && !data ? (
        <div className="card">{t('common.loading')}</div>
      ) : (
        data && (
          <>
            <div className="dashboard-stats-grid">
              <article className="dash-kpi-card">
                <div className="dash-kpi-header">
                  <span className="dash-kpi-label">{t('dashboard.kpi.active')}</span>
                </div>
                <div>
                  <strong className="dash-kpi-value">{data.totalActive}</strong>
                  <span className="dash-kpi-sub">{t('dashboard.kpi.activeSub')}</span>
                </div>
              </article>

              <article className="dash-kpi-card">
                <div className="dash-kpi-header">
                  <span className="dash-kpi-label">{t('dashboard.kpi.resignedTotal')}</span>
                </div>
                <div>
                  <strong className={`dash-kpi-value${data.totalResigned > 0 ? ' is-danger' : ''}`}>
                    {data.totalResigned}
                  </strong>
                  <span className="dash-kpi-sub">{t('dashboard.kpi.resignedTotalSub')}</span>
                </div>
              </article>

              <article className="dash-kpi-card">
                <div className="dash-kpi-header">
                  <span className="dash-kpi-label">{t('dashboard.kpi.newHires')}</span>
                </div>
                <div>
                  <strong className="dash-kpi-value">{data.newHires}</strong>
                  <span className="dash-kpi-sub">{periodLabel}</span>
                </div>
              </article>

              <article className="dash-kpi-card">
                <div className="dash-kpi-header">
                  <span className="dash-kpi-label">{t('dashboard.kpi.resignedPeriod')}</span>
                </div>
                <div>
                  <strong className={`dash-kpi-value${data.resignedInPeriod > 0 ? ' is-warning' : ''}`}>
                    {data.resignedInPeriod}
                  </strong>
                  <span className="dash-kpi-sub">{periodLabel}</span>
                </div>
              </article>
            </div>

            {data.resignedWithoutDateCount > 0 && (
              <p className="helper-note dashboard-note">
                {t('dashboard.resignedNoDate', { count: data.resignedWithoutDateCount })}
              </p>
            )}

            <div className="card dash-chart-card">
              <div className="dash-chart-header">
                <div>
                  <h2>
                    {t('dashboard.chartTitle')}
                    {loading ? t('dashboard.chartUpdating') : ''}
                  </h2>
                  <p className="dash-chart-subtitle">
                    {t('dashboard.chartSubtitle', { count: data.byDepartment.length })}
                  </p>
                </div>

                <span className="dash-total-badge" role="status">
                  <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                    <line x1="18" y1="20" x2="18" y2="10" />
                    <line x1="12" y1="20" x2="12" y2="4" />
                    <line x1="6" y1="20" x2="6" y2="14" />
                  </svg>
                  <span>{t('dashboard.chartTotalBadge', { total: data.totalActive })}</span>
                </span>
              </div>

              {data.byDepartment.length === 0 ? (
                <p className="helper-note">{t('dashboard.chartEmpty')}</p>
              ) : (
                (() => {
                  const maxCount = Math.max(
                    ...data.byDepartment.map((d) => d.activeCount),
                    0,
                  );
                  const { yMax, ticks } = computeYAxisScale(maxCount);
                  const gridTemplateColumns = `repeat(${data.byDepartment.length}, minmax(100px, 1fr))`;

                  return (
                    <div className="dept-chart-scroll">
                      <div className="dept-chart-columns">
                        <div className="dept-chart-yaxis" aria-hidden="true">
                          {ticks.map((tick) => (
                            <span key={tick} className="dept-chart-ytick">
                              {tick}
                            </span>
                          ))}
                        </div>
                        <div className="dept-chart-main">
                          <div className="dept-chart-plot">
                            <div className="dept-chart-gridlines" aria-hidden="true">
                              {ticks.slice(0, -1).map((tick) => (
                                <div key={tick} className="dept-chart-gridline" />
                              ))}
                            </div>
                            <div
                              className="dept-chart-bars"
                              style={{ gridTemplateColumns }}
                            >
                              {data.byDepartment.map((item) => {
                                const isZero = item.activeCount <= 0;
                                const barHeight = !isZero
                                  ? `${Math.min(100, Math.max((item.activeCount / yMax) * 100, 4))}%`
                                  : '4px';
                                const countText = t('dashboard.nvUnit', { count: item.activeCount });
                                const tooltip = `${item.departmentName}: ${countText} (${item.percent.toFixed(1)}%)`;
                                return (
                                  <div
                                    key={item.departmentId}
                                    className="dept-chart-col"
                                    title={tooltip}
                                  >
                                    <div className="dept-chart-bar-wrap">
                                      <div
                                        className={`dept-chart-bar${isZero ? ' is-zero' : ''}`}
                                        style={{ height: barHeight }}
                                      >
                                        <span className={`dept-chart-bar-value${isZero ? ' is-zero' : ''}`}>
                                          <strong>{countText}</strong>
                                          <span>({item.percent.toFixed(1)}%)</span>
                                        </span>
                                      </div>
                                    </div>
                                  </div>
                                );
                              })}
                            </div>
                          </div>
                          <div
                            className="dept-chart-xaxis"
                            style={{ gridTemplateColumns }}
                          >
                            {data.byDepartment.map((item) => (
                              <div
                                key={item.departmentId}
                                className={`dept-chart-label${item.activeCount === 0 ? ' is-muted' : ''}`}
                                title={item.departmentName}
                              >
                                {item.departmentName}
                              </div>
                            ))}
                          </div>
                        </div>
                      </div>
                    </div>
                  );
                })()
              )}

              <footer className="dash-chart-footer">
                <div className="dash-legend">
                  <span className="dash-legend-dot" aria-hidden="true" />
                  <span>{t('dashboard.chartLegend')}</span>
                </div>
                {topDepartment && (
                  <p className="dash-top-dept">
                    {t('dashboard.chartTopDept')}{' '}
                    <strong>{topDepartment.departmentName}</strong> (
                    {t('dashboard.nvUnit', { count: topDepartment.activeCount })} ·{' '}
                    {topDepartment.percent.toFixed(1)}%)
                  </p>
                )}
              </footer>
            </div>
          </>
        )
      )}

      {toastMsg && (
        <div className="dash-toast" role="status" aria-live="polite">
          <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
            <path d="M22 11.08V12a10 10 0 1 1-5.93-9.14" />
            <polyline points="22 4 12 14.01 9 11.01" />
          </svg>
          <span>{toastMsg}</span>
        </div>
      )}
    </div>
  );
}
