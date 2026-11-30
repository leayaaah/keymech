import { useState } from 'react';
import { Link, NavLink, Outlet, matchPath, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../hooks/useAuth';
import '../styles/customer.css';
import '../styles/customer-stitch.css';

const NAV_ITEMS = [
  { to: '/customer/orders', label: 'Đơn hàng của tôi', icon: 'orders' },
  { to: '/customer/custom-requests', label: 'Custom phím', icon: 'custom' },
  { to: '/customer/profile', label: 'Hồ sơ cá nhân', icon: 'profile' },
  { to: '/customer/change-password', label: 'Đổi mật khẩu', icon: 'lock' },
];

function getInitials(nameOrEmail) {
  const raw = (nameOrEmail || 'KH').trim();
  const parts = raw.split(/\s+/).filter(Boolean);
  if (parts.length >= 2) {
    return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase();
  }
  return raw.slice(0, 2).toUpperCase();
}

function NavIcon({ type }) {
  if (type === 'orders') {
    return (
      <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
        <path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4Z" />
        <path d="M3 6h18M16 10a4 4 0 0 1-8 0" />
      </svg>
    );
  }
  if (type === 'custom') {
    return (
      <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
        <path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76Z" />
      </svg>
    );
  }
  if (type === 'profile') {
    return (
      <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
        <path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2" />
        <circle cx="12" cy="7" r="4" />
      </svg>
    );
  }
  return (
    <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
      <rect x="3" y="11" width="18" height="11" rx="2" />
      <path d="M7 11V7a5 5 0 0 1 10 0v4" />
    </svg>
  );
}

/**
 * Layout khu vực tài khoản Customer (căn chỉnh theo thiết kế Stitch).
 */
export function CustomerLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [menuOpen, setMenuOpen] = useState(false);

  const path = location.pathname.replace(/\/+$/, '');
  const orderFlow = matchPath('/customer/orders/:id', path)
    || matchPath('/customer/orders/:id/success', path);
  const accountOverview = ['/customer/profile', '/customer/change-password', '/customer/orders']
    .some((route) => matchPath(route, path));

  const currentSection =
    NAV_ITEMS.find((item) => location.pathname.startsWith(item.to))?.label || 'Tài khoản';

  const handleLogout = async () => {
    await logout();
    navigate('/', { replace: true, state: null });
  };

  if (orderFlow) {
    return (
      <div className="km-customer-stitch">
        <Outlet />
      </div>
    );
  }

  return (
    <div className={`km-account-wrap${accountOverview ? ' km-customer-stitch' : ''}`}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
        <nav className="km-breadcrumb" aria-label="Breadcrumb">
          <Link to="/">Trang chủ</Link>
          <span>/</span>
          <span>Tài khoản</span>
          <span>/</span>
          <span>{currentSection}</span>
        </nav>

        <button
          type="button"
          className="km-btn km-btn-soft km-account-mobile-toggle"
          aria-expanded={menuOpen}
          aria-controls="customer-account-sidebar"
          onClick={() => setMenuOpen((o) => !o)}
        >
          {menuOpen ? 'Đóng menu tài khoản' : 'Menu tài khoản'}
        </button>
      </div>

      <div className="km-account-grid">
        <aside id="customer-account-sidebar" className={`km-account-sidebar ${menuOpen ? '' : 'km-account-sidebar--collapsed'}`}>
          <div className="km-account-user-card">
            <span className="km-account-avatar" aria-hidden="true">
              {getInitials(user?.fullName || user?.email)}
            </span>
            <div style={{ minWidth: 0 }}>
              <h2 className="km-account-sidebar-title">{user?.fullName || 'Khách hàng'}</h2>
              <p className="km-account-sidebar-user">{user?.email || ''}</p>
            </div>
          </div>

          <nav className="km-account-nav" aria-label="Điều hướng tài khoản">
            {NAV_ITEMS.map((item) => (
              <NavLink
                key={item.to}
                to={item.to}
                onClick={() => setMenuOpen(false)}
                className={({ isActive }) => `km-account-nav-link ${isActive ? 'active' : ''}`}
              >
                <NavIcon type={item.icon} />
                <span>{item.label}</span>
              </NavLink>
            ))}
            <button type="button" className="km-account-logout" onClick={handleLogout}>
              <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
                <path d="M16 17l5-5-5-5M21 12H9" strokeLinecap="round" strokeLinejoin="round" />
              </svg>
              <span>Đăng xuất</span>
            </button>
          </nav>
        </aside>

        <section className="km-account-main">
          <Outlet />
        </section>
      </div>
    </div>
  );
}

export default CustomerLayout;
