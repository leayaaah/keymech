import { useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';

/**
 * Trang hiển thị lỗi 403 - Không đủ quyền truy cập.
 */
export function ForbiddenPage() {
  const { user, isStaffOrAdmin } = useAuth();

  useEffect(() => {
    document.title = 'Không đủ quyền truy cập | KeyMech';
  }, []);

  const homePath = user?.role === 'ADMIN' ? '/admin' : user?.role === 'STAFF' ? '/staff' : '/';
  const homeLabel =
    user?.role === 'ADMIN'
      ? 'Về trang quản trị'
      : user?.role === 'STAFF'
        ? 'Về khu nhân viên'
        : 'Về trang chủ';

  return (
    <div
      role="region"
      aria-label="Không đủ quyền truy cập"
      className="km-error-page"
    >
      <div className="km-error-card">
        <div className="km-error-page-code km-error-page-code--forbidden">
          403
        </div>
        <h1>
          Bạn không đủ quyền truy cập
        </h1>
        <p>
          Tài khoản hiện tại của bạn không có quyền truy cập vào khu vực này.
        </p>
        <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap', justifyContent: 'center' }}>
          <Link to={homePath} className="km-btn km-btn-primary">
            {homeLabel}
          </Link>
          {!isStaffOrAdmin && (
            <Link to="/products" className="km-btn km-btn-soft">
              Khám phá sản phẩm
            </Link>
          )}
        </div>
      </div>
    </div>
  );
}

export default ForbiddenPage;
