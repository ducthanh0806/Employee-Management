import { useState, type FormEvent } from 'react';
import { ApiException } from '../api/employeeApi';
import { formatVnd, type PayrollRecord, type PayrollUpdateRequest } from '../types/payroll';

interface PayrollEditModalProps {
  record: PayrollRecord;
  onClose: () => void;
  onSubmit: (id: number, payload: PayrollUpdateRequest) => Promise<void>;
}

export function PayrollEditModal({ record, onClose, onSubmit }: PayrollEditModalProps) {
  const [allowance, setAllowance] = useState<string>(String(record.allowance ?? 0));
  const [bonus, setBonus] = useState<string>(String(record.bonus ?? 0));
  const [deduction, setDeduction] = useState<string>(String(record.deduction ?? 0));

  const [errors, setErrors] = useState<Record<string, string>>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const parseNonNegativeInt = (raw: string, label: string): { value?: number; error?: string } => {
    const trimmed = raw.trim();
    if (trimmed === '') {
      return { error: `${label} không được để trống` };
    }
    const num = Number(trimmed);
    if (!Number.isFinite(num) || num < 0 || !Number.isInteger(num)) {
      return { error: `${label} phải là số nguyên lớn hơn hoặc bằng 0` };
    }
    return { value: num };
  };

  const previewAllowance = Number(allowance);
  const previewBonus = Number(bonus);
  const previewDeduction = Number(deduction);
  const previewNet =
    Number.isFinite(previewAllowance) &&
    Number.isFinite(previewBonus) &&
    Number.isFinite(previewDeduction)
      ? record.grossPay + record.overtimePay + previewAllowance + previewBonus - previewDeduction
      : null;

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setSubmitError(null);

    const nextErrors: Record<string, string> = {};
    const aRes = parseNonNegativeInt(allowance, 'Phụ cấp');
    const bRes = parseNonNegativeInt(bonus, 'Thưởng');
    const dRes = parseNonNegativeInt(deduction, 'Khấu trừ');

    if (aRes.error) nextErrors.allowance = aRes.error;
    if (bRes.error) nextErrors.bonus = bRes.error;
    if (dRes.error) nextErrors.deduction = dRes.error;

    if (Object.keys(nextErrors).length > 0) {
      setErrors(nextErrors);
      return;
    }

    setErrors({});
    setSubmitting(true);
    try {
      await onSubmit(record.id, {
        allowance: aRes.value ?? 0,
        bonus: bRes.value ?? 0,
        deduction: dRes.value ?? 0,
      });
    } catch (err) {
      if (err instanceof ApiException) {
        setSubmitError(err.message);
        if (err.fieldErrors) {
          setErrors(err.fieldErrors);
        }
      } else {
        setSubmitError('Không thể cập nhật bảng lương. Vui lòng thử lại.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2>
            Cập nhật lương tháng {record.month}/{record.year} — {record.employeeName} (
            {record.employeeCode})
          </h2>
          <button
            type="button"
            className="modal-close-btn"
            onClick={onClose}
            aria-label="Đóng"
            title="Đóng"
          >
            ×
          </button>
        </div>

        {submitError && <div className="alert-error">{submitError}</div>}

        <div className="detail-grid" style={{ marginBottom: 14 }}>
          <div className="detail-item">
            <label>Lương theo giờ công</label>
            <strong>{formatVnd(record.grossPay)}</strong>
          </div>
          <div className="detail-item">
            <label>Lương tăng ca</label>
            <strong>{formatVnd(record.overtimePay)}</strong>
          </div>
          <div className="detail-item">
            <label>Thực nhận dự kiến</label>
            <strong>{previewNet != null ? formatVnd(previewNet) : '—'}</strong>
          </div>
        </div>

        <form onSubmit={handleSubmit}>
          <div className="form-grid">
            <div className="form-group">
              <label htmlFor="payroll-allowance">Phụ cấp (VNĐ) *</label>
              <input
                id="payroll-allowance"
                type="number"
                min={0}
                step={1000}
                value={allowance}
                onChange={(e) => setAllowance(e.target.value)}
              />
              {errors.allowance && <span className="error-text">{errors.allowance}</span>}
            </div>

            <div className="form-group">
              <label htmlFor="payroll-bonus">Thưởng (VNĐ) *</label>
              <input
                id="payroll-bonus"
                type="number"
                min={0}
                step={1000}
                value={bonus}
                onChange={(e) => setBonus(e.target.value)}
              />
              {errors.bonus && <span className="error-text">{errors.bonus}</span>}
            </div>

            <div className="form-group full-width">
              <label htmlFor="payroll-deduction">Khấu trừ (VNĐ) *</label>
              <input
                id="payroll-deduction"
                type="number"
                min={0}
                step={1000}
                value={deduction}
                onChange={(e) => setDeduction(e.target.value)}
              />
              {errors.deduction && <span className="error-text">{errors.deduction}</span>}
            </div>
          </div>

          <div className="modal-footer">
            <button type="button" className="btn btn-secondary" onClick={onClose}>
              Hủy
            </button>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Đang lưu...' : 'Lưu thay đổi'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
