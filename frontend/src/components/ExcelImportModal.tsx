import { useRef, useState, type ChangeEvent } from 'react';
import { triggerBlobDownload } from '../api/dashboardApi';
import { ApiException } from '../api/employeeApi';
import {
  downloadImportTemplate,
  importExcelFile,
  type ExcelImportResult,
  type ImportEntityType,
} from '../api/importApi';
import { useLanguage } from '../context/LanguageContext';

interface ExcelImportModalProps {
  type: ImportEntityType;
  title: string;
  onClose: () => void;
  onSuccess: () => void | Promise<void>;
}

function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function ExcelImportModal({
  type,
  title,
  onClose,
  onSuccess,
}: ExcelImportModalProps) {
  const { t } = useLanguage();
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [selectedFile, setSelectedFile] = useState<File | null>(null);
  const [downloadingTemplate, setDownloadingTemplate] = useState(false);
  const [importing, setImporting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [result, setResult] = useState<ExcelImportResult | null>(null);
  const [showErrorPopup, setShowErrorPopup] = useState(false);

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0] ?? null;
    setErrorMsg(null);
    setResult(null);
    setShowErrorPopup(false);
    setSelectedFile(file);
  };

  const handleDownloadTemplate = async () => {
    setDownloadingTemplate(true);
    setErrorMsg(null);
    try {
      const downloaded = await downloadImportTemplate(type);
      triggerBlobDownload(downloaded.blob, downloaded.filename);
    } catch (err) {
      if (err instanceof ApiException) {
        setErrorMsg(err.message);
      } else {
        setErrorMsg(t('import.templateError'));
      }
    } finally {
      setDownloadingTemplate(false);
    }
  };

  const handleSubmit = async () => {
    if (!selectedFile) {
      setErrorMsg(t('import.noFileSelected'));
      return;
    }

    setImporting(true);
    setErrorMsg(null);
    setResult(null);
    setShowErrorPopup(false);

    try {
      const res = await importExcelFile(type, selectedFile);
      setResult(res);
      if (res.success) {
        await onSuccess();
      } else {
        setShowErrorPopup(true);
      }
    } catch (err) {
      if (err instanceof ApiException) {
        setErrorMsg(err.message);
      } else {
        setErrorMsg(t('import.uploadError'));
      }
    } finally {
      setImporting(false);
    }
  };

  return (
    <>
      <div
        className="modal-backdrop"
        onClick={() => {
          if (!importing && !showErrorPopup) {
            onClose();
          }
        }}
      >
        <div
          className="modal"
          role="dialog"
          aria-modal="true"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="modal-header">
            <h2>{t('import.modalTitle', { title })}</h2>
            <button
              type="button"
              className="modal-close-btn"
              onClick={onClose}
              aria-label={t('common.close')}
              title={t('common.close')}
            >
              ×
            </button>
          </div>

          <div className="import-guide-box">
            <div className="import-guide-text">
              <p className="import-guide-rule">{t('import.guideUpsert')}</p>
              <p className="import-guide-rule">{t('import.guideRollback')}</p>
            </div>
            <button
              type="button"
              className="btn btn-outlined btn-sm btn-with-icon"
              disabled={downloadingTemplate || importing}
              onClick={handleDownloadTemplate}
            >
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                <path d="M12 3v12" />
                <path d="m7 10 5 5 5-5" />
                <path d="M5 21h14" />
              </svg>
              <span>
                {downloadingTemplate ? t('import.downloadingTemplate') : t('import.downloadTemplate')}
              </span>
            </button>
          </div>

          <div
            className="import-dropzone"
            onClick={() => !importing && fileInputRef.current?.click()}
            role="button"
            tabIndex={0}
            onKeyDown={(e) => {
              if ((e.key === 'Enter' || e.key === ' ') && !importing) {
                e.preventDefault();
                fileInputRef.current?.click();
              }
            }}
          >
            <input
              ref={fileInputRef}
              type="file"
              accept=".xlsx"
              onChange={handleFileChange}
              style={{ display: 'none' }}
            />
            <svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" aria-hidden="true">
              <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
              <polyline points="14 2 14 8 20 8" />
              <path d="M12 18v-6" />
              <path d="m9 15 3-3 3 3" />
            </svg>
            {selectedFile ? (
              <div className="import-file-selected">
                <strong>{selectedFile.name}</strong>
                <span>{formatBytes(selectedFile.size)}</span>
              </div>
            ) : (
              <div className="import-file-placeholder">
                <strong>{t('import.pickFileTitle')}</strong>
                <span>{t('import.pickFileHint')}</span>
              </div>
            )}
          </div>

          {errorMsg && <div className="alert-error">{errorMsg}</div>}

          {result && result.success && (
            <div className="alert-success">
              <strong>{t('import.successTitle')}</strong>
              <div className="import-summary-grid">
                <div>
                  <span>{t('import.totalRows')}:</span> <strong>{result.totalRows}</strong>
                </div>
                <div>
                  <span>{t('import.createdCount')}:</span> <strong>{result.createdCount}</strong>
                </div>
                <div>
                  <span>{t('import.updatedCount')}:</span> <strong>{result.updatedCount}</strong>
                </div>
              </div>
            </div>
          )}

          {result && !result.success && !showErrorPopup && (
            <div className="alert-error" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 12 }}>
              <span>{t('import.cancelledSummary', { count: result.errorCount })}</span>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => setShowErrorPopup(true)}
              >
                {t('import.viewErrorsBtn')}
              </button>
            </div>
          )}

          <div className="modal-footer">
            <button
              type="button"
              className="btn btn-secondary"
              disabled={importing}
              onClick={onClose}
            >
              {t('common.close')}
            </button>
            <button
              type="button"
              className="btn btn-primary btn-with-icon"
              disabled={!selectedFile || importing}
              onClick={handleSubmit}
            >
              <span>{importing ? t('import.importing') : t('import.submitBtn')}</span>
            </button>
          </div>
        </div>
      </div>

      {showErrorPopup && result && !result.success && (
        <div
          className="modal-backdrop modal-backdrop-nested"
          onClick={() => setShowErrorPopup(false)}
        >
          <div
            className="modal"
            role="alertdialog"
            aria-modal="true"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="modal-header">
              <h2>{t('import.errorPopupTitle')}</h2>
              <button
                type="button"
                className="modal-close-btn"
                onClick={() => setShowErrorPopup(false)}
                aria-label={t('common.close')}
                title={t('common.close')}
              >
                ×
              </button>
            </div>

            <div className="alert-error">
              {t('import.cancelledSummary', { count: result.errorCount })}
            </div>

            <div className="table-wrapper import-error-table-wrap">
              <table>
                <thead>
                  <tr>
                    <th style={{ width: 90 }}>{t('import.colRow')}</th>
                    <th style={{ width: 200 }}>{t('import.colIdentifier')}</th>
                    <th>{t('import.colError')}</th>
                  </tr>
                </thead>
                <tbody>
                  {result.errors.map((errItem, idx) => (
                    <tr key={`${errItem.rowNumber}-${idx}`}>
                      <td>
                        <strong>{errItem.rowNumber}</strong>
                      </td>
                      <td>{errItem.identifier || '—'}</td>
                      <td className="col-wrap">{errItem.message}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="modal-footer">
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => setShowErrorPopup(false)}
              >
                {t('common.close')}
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
