import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';
import '../styles/portal.css';

/**
 * Layout khu vực Quản trị viên (Admin).
 * Không có icon giỏ hàng và Chatbot.
 */
export function AdminLayout() {
  const { user, logout } = useAuth();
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
            <Link to="/admin" className="km-brand" style={{ fontSize: '18px' }}>
              <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                <rect x="2" y="5" width="20" height="14" rx="2" />
                <path d="M6 9h.01M10 9h.01M14 9h.01M18 9h.01M9 15h6" strokeLinecap="round" />
              </svg>
              <span>KeyMech</span>
              <span className="km-brand-badge">ADMIN</span>
            </Link>

            <nav className="km-portal-nav" aria-label="Điều hướng quản trị">
              <NavLink to="/admin" end className={({ isActive }) => `km-portal-nav-link ${isActive ? 'active' : ''}`}>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <rect x="3" y="3" width="7" height="9" rx="1.5" />
                  <rect x="14" y="3" width="7" height="5" rx="1.5" />
                  <rect x="14" y="12" width="7" height="9" rx="1.5" />
                  <rect x="3" y="16" width="7" height="5" rx="1.5" />
                </svg>
                <span>Tổng quan</span>
              </NavLink>
              <NavLink to="/admin/staff" className={({ isActive }) => `km-portal-nav-link ${isActive ? 'active' : ''}`}>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
                  <circle cx="9" cy="7" r="4" />
                  <path d="M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75" />
                </svg>
                <span>Người dùng</span>
              </NavLink>
              <NavLink to="/admin/categories" className={({ isActive }) => `km-portal-nav-link ${isActive ? 'active' : ''}`}>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <path d="M4 6h16M4 12h16M4 18h10" strokeLinecap="round" />
                </svg>
                <span>Danh mục</span>
              </NavLink>
              <NavLink to="/admin/reports" className={({ isActive }) => `km-portal-nav-link ${isActive ? 'active' : ''}`}>
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <path d="M3 3v18h18" strokeLinecap="round" />
                  <path d="M7 14l4-4 4 3 5-6" strokeLinecap="round" strokeLinejoin="round" />
                </svg>
                <span>Báo cáo</span>
              </NavLink>
              <NavLink to="/staff/products" className="km-portal-nav-link">
                <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                  <path d="M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z" />
                  <path d="m3.3 7 8.7 5 8.7-5M12 22V12" />
                </svg>
                <span>Sản phẩm</span>
              </NavLink>
              <NavLink to="/staff" className="km-portal-nav-link">
                <span>Khu Staff →</span>
              </NavLink>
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

export default AdminLayout;
