import { useState } from 'react';
import { ApiException } from '../api/employeeApi';
import { useLanguage } from '../context/LanguageContext';
import type { PasswordResetResult } from '../types/auth';

interface TempPasswordModalProps {
  targetName: string;
  targetCode: string;
  nested?: boolean;
  onConfirm: () => Promise<PasswordResetResult>;
  onClose: () => void;
}

export function TempPasswordModal({
  targetName,
  targetCode,
  nested = false,
  onConfirm,
  onClose,
}: TempPasswordModalProps) {
  const { t } = useLanguage();
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [result, setResult] = useState<PasswordResetResult | null>(null);
  const [copied, setCopied] = useState(false);

  const handleClose = () => {
    setResult(null);
    setError(null);
    setCopied(false);
    onClose();
  };

  const handleConfirm = async () => {
    setError(null);
    setSubmitting(true);
    try {
      const res = await onConfirm();
      setResult(res);
    } catch (err) {
      if (err instanceof ApiException) {
        if (err.status === 409) {
          setError(err.message || t('pwdRequests.conflictError'));
        } else {
          setError(err.message);
        }
      } else {
        setError(t('login.connectError'));
      }
    } finally {
      setSubmitting(false);
    }
  };

  const handleCopy = async () => {
    if (!result) return;
    const text = result.temporaryPassword;
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
    } catch {
      const textarea = document.createElement('textarea');
      textarea.value = text;
      textarea.style.position = 'fixed';
      textarea.style.opacity = '0';
      document.body.appendChild(textarea);
      textarea.select();
      document.execCommand('copy');
      document.body.removeChild(textarea);
      setCopied(true);
    }
  };

  return (
    <div
      className={nested ? 'modal-backdrop modal-backdrop-nested' : 'modal-backdrop'}
      onClick={handleClose}
    >
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2>{result ? t('pwdRequests.resultTitle') : t('pwdRequests.confirmTitle')}</h2>
          <button
            type="button"
            className="modal-close-btn"
            onClick={handleClose}
            aria-label={t('common.close')}
            title={t('common.close')}
          >
            ×
          </button>
        </div>

        {error && <div className="alert-error">{error}</div>}

        {!result ? (
          <>
            <p>
              {t('pwdRequests.confirmMessage', {
                name: targetName,
                code: targetCode,
              })}
            </p>
            <div className="modal-footer">
              <button
                type="button"
                className="btn btn-secondary"
                onClick={handleClose}
                disabled={submitting}
              >
                {t('common.cancel')}
              </button>
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => void handleConfirm()}
                disabled={submitting}
              >
                {submitting ? t('pwdRequests.resetting') : t('pwdRequests.confirmBtn')}
              </button>
            </div>
          </>
        ) : (
          <>
            <p>
              {t('pwdRequests.tempPasswordLabel', {
                name: result.fullName,
                code: result.employeeCode,
              })}
            </p>
            <div className="temp-password-box">
              <code className="temp-password-value">{result.temporaryPassword}</code>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => void handleCopy()}
              >
                {copied ? t('pwdRequests.copiedBtn') : t('pwdRequests.copyBtn')}
              </button>
            </div>
            <p className="temp-password-warning">{t('pwdRequests.oneTimeWarning')}</p>
            <div className="modal-footer">
              <button type="button" className="btn btn-primary" onClick={handleClose}>
                {t('common.close')}
              </button>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
