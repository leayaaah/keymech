import { Link } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';

/**
 * Trang hiển thị lỗi 404 - Không tìm thấy trang / sản phẩm đã ẩn.
 */
export function NotFoundPage() {
  const { user, isStaffOrAdmin } = useAuth();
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
      aria-label="Trang không tồn tại"
      className="km-error-page"
    >
      <div className="km-error-card">
        <div className="km-error-page-code">
          404
        </div>
        <h1>
          Trang không tồn tại
        </h1>
        <p>
          Đường dẫn hoặc sản phẩm bạn yêu cầu không tồn tại hoặc hiện không khả dụng.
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

export default NotFoundPage;
