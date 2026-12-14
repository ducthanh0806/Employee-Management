import { useMemo, useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiException } from '../api/employeeApi';
import { changePasswordApi } from '../api/passwordApi';
import { PageScrollContainer } from '../components/DataTableCard';
import { PasswordInput } from '../components/PasswordInput';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import { getDefaultRouteForRole } from './LoginPage';

export function ChangePasswordPage() {
  const { user, applyAuthSession } = useAuth();
  const { t } = useLanguage();
  const navigate = useNavigate();

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const checklist = useMemo(() => {
    const byteLength = new TextEncoder().encode(newPassword).length;
    const hasLength = newPassword.length >= 8 && newPassword.length <= 72 && byteLength <= 72;
    const hasUpper = /[A-Z]/.test(newPassword);
    const hasLower = /[a-z]/.test(newPassword);
    const hasDigit = /[0-9]/.test(newPassword);
    const diffOld = newPassword.length > 0 && newPassword !== currentPassword;
    const lowerNew = newPassword.toLowerCase();
    const matchesCode =
      user &&
      (lowerNew === user.username.toLowerCase() ||
        (user.employeeCode && lowerNew === user.employeeCode.toLowerCase()));
    const diffCode = newPassword.length > 0 && !matchesCode;

    return [
      { key: 'length', label: t('changePassword.ruleLength'), met: hasLength },
      { key: 'upper', label: t('changePassword.ruleUpper'), met: hasUpper },
      { key: 'lower', label: t('changePassword.ruleLower'), met: hasLower },
      { key: 'digit', label: t('changePassword.ruleDigit'), met: hasDigit },
      { key: 'diffOld', label: t('changePassword.ruleDiffOld'), met: diffOld },
      { key: 'diffCode', label: t('changePassword.ruleDiffCode'), met: diffCode },
    ];
  }, [newPassword, currentPassword, user, t]);

  const strength = useMemo(() => {
    if (!newPassword) {
      return { segments: 0, levelClass: '', label: t('changePassword.strengthEmpty') };
    }
    let score = 0;
    if (newPassword.length >= 8) score += 1;
    if (/[A-Z]/.test(newPassword) && /[a-z]/.test(newPassword)) score += 1;
    if (/[0-9]/.test(newPassword)) score += 1;
    if (newPassword.length >= 12 || /[^A-Za-z0-9]/.test(newPassword)) score += 1;

    if (score <= 1) {
      return { segments: 1, levelClass: 'level-weak', label: t('changePassword.strengthWeak') };
    }
    if (score === 2) {
      return { segments: 2, levelClass: 'level-medium', label: t('changePassword.strengthMedium') };
    }
    if (score === 3) {
      return { segments: 3, levelClass: 'level-strong', label: t('changePassword.strengthStrong') };
    }
    return { segments: 4, levelClass: 'level-very-strong', label: t('changePassword.strengthVeryStrong') };
  }, [newPassword, t]);

  const validateClient = (): string | null => {
    if (!currentPassword || !newPassword || !confirmPassword) {
      return t('changePassword.errMissing');
    }
    const byteLength = new TextEncoder().encode(newPassword).length;
    if (newPassword.length < 8 || newPassword.length > 72 || byteLength > 72) {
      return t('changePassword.errLength');
    }
    if (!/[A-Z]/.test(newPassword) || !/[a-z]/.test(newPassword) || !/[0-9]/.test(newPassword)) {
      return t('changePassword.errComplexity');
    }
    if (newPassword === currentPassword) {
      return t('changePassword.errSameAsOld');
    }
    const lowerNew = newPassword.toLowerCase();
    if (
      user &&
      (lowerNew === user.username.toLowerCase() ||
        (user.employeeCode && lowerNew === user.employeeCode.toLowerCase()))
    ) {
      return t('changePassword.errSameAsCode');
    }
    if (newPassword !== confirmPassword) {
      return t('changePassword.errMismatch');
    }
    return null;
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setSuccessMsg(null);

    const validationError = validateClient();
    if (validationError) {
      setError(validationError);
      return;
    }

    const wasForced = Boolean(user?.mustChangePassword);
    setSubmitting(true);
    try {
      const response = await changePasswordApi({
        currentPassword,
        newPassword,
      });
      applyAuthSession(response);
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      if (wasForced) {
        navigate(getDefaultRouteForRole(response.user.role), { replace: true });
      } else {
        setSuccessMsg(t('changePassword.success'));
      }
    } catch (err) {
      if (err instanceof ApiException) {
        setError(err.message);
      } else {
        setError(t('login.connectError'));
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <PageScrollContainer>
      <div className="change-password-page">
      <div className="card change-password-card">
        <div className="change-password-header">
          <h1>{t('changePassword.title')}</h1>
        </div>

        {user?.mustChangePassword && (
          <div className="alert-warning">{t('changePassword.forcedBanner')}</div>
        )}
        {error && <div className="alert-error">{error}</div>}
        {successMsg && <div className="alert-success">{successMsg}</div>}

        <ul className="password-checklist" aria-label={t('changePassword.rulesHint')}>
          {checklist.map((item) => (
            <li
              key={item.key}
              className={`password-checklist-item${item.met ? ' is-met' : ''}`}
            >
              <span className="password-checklist-icon" aria-hidden="true">
                {item.met ? (
                  <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4">
                    <polyline points="20 6 9 17 4 12" />
                  </svg>
                ) : (
                  <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <circle cx="12" cy="12" r="9" />
                  </svg>
                )}
              </span>
              <span>{item.label}</span>
            </li>
          ))}
        </ul>

        <form onSubmit={(e) => void handleSubmit(e)} className="change-password-form">
          <div className="form-group">
            <label htmlFor="currentPassword">{t('changePassword.currentLabel')}</label>
            <PasswordInput
              id="currentPassword"
              value={currentPassword}
              onChange={(e) => setCurrentPassword(e.target.value)}
              placeholder={t('changePassword.currentPlaceholder')}
              autoComplete="current-password"
            />
          </div>

          <div className="form-group">
            <label htmlFor="newPassword">{t('changePassword.newLabel')}</label>
            <PasswordInput
              id="newPassword"
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              placeholder={t('changePassword.newPlaceholder')}
              autoComplete="new-password"
            />
            <div className="password-strength-wrap">
              <div className="password-strength-header">
                <span>{t('changePassword.strengthTitle')}</span>
                <span className={`password-strength-label ${strength.levelClass}`}>
                  {strength.label}
                </span>
              </div>
              <div className="password-strength-bar" aria-hidden="true">
                {[1, 2, 3, 4].map((seg) => (
                  <span
                    key={seg}
                    className={`password-strength-segment${
                      seg <= strength.segments ? ` active ${strength.levelClass}` : ''
                    }`}
                  />
                ))}
              </div>
            </div>
          </div>

          <div className="form-group">
            <label htmlFor="confirmPassword">{t('changePassword.confirmLabel')}</label>
            <PasswordInput
              id="confirmPassword"
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
              placeholder={t('changePassword.confirmPlaceholder')}
              autoComplete="new-password"
            />
          </div>

          <button
            type="submit"
            className="btn btn-primary change-password-submit"
            disabled={submitting}
          >
            {submitting ? t('changePassword.submitting') : t('changePassword.submit')}
          </button>
        </form>
      </div>
    </div>
    </PageScrollContainer>
  );
}
