import { useState } from 'react';
import { emitNotificationsRefresh } from '../api/notificationApi';
import { resetEmployeePassword } from '../api/passwordApi';
import { ProfileAvatar } from './ProfileAvatar';
import { TempPasswordModal } from './TempPasswordModal';
import { useAuth } from '../context/AuthContext';
import { useLanguage } from '../context/LanguageContext';
import type { Employee } from '../types/employee';
import { formatVnd } from '../types/payroll';
import { formatDate } from '../utils/dateFormat';

interface EmployeeDetailModalProps {
  employee: Employee;
  onClose: () => void;
}

export function EmployeeDetailModal({ employee, onClose }: EmployeeDetailModalProps) {
  const { user } = useAuth();
  const { t } = useLanguage();
  const isAdmin = user?.role === 'ADMIN';
  const [resetModalOpen, setResetModalOpen] = useState(false);

  const canResetPassword =
    isAdmin &&
    employee.status === 'ACTIVE' &&
    Boolean(employee.username) &&
    employee.id !== user?.employeeId &&
    employee.username !== user?.username;

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <div className="employee-name-cell">
            <ProfileAvatar name={employee.fullName} avatar={employee.avatar} size="md" />
            <h2>{t('employees.detailTitle', { name: employee.fullName })}</h2>
          </div>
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

        <div className="detail-grid">
          <div className="detail-item">
            <label>{t('profile.employeeCode')}</label>
            <strong>{employee.employeeCode}</strong>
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
            <span>
              {employee.gender ? t(`common.gender.${employee.gender}`) || employee.gender : '—'}
            </span>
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
          {employee.status === 'RESIGNED' && (
            <div className="detail-item">
              <label>{t('profile.resignedDate')}</label>
              <span>{formatDate(employee.resignedDate)}</span>
            </div>
          )}
          {isAdmin && (
            <div className="detail-item">
              <label>{t('profile.baseSalary')}</label>
              <strong>{formatVnd(employee.baseSalary)}</strong>
            </div>
          )}
          <div className="detail-item">
            <label>{t('profile.accountRole')}</label>
            <span>
              {employee.username || '—'}
              {employee.role ? ` (${t(`common.role.${employee.role}`) || employee.role})` : ''}
            </span>
          </div>
        </div>

        <div className="modal-footer">
          {canResetPassword && (
            <button
              type="button"
              className="btn btn-secondary"
              onClick={() => setResetModalOpen(true)}
            >
              {t('employees.resetPasswordBtn')}
            </button>
          )}
          <button className="btn btn-primary" onClick={onClose}>
            {t('common.close')}
          </button>
        </div>
      </div>

      {resetModalOpen && (
        <TempPasswordModal
          targetName={employee.fullName}
          targetCode={employee.employeeCode}
          nested
          onConfirm={async () => {
            const res = await resetEmployeePassword(employee.id);
            emitNotificationsRefresh();
            return res;
          }}
          onClose={() => setResetModalOpen(false)}
        />
      )}
    </div>
  );
}
