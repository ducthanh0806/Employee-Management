import { useState, type FormEvent } from 'react';
import { ApiException } from '../api/employeeApi';
import { DatePicker } from './CustomDatePicker';
import { CustomSelect } from './CustomSelect';
import type { Role } from '../types/auth';
import type {
  Department,
  Employee,
  EmployeeRequest,
  EmployeeStatus,
  Gender,
  Position,
} from '../types/employee';

interface EmployeeFormModalProps {
  employee: Employee | null;
  departments: Department[];
  positions: Position[];
  currentUserRole: Role;
  currentEmployeeId?: number | null;
  lockedDepartmentId?: number;
  onClose: () => void;
  onSubmit: (payload: EmployeeRequest, id?: number) => Promise<void>;
}

export function EmployeeFormModal({
  employee,
  departments,
  positions,
  currentUserRole,
  currentEmployeeId,
  lockedDepartmentId,
  onClose,
  onSubmit,
}: EmployeeFormModalProps) {
  const isEdit = Boolean(employee);
  const isAdmin = currentUserRole === 'ADMIN';
  const isEditingSelfAdmin = isEdit && isAdmin && employee?.id === currentEmployeeId;

  const [employeeCode, setEmployeeCode] = useState(employee?.employeeCode ?? '');
  const [fullName, setFullName] = useState(employee?.fullName ?? '');
  const [dateOfBirth, setDateOfBirth] = useState(employee?.dateOfBirth ?? '');
  const [gender, setGender] = useState<Gender | ''>(employee?.gender ?? '');
  const [phone, setPhone] = useState(employee?.phone ?? '');
  const [email, setEmail] = useState(employee?.email ?? '');
  const [address, setAddress] = useState(employee?.address ?? '');
  const [departmentId, setDepartmentId] = useState<string>(
    employee
      ? String(employee.departmentId)
      : lockedDepartmentId
        ? String(lockedDepartmentId)
        : '',
  );
  const [positionId, setPositionId] = useState<string>(
    employee ? String(employee.positionId) : '',
  );
  const [hireDate, setHireDate] = useState(employee?.hireDate ?? '');
  const [status, setStatus] = useState<EmployeeStatus>(employee?.status ?? 'ACTIVE');
  const [role, setRole] = useState<Role>(employee?.role ?? 'EMPLOYEE');
  const [baseSalary, setBaseSalary] = useState<string>(
    employee?.baseSalary != null ? String(employee.baseSalary) : '',
  );
  const [resignedDate, setResignedDate] = useState<string>(employee?.resignedDate ?? '');

  const [errors, setErrors] = useState<Record<string, string>>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const hasCurrentDepartment =
    !employee || departments.some((d) => d.id === employee.departmentId);
  const hasCurrentPosition =
    !employee || positions.some((p) => p.id === employee.positionId);

  const validateClient = (): Record<string, string> => {
    const nextErrors: Record<string, string> = {};
    if (!employeeCode.trim()) nextErrors.employeeCode = 'Mã nhân viên không được để trống';
    if (!fullName.trim()) nextErrors.fullName = 'Họ tên không được để trống';
    if (!departmentId) nextErrors.departmentId = 'Vui lòng chọn phòng ban';
    if (!positionId) nextErrors.positionId = 'Vui lòng chọn chức vụ';
    if (!hireDate) nextErrors.hireDate = 'Ngày vào làm không được để trống';

    if (dateOfBirth) {
      const today = new Date().toISOString().slice(0, 10);
      if (dateOfBirth >= today) {
        nextErrors.dateOfBirth = 'Ngày sinh phải nhỏ hơn ngày hiện tại';
      }
    }

    if (phone.trim() && !/^\+?[0-9]{9,15}$/.test(phone.trim())) {
      nextErrors.phone = 'Số điện thoại không đúng định dạng (9-15 chữ số)';
    }

    if (email.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      nextErrors.email = 'Email không đúng định dạng';
    }

    if (isAdmin && baseSalary.trim() !== '') {
      const parsed = Number(baseSalary.trim());
      if (!Number.isFinite(parsed) || parsed < 0 || !Number.isInteger(parsed)) {
        nextErrors.baseSalary = 'Lương cơ bản phải là số nguyên lớn hơn hoặc bằng 0';
      }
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
      const payload: EmployeeRequest = {
        employeeCode: employeeCode.trim(),
        fullName: fullName.trim(),
        dateOfBirth: dateOfBirth || null,
        gender: gender || null,
        phone: phone.trim() || null,
        email: email.trim() || null,
        address: address.trim() || null,
        departmentId: Number(departmentId),
        positionId: Number(positionId),
        hireDate,
        status: isAdmin ? status : employee?.status ?? 'ACTIVE',
        ...(isAdmin ? { role } : {}),
        ...(isAdmin && baseSalary.trim() !== '' ? { baseSalary: Number(baseSalary.trim()) } : {}),
        ...(isAdmin && status === 'RESIGNED' && resignedDate ? { resignedDate } : {}),
      };
      await onSubmit(payload, employee?.id);
    } catch (err) {
      if (err instanceof ApiException) {
        setSubmitError(err.message);
        if (err.fieldErrors) {
          setErrors(err.fieldErrors);
        }
      } else {
        setSubmitError('Không thể lưu nhân viên. Vui lòng thử lại.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <h2>{isEdit ? 'Cập nhật nhân viên' : 'Thêm nhân viên mới'}</h2>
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
              <label>Mã nhân viên *</label>
              <input
                value={employeeCode}
                onChange={(e) => setEmployeeCode(e.target.value)}
                placeholder="VD: NV001"
              />
              {errors.employeeCode && <span className="error-text">{errors.employeeCode}</span>}
            </div>

            <div className="form-group">
              <label>Họ và tên *</label>
              <input
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                placeholder="Nguyễn Văn A"
              />
              {errors.fullName && <span className="error-text">{errors.fullName}</span>}
            </div>

            <div className="form-group">
              <label>Ngày sinh</label>
              <DatePicker
                value={dateOfBirth}
                ariaLabel="Ngày sinh"
                onChange={setDateOfBirth}
              />
              {errors.dateOfBirth && <span className="error-text">{errors.dateOfBirth}</span>}
            </div>

            <div className="form-group">
              <label>Giới tính</label>
              <CustomSelect
                value={gender}
                options={[
                  { value: '', label: '-- Chọn --' },
                  { value: 'MALE', label: 'Nam' },
                  { value: 'FEMALE', label: 'Nữ' },
                  { value: 'OTHER', label: 'Khác' },
                ]}
                onChange={(val) => setGender(val as Gender | '')}
              />
            </div>

            <div className="form-group">
              <label>Số điện thoại</label>
              <input
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                placeholder="0912345678"
              />
              {errors.phone && <span className="error-text">{errors.phone}</span>}
            </div>

            <div className="form-group">
              <label>Email</label>
              <input
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="email@company.com"
              />
              {errors.email && <span className="error-text">{errors.email}</span>}
            </div>

            <div className="form-group">
              <label>Phòng ban *</label>
              <CustomSelect
                value={departmentId}
                disabled={Boolean(lockedDepartmentId)}
                options={[
                  { value: '', label: '-- Chọn phòng ban --' },
                  ...(!hasCurrentDepartment && employee
                    ? [
                        {
                          value: String(employee.departmentId),
                          label: `${employee.departmentName} (Đã ngừng hoạt động)`,
                        },
                      ]
                    : []),
                  ...departments.map((d) => ({ value: String(d.id), label: d.name })),
                ]}
                onChange={setDepartmentId}
              />
              {errors.departmentId && <span className="error-text">{errors.departmentId}</span>}
            </div>

            <div className="form-group">
              <label>Chức vụ *</label>
              <CustomSelect
                value={positionId}
                options={[
                  { value: '', label: '-- Chọn chức vụ --' },
                  ...(!hasCurrentPosition && employee
                    ? [
                        {
                          value: String(employee.positionId),
                          label: `${employee.positionName} (Đã ngừng hoạt động)`,
                        },
                      ]
                    : []),
                  ...positions.map((p) => ({ value: String(p.id), label: p.name })),
                ]}
                onChange={setPositionId}
              />
              {errors.positionId && <span className="error-text">{errors.positionId}</span>}
            </div>

            <div className="form-group">
              <label>Ngày vào làm *</label>
              <DatePicker
                value={hireDate}
                allowClear={false}
                ariaLabel="Ngày vào làm"
                onChange={setHireDate}
              />
              {errors.hireDate && <span className="error-text">{errors.hireDate}</span>}
            </div>

            {isEdit && isAdmin && (
              <div className="form-group">
                <label>Trạng thái</label>
                <CustomSelect
                  value={status}
                  disabled={isEditingSelfAdmin}
                  options={[
                    { value: 'ACTIVE', label: 'Đang làm' },
                    { value: 'RESIGNED', label: 'Nghỉ việc' },
                  ]}
                  onChange={(val) => setStatus(val as EmployeeStatus)}
                />
                {isEditingSelfAdmin && (
                  <span className="helper-note">
                    Không thể tự chuyển tài khoản Admin của chính mình sang Nghỉ việc.
                  </span>
                )}
              </div>
            )}

            {isAdmin && (
              <div className="form-group">
                <label>Vai trò tài khoản</label>
                <CustomSelect
                  value={role === 'ADMIN' ? 'EMPLOYEE' : role}
                  disabled={isEditingSelfAdmin}
                  options={[
                    { value: 'EMPLOYEE', label: 'Nhân viên' },
                    { value: 'MANAGER', label: 'Quản lý' },
                  ]}
                  onChange={(val) => setRole(val as Role)}
                />
                {isEditingSelfAdmin && (
                  <span className="helper-note">
                    Không thể tự hạ vai trò tài khoản Admin của chính mình.
                  </span>
                )}
              </div>
            )}

            {isAdmin && (
              <div className="form-group">
                <label>Lương cơ bản (VNĐ)</label>
                <input
                  type="number"
                  min={0}
                  step={1000}
                  value={baseSalary}
                  onChange={(e) => setBaseSalary(e.target.value)}
                  placeholder={isEdit ? 'Để trống nếu giữ nguyên' : 'VD: 15000000'}
                />
                {errors.baseSalary && <span className="error-text">{errors.baseSalary}</span>}
              </div>
            )}

            {isAdmin && status === 'RESIGNED' && (
              <div className="form-group">
                <label>Ngày nghỉ việc</label>
                <DatePicker
                  value={resignedDate}
                  ariaLabel="Ngày nghỉ việc"
                  onChange={setResignedDate}
                />
                <span className="helper-note">
                  Để trống sẽ tự động lấy ngày hiện tại khi chuyển sang Nghỉ việc.
                </span>
                {errors.resignedDate && <span className="error-text">{errors.resignedDate}</span>}
              </div>
            )}

            {!isEdit && (
              <div className="form-group full-width">
                <span className="helper-note">
                  Tài khoản đăng nhập sẽ được tạo tự động với tên đăng nhập và mật khẩu mặc định là Mã nhân viên.
                </span>
              </div>
            )}

            <div className="form-group full-width">
              <label>Địa chỉ</label>
              <input
                value={address}
                onChange={(e) => setAddress(e.target.value)}
                placeholder="Số nhà, đường, quận/huyện, tỉnh/thành"
              />
              {errors.address && <span className="error-text">{errors.address}</span>}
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
