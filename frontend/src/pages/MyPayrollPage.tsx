import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ApiException } from '../api/employeeApi';
import { fetchMyPayroll } from '../api/payrollApi';
import { formatMinutesToHours } from '../components/AttendanceMonthlyView';
import { MonthPicker } from '../components/CustomDatePicker';
import { PageScrollContainer } from '../components/DataTableCard';
import { useLanguage } from '../context/LanguageContext';
import { formatVnd, type PayrollRecord } from '../types/payroll';
import { formatDateTime } from '../utils/dateFormat';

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

export function MyPayrollPage() {
  const { t } = useLanguage();
  const [searchParams] = useSearchParams();
  const monthParamRaw = searchParams.get('month');
  const monthParam = monthParamRaw && /^\d{4}-\d{2}$/.test(monthParamRaw) ? monthParamRaw : null;

  const [monthValue, setMonthValue] = useState(() => monthParam ?? getCurrentMonthValue());
  const [payslip, setPayslip] = useState<PayrollRecord | null>(null);
  const [loading, setLoading] = useState(true);
  const [notFinalized, setNotFinalized] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (monthParam) {
      setMonthValue(monthParam);
    }
  }, [monthParam]);

  const [yearStr, monthStr] = monthValue.split('-');
  const year = Number(yearStr);
  const month = Number(monthStr);

  const loadPayslip = useCallback(async () => {
    setLoading(true);
    setError(null);
    setNotFinalized(false);
    setPayslip(null);
    try {
      const data = await fetchMyPayroll(year, month);
      setPayslip(data);
    } catch (err) {
      if (err instanceof ApiException && err.status === 404) {
        setNotFinalized(true);
      } else {
        setError(err instanceof ApiException ? err.message : 'Không thể tải phiếu lương.');
      }
    } finally {
      setLoading(false);
    }
  }, [year, month]);

  useEffect(() => {
    loadPayslip();
  }, [loadPayslip]);

  return (
    <PageScrollContainer>
      <div className="header no-print">
        <h1>{t('payroll.myTitle')}</h1>
        <div className="filters">
          <label htmlFor="my-payroll-month" className="helper-note">
            {t('common.month')}:
          </label>
          <MonthPicker
            id="my-payroll-month"
            value={monthValue}
            ariaLabel={t('common.month')}
            onChange={(val) => {
              if (val) setMonthValue(val);
            }}
          />
          {payslip && (
            <button type="button" className="btn btn-primary" onClick={() => window.print()}>
              {t('payroll.printBtn')}
            </button>
          )}
        </div>
      </div>

      {error && <div className="alert-error no-print">{error}</div>}

      {loading ? (
        <div className="card">{t('payroll.myLoading')}</div>
      ) : notFinalized ? (
        <div className="card">{t('payroll.myNotFinalized', { month, year })}</div>
      ) : (
        payslip && (
          <div className="card payslip-sheet">
            <div className="payslip-header">
              <div>
                <h2>{t('payroll.payslipTitle', { month: payslip.month, year: payslip.year })}</h2>
                <p className="helper-note">{t('payroll.currencyUnit')}</p>
              </div>
              <span className="badge badge-active">{t('payroll.finalizedBadge')}</span>
            </div>

            <div className="detail-grid" style={{ marginBottom: 16 }}>
              <div className="detail-item">
                <label>{t('profile.employeeCode')}</label>
                <strong>{payslip.employeeCode}</strong>
              </div>
              <div className="detail-item">
                <label>{t('profile.fullName')}</label>
                <strong>{payslip.employeeName}</strong>
              </div>
              <div className="detail-item">
                <label>{t('profile.department')}</label>
                <span>{payslip.departmentName}</span>
              </div>
              <div className="detail-item">
                <label>{t('profile.position')}</label>
                <span>{payslip.positionName}</span>
              </div>
            </div>

            <h3 className="payslip-section-title">{t('payroll.sec1Title')}</h3>
            <div className="table-wrapper" style={{ marginBottom: 16 }}>
              <table className="table-tabular">
                <tbody>
                  <tr>
                    <td>{t('payroll.stdHours')}</td>
                    <td>
                      {formatMinutesToHours(payslip.standardWorkingMinutes)} ({payslip.standardWorkingDays}{' '}
                      {t('common.days')})
                    </td>
                    <td>{t('payroll.paidHours')}</td>
                    <td>
                      <strong>{formatMinutesToHours(payslip.paidRegularMinutes)}</strong>
                    </td>
                  </tr>
                  <tr>
                    <td>{t('payroll.actualHours')}</td>
                    <td>
                      {formatMinutesToHours(payslip.workedRegularMinutes)} ({payslip.workedDays} {t('common.days')})
                    </td>
                    <td>{t('payroll.otHours')}</td>
                    <td>
                      <strong>{formatMinutesToHours(payslip.overtimeMinutes)}</strong>
                    </td>
                  </tr>
                  <tr>
                    <td>{t('payroll.paidLeave')}</td>
                    <td>{formatMinutesToHours(payslip.paidLeaveMinutes)}</td>
                    <td>{t('payroll.holidays')}</td>
                    <td>{payslip.holidayDays} {t('common.days')}</td>
                  </tr>
                  <tr>
                    <td>{t('payroll.unpaidLeave')}</td>
                    <td>{payslip.unpaidLeaveDays} {t('common.days')}</td>
                    <td>{t('payroll.weekendWork')}</td>
                    <td>{payslip.weekendWorkDays} {t('common.days')}</td>
                  </tr>
                </tbody>
              </table>
            </div>

            <h3 className="payslip-section-title">{t('payroll.sec2Title')}</h3>
            <div className="table-wrapper" style={{ marginBottom: 16 }}>
              <table className="table-tabular">
                <tbody>
                  <tr>
                    <td>{t('payroll.baseSalary')}</td>
                    <td className="text-right">{formatVnd(payslip.baseSalary)}</td>
                  </tr>
                  <tr>
                    <td>
                      {t('payroll.hourlySalary')} ({formatMinutesToHours(payslip.paidRegularMinutes)} /{' '}
                      {formatMinutesToHours(payslip.standardWorkingMinutes)})
                    </td>
                    <td className="text-right">{formatVnd(payslip.grossPay)}</td>
                  </tr>
                  <tr>
                    <td>{t('payroll.otSalary')} ({formatMinutesToHours(payslip.overtimeMinutes)})</td>
                    <td className="text-right">{formatVnd(payslip.overtimePay)}</td>
                  </tr>
                  <tr>
                    <td>{t('payroll.allowance')}</td>
                    <td className="text-right">{formatVnd(payslip.allowance)}</td>
                  </tr>
                  <tr>
                    <td>{t('payroll.bonus')}</td>
                    <td className="text-right">{formatVnd(payslip.bonus)}</td>
                  </tr>
                  <tr>
                    <td>{t('payroll.deduction')}</td>
                    <td className="text-right">- {formatVnd(payslip.deduction)}</td>
                  </tr>
                  <tr className="payslip-net-row">
                    <td>
                      <strong>{t('payroll.netPay')}</strong>
                    </td>
                    <td className="text-right">
                      <strong>{formatVnd(payslip.netPay)}</strong>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>

            <div className="detail-grid">
              <div className="detail-item">
                <label>{t('payroll.finalizedBy')}</label>
                <span>{payslip.finalizedByName || '—'}</span>
              </div>
              <div className="detail-item">
                <label>{t('payroll.finalizedAt')}</label>
                <span>{formatDateTime(payslip.finalizedAt)}</span>
              </div>
            </div>
          </div>
        )
      )}
    </PageScrollContainer>
  );
}
