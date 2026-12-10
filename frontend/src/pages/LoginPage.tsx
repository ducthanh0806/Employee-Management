import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiException } from '../api/employeeApi';
import { forgotPasswordApi } from '../api/passwordApi';
import { AppPreferencesControls } from '../components/AppPreferencesControls';
import { PasswordInput } from '../components/PasswordInput';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import type { Role } from '../types/auth';

export function getDefaultRouteForRole(_role: Role): string {
  return '/dashboard';
}

export function LoginPage() {
  const { login } = useAuth();
  const { t } = useLanguage();
  const navigate = useNavigate();

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const [forgotOpen, setForgotOpen] = useState(false);
  const [forgotCode, setForgotCode] = useState('');
  const [forgotSubmitting, setForgotSubmitting] = useState(false);
  const [forgotError, setForgotError] = useState<string | null>(null);
  const [forgotSuccess, setForgotSuccess] = useState<string | null>(null);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!username.trim() || !password) {
      setError(t('login.missingFields'));
      return;
    }

    setSubmitting(true);
    try {
      const loggedInUser = await login(username.trim(), password);
      navigate(
        loggedInUser.mustChangePassword
          ? '/change-password'
          : getDefaultRouteForRole(loggedInUser.role),
        { replace: true },
      );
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

  const openForgotModal = () => {
    setForgotCode(username.trim());
    setForgotError(null);
    setForgotSuccess(null);
    setForgotOpen(true);
  };

  const closeForgotModal = () => {
    setForgotOpen(false);
    setForgotError(null);
    setForgotSuccess(null);
  };

  const handleForgotSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setForgotError(null);
    setForgotSuccess(null);
    const trimmed = forgotCode.trim();
    if (!trimmed) {
      setForgotError(t('forgot.missingCode'));
      return;
    }

    setForgotSubmitting(true);
    try {
      await forgotPasswordApi({ employeeCode: trimmed });
      setForgotSuccess(t('forgot.neutralSuccess'));
    } catch (err) {
      if (err instanceof ApiException) {
        if (err.status === 429) {
          setForgotError(t('forgot.rateLimited'));
        } else {
          setForgotError(err.message);
        }
      } else {
        setForgotError(t('login.connectError'));
      }
    } finally {
      setForgotSubmitting(false);
    }
  };

  return (
    <div className="login-page">
      <div className="login-prefs-bar">
        <AppPreferencesControls />
      </div>
      <div className="card login-card">
        <div className="login-header">
          <h1>{t('app.brand')}</h1>
          <p>{t('login.subtitle')}</p>
        </div>

        {error && <div className="alert-error">{error}</div>}

        <form onSubmit={handleSubmit} className="login-form">
          <div className="form-group">
            <label htmlFor="username">{t('login.username')}</label>
            <input
              id="username"
              type="text"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              placeholder={t('login.usernamePlaceholder')}
              autoFocus
              autoComplete="username"
            />
          </div>

          <div className="form-group">
            <label htmlFor="password">{t('login.password')}</label>
            <PasswordInput
              id="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder={t('login.passwordPlaceholder')}
              autoComplete="current-password"
            />
          </div>

          <button type="submit" className="btn btn-primary login-submit" disabled={submitting}>
            {submitting ? t('login.submitting') : t('login.submit')}
          </button>
        </form>

        <div className="login-forgot-wrap">
          <button type="button" className="link-button" onClick={openForgotModal}>
            {t('login.forgotPassword')}
          </button>
        </div>

        {import.meta.env.DEV && (
          <div className="dev-accounts-hint">
            <strong>{t('login.devTitle')}</strong>
            <ul>
              <li>
                <code>ADMIN001</code> / <code>ADMIN001</code> — {t('common.role.ADMIN')}
              </li>
              <li>
                <code>MGR001</code> / <code>MGR001</code> — {t('login.devManager')}
              </li>
              <li>
                <code>EMP001</code> / <code>EMP001</code> — {t('login.devEmployee')}
              </li>
            </ul>
          </div>
        )}
      </div>

      {forgotOpen && (
        <div className="modal-backdrop" onClick={closeForgotModal}>
          <div className="modal" onClick={(e) => e.stopPropagation()}>
            <div className="modal-header">
              <h2>{t('forgot.title')}</h2>
              <button
                type="button"
                className="modal-close-btn"
                onClick={closeForgotModal}
                aria-label={t('common.close')}
                title={t('common.close')}
              >
                ×
              </button>
            </div>

            <p>{t('forgot.description')}</p>

            {forgotError && <div className="alert-error">{forgotError}</div>}
            {forgotSuccess && <div className="alert-success">{forgotSuccess}</div>}

            <form onSubmit={(e) => void handleForgotSubmit(e)}>
              <div className="form-group">
                <label htmlFor="forgotEmployeeCode">{t('forgot.employeeCodeLabel')}</label>
                <input
                  id="forgotEmployeeCode"
                  type="text"
                  value={forgotCode}
                  onChange={(e) => setForgotCode(e.target.value)}
                  placeholder={t('forgot.employeeCodePlaceholder')}
                  autoFocus
                />
              </div>

              <div className="modal-footer">
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={closeForgotModal}
                  disabled={forgotSubmitting}
                >
                  {t('common.close')}
                </button>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={forgotSubmitting}
                >
                  {forgotSubmitting ? t('forgot.submitting') : t('forgot.submit')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
