import { Link } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import '../../styles/portal.css';

/**
 * Trang Tổng quan nhân viên (căn chỉnh theo thiết kế Stitch khu Admin).
 */
export function StaffDashboardPage() {
  const { user, isAdmin } = useAuth();

  return (
    <>
      <div className="km-portal-top">
        <div>
          <div className="km-portal-breadcrumb" aria-label="Breadcrumb">
            <span>Khu vực nhân viên</span>
            <span aria-hidden="true">›</span>
            <strong style={{ color: 'var(--color-primary-deep)' }}>Tổng quan vận hành</strong>
          </div>
          <h1 className="km-portal-title">Tổng quan nhân viên</h1>
          <p className="km-portal-subtitle">
            Xin chào {user?.fullName || user?.email}. Chọn nghiệp vụ cần xử lý bên dưới.
          </p>
        </div>

        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
          <Link to="/staff/products/new" className="km-btn km-btn-primary">
            + Thêm sản phẩm
          </Link>
          {isAdmin && (
            <Link to="/admin" className="km-btn km-btn-soft">
              Khu Admin →
            </Link>
          )}
        </div>
      </div>

      <div className="km-stat-grid">
        <article className="km-stat-card">
          <div className="km-stat-head">
            <span className="km-stat-label">Đơn hàng</span>
            <span className="km-stat-icon km-stat-icon--primary" aria-hidden="true">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="M9 5H7a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2" />
                <rect x="9" y="3" width="6" height="4" rx="1" />
              </svg>
            </span>
          </div>
          <strong style={{ fontSize: 'var(--text-xl)', color: 'var(--color-text)' }}>
            Quản lý đơn hàng
          </strong>
          <span className="km-stat-sub">
            Xác nhận đơn mới, sửa số lượng (Mới/Đã xác nhận), xác nhận thanh toán, giao hàng hoặc hủy đơn.
          </span>
          <div style={{ marginTop: 'auto', paddingTop: '6px' }}>
            <Link to="/staff/orders" className="km-btn km-btn-primary km-btn-sm">
              Mở đơn hàng →
            </Link>
          </div>
        </article>

        <article className="km-stat-card">
          <div className="km-stat-head">
            <span className="km-stat-label">Kho sản phẩm</span>
            <span className="km-stat-icon km-stat-icon--success" aria-hidden="true">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z" />
                <path d="m3.3 7 8.7 5 8.7-5M12 22V12" />
              </svg>
            </span>
          </div>
          <strong style={{ fontSize: 'var(--text-xl)', color: 'var(--color-text)' }}>
            Quản lý sản phẩm
          </strong>
          <span className="km-stat-sub">
            {isAdmin
              ? 'Thêm, chỉnh sửa thông tin, tồn kho và ẩn/hiện sản phẩm (quyền Quản trị viên).'
              : 'Thêm, chỉnh sửa thông tin và cập nhật số lượng tồn kho sản phẩm.'}
          </span>
          <div style={{ marginTop: 'auto', paddingTop: '6px' }}>
            <Link to="/staff/products" className="km-btn km-btn-primary km-btn-sm">
              Mở sản phẩm →
            </Link>
          </div>
        </article>

        <article className="km-stat-card">
          <div className="km-stat-head">
            <span className="km-stat-label">Dịch vụ Custom</span>
            <span className="km-stat-icon km-stat-icon--warning" aria-hidden="true">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76Z" />
              </svg>
            </span>
          </div>
          <strong style={{ fontSize: 'var(--text-xl)', color: 'var(--color-text)' }}>
            Yêu cầu Custom phím
          </strong>
          <span className="km-stat-sub">
            Tiếp nhận cấu hình khách gửi, lập báo giá, từ chối hoặc cập nhật tiến độ lắp ráp.
          </span>
          <div style={{ marginTop: 'auto', paddingTop: '6px' }}>
            <Link to="/staff/custom-requests" className="km-btn km-btn-primary km-btn-sm">
              Mở Custom phím →
            </Link>
          </div>
        </article>
      </div>

      <section aria-labelledby="staff-quick-actions" style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
        <div className="km-panel-header">
          <h2 id="staff-quick-actions" className="km-panel-title">
            Lối tắt nghiệp vụ nhanh
          </h2>
          <span className="km-panel-meta">Điều hướng tác vụ ưu tiên</span>
        </div>

        <div className="km-quick-row">
          <Link to="/staff/orders?status=NEW" className="km-quick-card">
            <span className="km-stat-icon km-stat-icon--warning" aria-hidden="true">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <circle cx="12" cy="12" r="9" />
                <path d="M12 7v5l3 2" strokeLinecap="round" />
              </svg>
            </span>
            <div>
              <strong className="km-quick-title">Đơn chờ xử lý</strong>
              <span className="km-quick-desc">/staff/orders?status=NEW</span>
            </div>
          </Link>

          <Link to="/staff/products/new" className="km-quick-card">
            <span className="km-stat-icon km-stat-icon--neutral" aria-hidden="true">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <rect x="3" y="3" width="18" height="18" rx="3" />
                <path d="M12 8v8M8 12h8" strokeLinecap="round" />
              </svg>
            </span>
            <div>
              <strong className="km-quick-title">Thêm sản phẩm mới</strong>
              <span className="km-quick-desc">/staff/products/new</span>
            </div>
          </Link>

          <Link to="/staff/custom-requests" className="km-quick-card">
            <span className="km-stat-icon km-stat-icon--primary" aria-hidden="true">
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                <path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76Z" />
              </svg>
            </span>
            <div>
              <strong className="km-quick-title">Duyệt yêu cầu Custom</strong>
              <span className="km-quick-desc">/staff/custom-requests</span>
            </div>
          </Link>

          {isAdmin && (
            <Link to="/admin" className="km-quick-card">
              <span className="km-stat-icon km-stat-icon--success" aria-hidden="true">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <rect x="3" y="3" width="7" height="9" rx="1.5" />
                  <rect x="14" y="3" width="7" height="5" rx="1.5" />
                  <rect x="14" y="12" width="7" height="9" rx="1.5" />
                  <rect x="3" y="16" width="7" height="5" rx="1.5" />
                </svg>
              </span>
              <div>
                <strong className="km-quick-title">Tổng quan quản trị</strong>
                <span className="km-quick-desc">/admin</span>
              </div>
            </Link>
          )}
        </div>
      </section>
    </>
  );
}

export default StaffDashboardPage;
