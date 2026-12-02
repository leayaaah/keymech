import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import adminCategoryApi from '../../api/adminCategoryApi';
import chatApi from '../../api/chatApi';
import Loading from '../../components/Loading';
import ErrorState from '../../components/ErrorState';
import { getFeatureErrorMessage } from '../../utils/apiError';
import formatVND from '../../utils/formatVND';
import { customStatusLabels } from '../../utils/orderLabels';
import '../../styles/portal.css';

const CUSTOM_BAR_TONE = {
  PENDING: 'warning',
  QUOTED: 'primary',
  ACCEPTED: 'primary',
  IN_PROGRESS: 'warning',
  COMPLETED: 'success',
  REJECTED: 'danger',
  CANCELLED: 'neutral',
};

/**
 * Trang Dashboard quản trị viên (căn chỉnh theo thiết kế Stitch).
 */
export function AdminDashboardPage() {
  const [stats, setStats] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [reindexing, setReindexing] = useState(false);
  const [reindexMessage, setReindexMessage] = useState('');

  useEffect(() => {
    let active = true;
    adminCategoryApi
      .getDashboard()
      .then((data) => {
        if (active) {
          setStats(data);
          setError('');
        }
      })
      .catch((err) => {
        if (active) {
          setError(getFeatureErrorMessage(err, 'Không thể tải thống kê tổng quan.'));
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [reloadKey]);

  async function handleReindex() {
    setReindexing(true);
    setReindexMessage('');

    try {
      const { indexedDocuments } = await chatApi.reindex();
      setReindexMessage(`Đã lập chỉ mục ${indexedDocuments} tài liệu.`);
    } catch (err) {
      setReindexMessage(getFeatureErrorMessage(err, 'Không thể cập nhật chỉ mục chatbot.'));
    } finally {
      setReindexing(false);
    }
  }

  const totalCustom = stats
    ? Object.values(stats.customRequestsByStatus || {}).reduce((sum, n) => sum + (n || 0), 0)
    : 0;

  return (
    <>
      <div className="km-portal-top">
        <div>
          <div className="km-portal-breadcrumb" aria-label="Breadcrumb">
            <span>Quản trị hệ thống</span>
            <span aria-hidden="true">›</span>
            <strong style={{ color: 'var(--color-primary-deep)' }}>Tổng quan quản trị</strong>
          </div>
          <h1 className="km-portal-title">Tổng quan quản trị</h1>
          <p className="km-portal-subtitle">
            Theo dõi doanh thu, tình trạng đơn hàng, yêu cầu Custom và điều hướng nhanh các khu vực quản lý.
          </p>
        </div>
        <Link to="/admin/reports" className="km-btn km-btn-soft">
          Xem báo cáo chi tiết →
        </Link>
      </div>

      {loading && <Loading message="Đang tải thống kê tổng quan..." />}

      {!loading && error && (
        <ErrorState
          title="Chưa thể tải thống kê tổng quan"
          message={error}
          onRetry={() => {
            setLoading(true);
            setError('');
            setReloadKey((k) => k + 1);
          }}
        />
      )}

      {!loading && !error && stats && (
        <>
          {/* Hàng 1: 5 thẻ KPI trọng tâm */}
          <div className="km-stat-grid">
            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">Doanh thu tháng này</span>
                <span className="km-stat-icon km-stat-icon--primary" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M12 2v20M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6" strokeLinecap="round" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">{formatVND(stats.revenueThisMonth)}</strong>
              <span className="km-stat-sub">Hôm nay: {formatVND(stats.revenueToday)}</span>
            </article>

            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">Tổng đơn hàng</span>
                <span className="km-stat-icon km-stat-icon--success" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4Z" />
                    <path d="M3 6h18M16 10a4 4 0 0 1-8 0" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">{stats.totalOrders}</strong>
              <span className="km-stat-sub">
                Tháng này: {stats.ordersThisMonth} · Hôm nay: {stats.ordersToday}
              </span>
            </article>

            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">Đơn chờ xử lý</span>
                <span
                  className={`km-stat-icon ${stats.pendingOrders > 0 ? 'km-stat-icon--danger' : 'km-stat-icon--neutral'}`}
                  aria-hidden="true"
                >
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <circle cx="12" cy="12" r="10" />
                    <path d="M12 6v6l4 2" strokeLinecap="round" />
                  </svg>
                </span>
              </div>
              <strong
                className="km-stat-value"
                style={stats.pendingOrders > 0 ? { color: 'var(--color-danger)' } : undefined}
              >
                {stats.pendingOrders}
              </strong>
              <span className="km-stat-sub">
                {stats.pendingOrders > 0 ? 'Cần nhân viên xác nhận sớm' : 'Không có đơn tồn đọng'}
              </span>
            </article>

            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">Người dùng</span>
                <span className="km-stat-icon km-stat-icon--primary" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
                    <circle cx="9" cy="7" r="4" />
                    <path d="M22 21v-2a4 4 0 0 0-3-3.87M16 3.13a4 4 0 0 1 0 7.75" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">{stats.totalUsers}</strong>
              <span className="km-stat-sub">
                Mới tháng này: +{stats.newUsersThisMonth} (Hôm nay: +{stats.newUsersToday})
              </span>
            </article>

            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">Sản phẩm</span>
                <span className="km-stat-icon km-stat-icon--neutral" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <rect x="2" y="6" width="20" height="12" rx="2" />
                    <path d="M6 10h.01M10 10h.01M14 10h.01M18 10h.01M8 14h8" strokeLinecap="round" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">{stats.totalProducts}</strong>
              <span className="km-stat-sub">Đang quản lý trong cửa hàng</span>
            </article>
          </div>

          {/* Hàng 2: Lối tắt quản lý nhanh (hàng ngang 5 ô theo bố cục Stitch) */}
          <section aria-labelledby="quick-actions" style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
            <div className="km-panel-header">
              <h2 id="quick-actions" className="km-panel-title">
                Lối tắt quản lý nhanh
              </h2>
              <span className="km-panel-meta">Điều hướng thao tác tác vụ ưu tiên</span>
            </div>

            <div className="km-quick-row">
              <Link to="/staff/products/new" className="km-quick-card">
                <span className="km-stat-icon km-stat-icon--neutral" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <rect x="3" y="3" width="18" height="18" rx="3" />
                    <path d="M12 8v8M8 12h8" strokeLinecap="round" />
                  </svg>
                </span>
                <div>
                  <strong className="km-quick-title">Thêm sản phẩm</strong>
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
                  <strong className="km-quick-title">Duyệt custom phím</strong>
                  <span className="km-quick-desc">/staff/custom-requests</span>
                </div>
              </Link>

              <Link to="/admin/staff" className="km-quick-card">
                <span className="km-stat-icon km-stat-icon--primary" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
                    <circle cx="9" cy="7" r="4" />
                    <path d="M19 8v6M22 11h-6" strokeLinecap="round" />
                  </svg>
                </span>
                <div>
                  <strong className="km-quick-title">Tài khoản nhân viên</strong>
                  <span className="km-quick-desc">/admin/staff</span>
                </div>
              </Link>

              <Link to="/admin/categories" className="km-quick-card">
                <span className="km-stat-icon km-stat-icon--success" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M4 6h16M4 12h16M4 18h10" strokeLinecap="round" />
                  </svg>
                </span>
                <div>
                  <strong className="km-quick-title">Cập nhật danh mục</strong>
                  <span className="km-quick-desc">/admin/categories</span>
                </div>
              </Link>

              <Link to="/staff/orders" className="km-quick-card">
                <span className="km-stat-icon km-stat-icon--warning" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M9 5H7a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2" />
                    <rect x="9" y="3" width="6" height="4" rx="1" />
                  </svg>
                </span>
                <div>
                  <strong className="km-quick-title">Đơn hàng tồn đọng</strong>
                  <span className="km-quick-desc">/staff/orders ({stats.pendingOrders} chờ xử lý)</span>
                </div>
              </Link>
            </div>
          </section>
        </>
      )}

      <section className="km-panel" aria-labelledby="chatbot-maintenance">
        <div className="km-panel-header">
          <div>
            <h2 id="chatbot-maintenance" className="km-panel-title">Bảo trì chatbot</h2>
            <p className="km-panel-meta">Dùng sau khi nhập sản phẩm bằng SQL hoặc cập nhật tài liệu chatbot.</p>
            <div role="status">{reindexMessage}</div>
          </div>
          <button type="button" className="km-btn km-btn-soft" onClick={handleReindex} disabled={reindexing}>
            {reindexing ? 'Đang cập nhật…' : 'Cập nhật chỉ mục chatbot'}
          </button>
        </div>
      </section>

      {!loading && !error && stats && (
        <>
          {/* Phân bố Custom & Tóm tắt số liệu Hôm nay / Tháng này */}
          <div className="km-dashboard-split">
            <section className="km-panel" aria-labelledby="custom-stats">
              <div className="km-panel-header">
                <h2 id="custom-stats" className="km-panel-title">
                  Yêu cầu Custom theo trạng thái
                </h2>
                <span className="km-panel-meta">Tổng: {totalCustom} yêu cầu</span>
              </div>

              <div className="km-progress-list">
                {Object.entries(customStatusLabels).map(([status, label]) => {
                  const count = stats.customRequestsByStatus?.[status] || 0;
                  const pct = totalCustom > 0 ? Math.round((count / totalCustom) * 100) : 0;
                  const tone = CUSTOM_BAR_TONE[status] || 'neutral';
                  return (
                    <div className="km-progress-row" key={status}>
                      <div className="km-progress-top">
                        <span className="km-progress-label">{label}</span>
                        <span className="km-progress-count">
                          {count} ({pct}%)
                        </span>
                      </div>
                      <div className="km-progress-track" role="progressbar" aria-valuenow={pct} aria-valuemin={0} aria-valuemax={100}>
                        <div className={`km-progress-fill km-progress-fill--${tone}`} style={{ width: `${pct}%` }} />
                      </div>
                    </div>
                  );
                })}
              </div>
            </section>

            <section className="km-panel" aria-labelledby="summary-period">
              <div className="km-panel-header">
                <h2 id="summary-period" className="km-panel-title">
                  Tóm tắt doanh thu &amp; tăng trưởng
                </h2>
                <Link to="/admin/reports" className="km-panel-meta" style={{ color: 'var(--color-primary)' }}>
                  Báo cáo chi tiết →
                </Link>
              </div>

              <div className="km-table-wrap" style={{ boxShadow: 'none' }}>
                <table className="km-table">
                  <thead>
                    <tr>
                      <th scope="col">Chỉ số vận hành</th>
                      <th scope="col">Hôm nay</th>
                      <th scope="col">Tháng này</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr>
                      <td>Số đơn hàng</td>
                      <td><strong>{stats.ordersToday}</strong></td>
                      <td><strong>{stats.ordersThisMonth}</strong></td>
                    </tr>
                    <tr>
                      <td>Doanh thu (PAID)</td>
                      <td><strong>{formatVND(stats.revenueToday)}</strong></td>
                      <td><strong>{formatVND(stats.revenueThisMonth)}</strong></td>
                    </tr>
                    <tr>
                      <td>Người dùng mới</td>
                      <td><strong>+{stats.newUsersToday}</strong></td>
                      <td><strong>+{stats.newUsersThisMonth}</strong></td>
                    </tr>
                    <tr>
                      <td>Đơn chờ xử lý</td>
                      <td colSpan={2}>
                        <span className={stats.pendingOrders > 0 ? 'km-badge km-badge--warning' : 'km-badge km-badge--success'}>
                          <span className="km-badge-dot" aria-hidden="true" />
                          {stats.pendingOrders} đơn đang chờ xác nhận
                        </span>
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </section>
          </div>
        </>
      )}
    </>
  );
}

export default AdminDashboardPage;
