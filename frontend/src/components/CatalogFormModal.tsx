import { useState, type FormEvent } from 'react';
import { ApiException } from '../api/employeeApi';
import type { CatalogRequest } from '../types/employee';

export interface CatalogItem {
  id: number;
  code: string;
  name: string;
  description?: string;
  employeeCount: number;
}

interface CatalogFormModalProps {
  entityLabel: string;
  codePlaceholder: string;
  namePlaceholder: string;
  item: CatalogItem | null;
  onClose: () => void;
  onSubmit: (payload: CatalogRequest, id?: number) => Promise<void>;
}

export function CatalogFormModal({
  entityLabel,
  codePlaceholder,
  namePlaceholder,
  item,
  onClose,
  onSubmit,
}: CatalogFormModalProps) {
  const isEdit = Boolean(item);

  const [code, setCode] = useState(item?.code ?? '');
  const [name, setName] = useState(item?.name ?? '');
  const [description, setDescription] = useState(item?.description ?? '');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const validateClient = (): Record<string, string> => {
    const nextErrors: Record<string, string> = {};
    if (!code.trim()) {
      nextErrors.code = `Mã ${entityLabel} không được để trống`;
    } else if (code.trim().length > 50) {
      nextErrors.code = `Mã ${entityLabel} tối đa 50 ký tự`;
    }

    if (!name.trim()) {
      nextErrors.name = `Tên ${entityLabel} không được để trống`;
    } else if (name.trim().length > 100) {
      nextErrors.name = `Tên ${entityLabel} tối đa 100 ký tự`;
    }

    if (description.trim().length > 255) {
      nextErrors.description = 'Mô tả tối đa 255 ký tự';
    }
    return nextErrors;
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setSubmitError(null);
    const clientErrors = validateClient();
    if (Object.keys(clientErrors).length > 0) {
      setErrors(clientErrors);
      return;
    }

    setErrors({});
    setSubmitting(true);
    try {
      await onSubmit(
        {
          code: code.trim(),
          name: name.trim(),
          description: description.trim() || null,
        },
        item?.id,
      );
    } catch (err) {
      if (err instanceof ApiException) {
        setSubmitError(err.message);
        if (err.fieldErrors) {
          setErrors(err.fieldErrors);
        }
      } else {
        setSubmitError(`Không thể lưu ${entityLabel}. Vui lòng thử lại.`);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2>{isEdit ? `Cập nhật ${entityLabel}` : `Thêm ${entityLabel} mới`}</h2>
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

        <form onSubmit={handleSubmit}>
          <div className="form-grid">
            <div className="form-group">
              <label>Mã {entityLabel} *</label>
              <input
                value={code}
                onChange={(e) => setCode(e.target.value)}
                placeholder={codePlaceholder}
              />
              {errors.code && <span className="error-text">{errors.code}</span>}
            </div>

            <div className="form-group">
              <label>Tên {entityLabel} *</label>
              <input
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder={namePlaceholder}
              />
              {errors.name && <span className="error-text">{errors.name}</span>}
            </div>

            <div className="form-group full-width">
              <label>Mô tả</label>
              <textarea
                rows={3}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder={`Mô tả ngắn về ${entityLabel}...`}
              />
              {errors.description && <span className="error-text">{errors.description}</span>}
            </div>
          </div>

          <div className="modal-footer">
            <button type="button" className="btn btn-secondary" onClick={onClose}>
              Hủy
            </button>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Đang lưu...' : isEdit ? 'Cập nhật' : 'Thêm mới'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
