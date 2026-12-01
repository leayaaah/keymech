import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import { toast } from '../../utils/toast';
import '../../styles/auth.css';
import '../../styles/customer.css';

function PasswordInput({ id, ...props }) {
  const [visible, setVisible] = useState(false);

  return (
    <div className="km-password-wrap">
      <input id={id} type={visible ? 'text' : 'password'} {...props} />
      <button
        type="button"
        className="km-password-toggle"
        aria-label="Hiển thị mật khẩu"
        aria-pressed={visible}
        aria-controls={id}
        onClick={() => setVisible((value) => !value)}
      >
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor"
          strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6-10-6-10-6Z" />
          <circle cx="12" cy="12" r="2.5" />
          {visible && <path d="m3 3 18 18" />}
        </svg>
      </button>
    </div>
  );
}

/**
 * Trang Đổi mật khẩu (chỉ Customer, Figma frame 3:566).
 * Kết nối PUT /api/users/me/password.
 */
export function ChangePasswordPage() {
  const { changePassword } = useAuth();

  const [oldPassword, setOldPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [errors, setErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);
  const [serverError, setServerError] = useState('');

  const validate = () => {
    const next = {};

    if (!oldPassword) {
      next.oldPassword = 'Vui lòng nhập mật khẩu hiện tại.';
    }
    if (!newPassword) {
      next.newPassword = 'Vui lòng nhập mật khẩu mới.';
    } else if (newPassword.length < 8) {
      next.newPassword = 'Mật khẩu mới phải có ít nhất 8 ký tự.';
    } else if (newPassword === oldPassword) {
      next.newPassword = 'Mật khẩu mới không được trùng mật khẩu hiện tại.';
    }
    if (!confirmPassword) {
      next.confirmPassword = 'Vui lòng xác nhận mật khẩu mới.';
    } else if (confirmPassword !== newPassword) {
      next.confirmPassword = 'Mật khẩu xác nhận không trùng khớp.';
    }

    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setServerError('');
    if (!validate()) return;

    setSubmitting(true);
    try {
      await changePassword({ oldPassword, newPassword });
      toast.success('Cập nhật mật khẩu thành công!');
      setOldPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setErrors({});
    } catch (err) {
      setServerError(
        err.response?.data?.message ||
          'Không thể đổi mật khẩu. Vui lòng kiểm tra lại mật khẩu hiện tại.'
      );
    } finally {
      setSubmitting(false);
    }
  };

  const passwordsMatch = Boolean(confirmPassword && confirmPassword === newPassword);

  return (
    <form className="km-account-card km-account-form km-password-form" onSubmit={handleSubmit} noValidate>
      <header className="km-account-form-heading">
        <h1 className="km-page-title">Đổi mật khẩu</h1>
        <p className="km-auth-subtitle">Cập nhật mật khẩu đăng nhập KeyMech của bạn.</p>
      </header>

      {serverError && (
        <div role="alert" className="km-alert-error">
          {serverError}
        </div>
      )}

      <div className="km-field">
        <div className="km-field-label-row">
          <label htmlFor="change-old-password" className="km-label">
            Mật khẩu hiện tại <span className="km-required">*</span>
          </label>
          <Link to="/forgot-password">Quên mật khẩu?</Link>
        </div>
        <PasswordInput
          id="change-old-password"
          autoComplete="current-password"
          className={`km-input ${errors.oldPassword ? 'km-input--error' : ''}`}
          aria-invalid={Boolean(errors.oldPassword)}
          aria-describedby={errors.oldPassword ? 'change-old-error' : undefined}
          value={oldPassword}
          onChange={(e) => {
            setOldPassword(e.target.value);
            if (errors.oldPassword) setErrors((p) => ({ ...p, oldPassword: '' }));
          }}
        />
        {errors.oldPassword && <p id="change-old-error" className="km-field-error">{errors.oldPassword}</p>}
      </div>

      <div className="km-field">
        <label htmlFor="change-new-password" className="km-label">
          Mật khẩu mới <span className="km-required">*</span>
        </label>
        <PasswordInput
          id="change-new-password"
          autoComplete="new-password"
          className={`km-input ${errors.newPassword ? 'km-input--error' : ''}`}
          aria-invalid={Boolean(errors.newPassword)}
          aria-describedby={errors.newPassword ? 'change-new-hint change-new-error' : 'change-new-hint'}
          value={newPassword}
          onChange={(e) => {
            setNewPassword(e.target.value);
            if (errors.newPassword) setErrors((p) => ({ ...p, newPassword: '' }));
          }}
        />
        <div id="change-new-hint" className="km-password-hint">
          <strong>Tối thiểu 8 ký tự</strong>
          <p>Nên kết hợp chữ, số và ký tự đặc biệt.</p>
        </div>
        {errors.newPassword && <p id="change-new-error" className="km-field-error">{errors.newPassword}</p>}
      </div>

      <div className="km-field">
        <label htmlFor="change-confirm-password" className="km-label">
          Xác nhận mật khẩu mới <span className="km-required">*</span>
        </label>
        <PasswordInput
          id="change-confirm-password"
          autoComplete="new-password"
          className={`km-input ${errors.confirmPassword ? 'km-input--error' : ''}`}
          aria-invalid={Boolean(errors.confirmPassword)}
          aria-describedby={errors.confirmPassword || passwordsMatch ? 'change-confirm-feedback' : undefined}
          value={confirmPassword}
          onChange={(e) => {
            setConfirmPassword(e.target.value);
            if (errors.confirmPassword) setErrors((p) => ({ ...p, confirmPassword: '' }));
          }}
        />
        {errors.confirmPassword ? (
          <p id="change-confirm-feedback" className="km-field-error">{errors.confirmPassword}</p>
        ) : passwordsMatch && (
          <p id="change-confirm-feedback" className="km-password-match">Mật khẩu xác nhận trùng khớp.</p>
        )}
      </div>

      <div className="km-profile-actions km-password-actions">
        <button type="submit" className="km-btn km-btn-primary" disabled={submitting}>
          {submitting ? 'Đang cập nhật...' : 'Xác nhận đổi mật khẩu'}
        </button>
        <Link to="/customer/profile" className="km-btn km-btn-soft">Quay lại hồ sơ</Link>
      </div>
    </form>
  );
}

export default ChangePasswordPage;
