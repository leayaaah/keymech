import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';
import '../styles/portal.css';

/**
 * Layout khu vực Nhân viên (Staff & Admin).
 * Không có icon giỏ hàng và Chatbot.
 */
export function StaffLayout() {
  const { user, isAdmin, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout();
    navigate('/login', { replace: true, state: null });
  };

  return (
    <div className="km-portal-shell">
      <header className="km-portal-header">
        <div className="km-portal-header-inner">
          <div className="km-portal-brand-group">
            <Link to="/staff" className="km-brand" style={{ fontSize: '18px' }}>
              <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                <rect x="2" y="5" width="20" height="14" rx="2" />
                <path d="M6 9h.01M10 9h.01M14 9h.01M18 9h.01M9 15h6" strokeLinecap="round" />
              </svg>
              <span>KeyMech</span>
              <span className="km-brand-badge">STAFF</span>
            </Link>

            <nav className="km-portal-nav" aria-label="Điều hướng nhân viên">
              <NavLink to="/staff" end className={({ isActive }) => `km-portal-nav-link ${isActive ? 'active' : ''}`}>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <rect x="3" y="3" width="7" height="9" rx="1.5" />
                  <rect x="14" y="3" width="7" height="5" rx="1.5" />
                  <rect x="14" y="12" width="7" height="9" rx="1.5" />
                  <rect x="3" y="16" width="7" height="5" rx="1.5" />
                </svg>
                <span>Tổng quan</span>
              </NavLink>
              <NavLink to="/staff/orders" className={({ isActive }) => `km-portal-nav-link ${isActive ? 'active' : ''}`}>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <path d="M9 5H7a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2" />
                  <rect x="9" y="3" width="6" height="4" rx="1" />
                </svg>
                <span>Đơn hàng</span>
              </NavLink>
              <NavLink to="/staff/products" className={({ isActive }) => `km-portal-nav-link ${isActive ? 'active' : ''}`}>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <path d="M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z" />
                  <path d="m3.3 7 8.7 5 8.7-5M12 22V12" />
                </svg>
                <span>Sản phẩm</span>
              </NavLink>
              <NavLink to="/staff/custom-requests" className={({ isActive }) => `km-portal-nav-link ${isActive ? 'active' : ''}`}>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76Z" />
                </svg>
                <span>Yêu cầu Custom</span>
              </NavLink>
              {isAdmin && (
                <NavLink to="/admin" className="km-portal-nav-link">
                  <span>Sang khu Admin →</span>
                </NavLink>
              )}
            </nav>
          </div>

          <div className="km-user-pill">
            <Link to="/" className="km-portal-store-btn">
              <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                <path d="M3 9l2-5h14l2 5M4 9v10a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1V9" />
              </svg>
              <span>Xem cửa hàng</span>
            </Link>
            <span className="km-user-name" style={{ fontSize: 'var(--text-sm)' }}>
              {user?.fullName || user?.email}
            </span>
            <button type="button" onClick={handleLogout} className="km-logout-btn">
              Đăng xuất
            </button>
          </div>
        </div>
      </header>

      <main className="km-portal-main">
        <Outlet />
      </main>
    </div>
  );
}

export default StaffLayout;
