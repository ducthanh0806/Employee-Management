import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react';
import { ApiException, fetchMyEmployee, updateMyEmployee } from '../api/employeeApi';
import { DatePicker } from '../components/CustomDatePicker';
import { CustomSelect } from '../components/CustomSelect';
import { PageScrollContainer } from '../components/DataTableCard';
import {
  AVATAR_PRESETS,
  ProfileAvatar,
  resizeImageFileToDataUrl,
} from '../components/ProfileAvatar';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import type { Employee, Gender } from '../types/employee';
import { formatDate } from '../utils/dateFormat';

export function MyProfilePage() {
  const { refreshUser } = useAuth();
  const { t } = useLanguage();
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const [employee, setEmployee] = useState<Employee | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  const [editing, setEditing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const [fullName, setFullName] = useState('');
  const [dateOfBirth, setDateOfBirth] = useState('');
  const [gender, setGender] = useState<Gender | ''>('');
  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');
  const [address, setAddress] = useState('');
  const [formAvatar, setFormAvatar] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    fetchMyEmployee()
      .then((data) => {
        if (!cancelled) {
          setEmployee(data);
        }
      })
      .catch((err) => {
        if (!cancelled) {
          setError(
            err instanceof ApiException
              ? err.message
              : t('profile.loadError'),
          );
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, []);

  const syncFormFromEmployee = (emp: Employee) => {
    setFullName(emp.fullName || '');
    setDateOfBirth(emp.dateOfBirth || '');
    setGender(emp.gender || '');
    setPhone(emp.phone || '');
    setEmail(emp.email || '');
    setAddress(emp.address || '');
    setFormAvatar(emp.avatar ?? null);
    setFormError(null);
    setFieldErrors({});
  };

  const handleStartEdit = () => {
    if (!employee) return;
    syncFormFromEmployee(employee);
    setSuccessMsg(null);
    setEditing(true);
  };

  const handleCancelEdit = () => {
    setEditing(false);
    setFormError(null);
    setFieldErrors({});
  };

  const handleAvatarFileChange = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    setFormError(null);
    try {
      const dataUrl = await resizeImageFileToDataUrl(file);
      setFormAvatar(dataUrl);
    } catch (err) {
      setFormError(err instanceof Error ? err.message : 'Không thể xử lý ảnh đại diện.');
    }
  };

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setFormError(null);
    setFieldErrors({});
    setSuccessMsg(null);

    if (!fullName.trim()) {
      setFieldErrors({ fullName: t('profile.fullNameRequired') });
      return;
    }

    setSaving(true);
    try {
      const updated = await updateMyEmployee({
        fullName: fullName.trim(),
        dateOfBirth: dateOfBirth || null,
        gender: (gender as Gender) || null,
        phone: phone.trim() || null,
        email: email.trim() || null,
        address: address.trim() || null,
        avatar: formAvatar,
      });
      setEmployee(updated);
      setEditing(false);
      setSuccessMsg(t('profile.updateSuccess'));
      await refreshUser();
    } catch (err) {
      if (err instanceof ApiException) {
        setFormError(err.message);
        if (err.fieldErrors) {
          setFieldErrors(err.fieldErrors);
        }
      } else {
        setFormError(t('profile.updateError'));
      }
    } finally {
      setSaving(false);
    }
  };

  if (loading) {
    return (
      <PageScrollContainer>
        <div className="card">{t('profile.loading')}</div>
      </PageScrollContainer>
    );
  }

  if (error) {
    return (
      <PageScrollContainer>
        <div className="alert-error">{error}</div>
      </PageScrollContainer>
    );
  }

  if (!employee) {
    return null;
  }

  const canEditProfile = employee.status === 'ACTIVE';

  return (
    <PageScrollContainer>
      <div className="header">
        <h1>{t('profile.title')}</h1>
      </div>

      {successMsg && <div className="alert-success">{successMsg}</div>}

      <div className="card profile-hero">
        <div className="profile-hero-left">
          <ProfileAvatar
            name={editing ? fullName || employee.fullName : employee.fullName}
            avatar={editing ? formAvatar : employee.avatar}
            size="lg"
          />
          <div className="profile-hero-info">
            <h2>{employee.fullName}</h2>
            <p className="profile-hero-sub">
              {employee.employeeCode} • {employee.positionName} — {employee.departmentName}
            </p>
            <span
              className={`badge ${
                employee.status === 'ACTIVE' ? 'badge-active' : 'badge-status-resigned'
              }`}
            >
              {employee.status === 'ACTIVE' ? t('common.active') : t('common.resigned')}
            </span>
          </div>
        </div>

        {canEditProfile && !editing && (
          <button type="button" className="btn btn-primary" onClick={handleStartEdit}>
            {t('profile.editBtn')}
          </button>
        )}
      </div>

      <div className="card">
        <h3 className="profile-section-title">{t('profile.personalSection')}</h3>

        {editing ? (
          <form onSubmit={handleSubmit}>
            {formError && <div className="alert-error">{formError}</div>}

            <div className="avatar-picker">
              <div className="avatar-picker-preview">
                <ProfileAvatar
                  name={fullName || employee.fullName}
                  avatar={formAvatar}
                  size="md"
                />
                <div className="avatar-picker-actions">
                  <input
                    ref={fileInputRef}
                    type="file"
                    accept="image/png,image/jpeg,image/webp,image/gif"
                    style={{ display: 'none' }}
                    onChange={handleAvatarFileChange}
                  />
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => fileInputRef.current?.click()}
                  >
                    {t('profile.chooseImage')}
                  </button>
                  <button
                    type="button"
                    className="btn btn-secondary btn-sm"
                    onClick={() => setFormAvatar(null)}
                  >
                    {t('profile.defaultAvatar')}
                  </button>
                  <span className="helper-note">{t('profile.imageHint')}</span>
                </div>
              </div>

              <div className="avatar-preset-list">
                <span className="helper-note">{t('profile.presetHint')}</span>
                {AVATAR_PRESETS.map((preset) => (
                  <button
                    key={preset.id}
                    type="button"
                    className={`avatar-preset-btn ${formAvatar === preset.id ? 'active' : ''}`}
                    style={{ background: preset.background }}
                    title={preset.label}
                    aria-label={preset.label}
                    onClick={() => setFormAvatar(preset.id)}
                  />
                ))}
              </div>
            </div>

            <div className="form-grid">
              <div className="form-group">
                <label htmlFor="profile-full-name">{t('profile.fullName')} *</label>
                <input
                  id="profile-full-name"
                  type="text"
                  maxLength={150}
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  required
                />
                {fieldErrors.fullName && (
                  <span className="field-error">{fieldErrors.fullName}</span>
                )}
              </div>

              <div className="form-group">
                <label htmlFor="profile-dob">{t('profile.dob')}</label>
                <DatePicker
                  id="profile-dob"
                  value={dateOfBirth}
                  ariaLabel={t('profile.dob')}
                  onChange={setDateOfBirth}
                />
                {fieldErrors.dateOfBirth && (
                  <span className="field-error">{fieldErrors.dateOfBirth}</span>
                )}
              </div>

              <div className="form-group">
                <label htmlFor="profile-gender">{t('profile.gender')}</label>
                <CustomSelect
                  id="profile-gender"
                  value={gender}
                  options={[
                    { value: '', label: t('profile.genderUnselected') },
                    { value: 'MALE', label: t('common.gender.MALE') },
                    { value: 'FEMALE', label: t('common.gender.FEMALE') },
                    { value: 'OTHER', label: t('common.gender.OTHER') },
                  ]}
                  onChange={(val) => setGender(val as Gender | '')}
                />
                {fieldErrors.gender && <span className="field-error">{fieldErrors.gender}</span>}
              </div>

              <div className="form-group">
                <label htmlFor="profile-phone">{t('profile.phone')}</label>
                <input
                  id="profile-phone"
                  type="text"
                  maxLength={20}
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="VD: 0912345678"
                />
                {fieldErrors.phone && <span className="field-error">{fieldErrors.phone}</span>}
              </div>

              <div className="form-group">
                <label htmlFor="profile-email">{t('profile.email')}</label>
                <input
                  id="profile-email"
                  type="email"
                  maxLength={150}
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="VD: ten@example.com"
                />
                {fieldErrors.email && <span className="field-error">{fieldErrors.email}</span>}
              </div>

              <div className="form-group full-width">
                <label htmlFor="profile-address">{t('profile.address')}</label>
                <input
                  id="profile-address"
                  type="text"
                  maxLength={255}
                  value={address}
                  onChange={(e) => setAddress(e.target.value)}
                  placeholder={t('profile.addressPlaceholder')}
                />
                {fieldErrors.address && (
                  <span className="field-error">{fieldErrors.address}</span>
                )}
              </div>
            </div>

            <div className="modal-footer">
              <button
                type="button"
                className="btn btn-secondary"
                onClick={handleCancelEdit}
                disabled={saving}
              >
                {t('common.cancel')}
              </button>
              <button type="submit" className="btn btn-primary" disabled={saving}>
                {saving ? t('common.saving') : t('profile.saveChanges')}
              </button>
            </div>
          </form>
        ) : (
          <div className="detail-grid">
            <div className="detail-item">
              <label>{t('profile.fullName')}</label>
              <span>{employee.fullName}</span>
            </div>
            <div className="detail-item">
              <label>{t('profile.dob')}</label>
              <span>{formatDate(employee.dateOfBirth)}</span>
            </div>
            <div className="detail-item">
              <label>{t('profile.gender')}</label>
              <span>{employee.gender ? t(`common.gender.${employee.gender}`) : '—'}</span>
            </div>
            <div className="detail-item">
              <label>{t('profile.phone')}</label>
              <span>{employee.phone || '—'}</span>
            </div>
            <div className="detail-item">
              <label>{t('profile.email')}</label>
              <span>{employee.email || '—'}</span>
            </div>
            <div className="detail-item">
              <label>{t('profile.address')}</label>
              <span>{employee.address || '—'}</span>
            </div>
          </div>
        )}

        <hr className="profile-section-divider" />

        <h3 className="profile-section-title profile-readonly-heading">
          <svg
            width="15"
            height="15"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth="2"
            aria-hidden="true"
          >
            <rect x="3" y="11" width="18" height="11" rx="2" />
            <path d="M7 11V7a5 5 0 0 1 10 0v4" />
          </svg>
          <span>{t('profile.companySection')}</span>
        </h3>
        <div className="detail-grid detail-readonly-grid">
          <div className="detail-item">
            <label>{t('profile.employeeCode')}</label>
            <strong>{employee.employeeCode}</strong>
          </div>
          <div className="detail-item">
            <label>{t('profile.accountRole')}</label>
            <span>
              {employee.username || employee.employeeCode} (
              {employee.role ? t(`common.role.${employee.role}`) : '—'})
            </span>
          </div>
          <div className="detail-item">
            <label>{t('profile.department')}</label>
            <span>{employee.departmentName}</span>
          </div>
          <div className="detail-item">
            <label>{t('profile.position')}</label>
            <span>{employee.positionName}</span>
          </div>
          <div className="detail-item">
            <label>{t('profile.hireDate')}</label>
            <span>{formatDate(employee.hireDate)}</span>
          </div>
          <div className="detail-item">
            <label>{t('profile.status')}</label>
            <span
              className={`badge ${
                employee.status === 'ACTIVE' ? 'badge-active' : 'badge-status-resigned'
              }`}
            >
              {employee.status === 'ACTIVE' ? t('common.active') : t('common.resigned')}
            </span>
          </div>
        </div>
      </div>
    </PageScrollContainer>
  );
}
