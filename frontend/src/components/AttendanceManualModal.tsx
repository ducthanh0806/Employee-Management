import { useState, type FormEvent } from 'react';
import { ApiException } from '../api/employeeApi';
import type { AttendanceDayDetail, AttendanceManualRequest } from '../types/attendance';
import { CustomSelect } from './CustomSelect';

interface AttendanceManualModalProps {
  employeeId: number;
  employeeName: string;
  employeeCode: string;
  day: AttendanceDayDetail;
  onClose: () => void;
  onSubmit: (payload: AttendanceManualRequest) => Promise<void>;
}

function toTimeInputValue(time: string | null | undefined): string {
  if (!time) return '';
  return time.slice(0, 5);
}

export function AttendanceManualModal({
  employeeId,
  employeeName,
  employeeCode,
  day,
  onClose,
  onSubmit,
}: AttendanceManualModalProps) {
  const existing = day.record;
  const [mode, setMode] = useState<'WORK' | 'ON_LEAVE'>(
    existing?.status === 'ON_LEAVE' ? 'ON_LEAVE' : 'WORK',
  );
  const [checkInTime, setCheckInTime] = useState(
    toTimeInputValue(existing?.checkInTime) || '08:30',
  );
  const [checkOutTime, setCheckOutTime] = useState(
    toTimeInputValue(existing?.checkOutTime) || '17:30',
  );
  const [note, setNote] = useState(existing?.note ?? '');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);

    if (mode === 'WORK' && !checkInTime) {
      setError('Vui lòng nhập giờ check-in.');
      return;
    }
    if (mode === 'WORK' && checkOutTime && checkOutTime < checkInTime) {
      setError('Giờ check-out không được nhỏ hơn giờ check-in.');
      return;
    }

    setSubmitting(true);
    try {
      await onSubmit({
        employeeId,
        workDate: day.date,
        checkInTime: mode === 'ON_LEAVE' ? null : checkInTime,
        checkOutTime: mode === 'ON_LEAVE' ? null : checkOutTime || null,
        status: mode === 'ON_LEAVE' ? 'ON_LEAVE' : undefined,
        note: note.trim() || null,
      });
    } catch (err) {
      if (err instanceof ApiException) {
        setError(err.message);
      } else {
        setError('Không thể cập nhật chấm công.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-backdrop modal-backdrop-top" onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2>
            Chỉnh công thủ công — {employeeName} ({employeeCode})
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

        {error && <div className="alert-error">{error}</div>}

        <form onSubmit={handleSubmit}>
          <div className="form-grid">
            <div className="form-group">
              <label>Ngày chấm công</label>
              <input type="text" value={day.date} disabled />
            </div>

            <div className="form-group">
              <label htmlFor="manual-mode">Loại ghi nhận</label>
              <CustomSelect
                id="manual-mode"
                value={mode}
                options={[
                  { value: 'WORK', label: 'Đi làm (tự tính theo giờ vào/ra)' },
                  { value: 'ON_LEAVE', label: 'Nghỉ phép' },
                ]}
                onChange={(val) => setMode(val as 'WORK' | 'ON_LEAVE')}
              />
            </div>

            {mode === 'WORK' && (
              <>
                <div className="form-group">
                  <label htmlFor="manual-checkin">Giờ check-in</label>
                  <input
                    id="manual-checkin"
                    type="time"
                    value={checkInTime}
                    onChange={(e) => setCheckInTime(e.target.value)}
                    required
                  />
                </div>
                <div className="form-group">
                  <label htmlFor="manual-checkout">Giờ check-out</label>
                  <input
                    id="manual-checkout"
                    type="time"
                    value={checkOutTime}
                    onChange={(e) => setCheckOutTime(e.target.value)}
                  />
                </div>
              </>
            )}

            <div className="form-group full-width">
              <label htmlFor="manual-note">Ghi chú</label>
              <textarea
                id="manual-note"
                rows={4}
                maxLength={255}
                value={note}
                onChange={(e) => setNote(e.target.value)}
                placeholder="Lý do điều chỉnh công..."
              />
            </div>
          </div>

          <div className="modal-footer">
            <button type="button" className="btn btn-secondary" onClick={onClose}>
              Hủy
            </button>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Đang lưu...' : 'Lưu điều chỉnh'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
