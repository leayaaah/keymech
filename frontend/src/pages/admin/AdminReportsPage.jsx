import { useEffect, useState } from 'react';
import adminCategoryApi from '../../api/adminCategoryApi';
import Loading from '../../components/Loading';
import ErrorState from '../../components/ErrorState';
import { getFeatureErrorMessage } from '../../utils/apiError';
import formatVND from '../../utils/formatVND';
import { customStatusLabels } from '../../utils/orderLabels';
import '../../styles/portal.css';
import '../../styles/admin-reports.css';
import AdminRevenueCharts from './AdminRevenueCharts';

const CUSTOM_TONE = {
  PENDING: 'warning',
  QUOTED: 'primary',
  ACCEPTED: 'primary',
  IN_PROGRESS: 'warning',
  COMPLETED: 'success',
  REJECTED: 'danger',
  CANCELLED: 'neutral',
};

/**
 * Trang Báo cáo doanh thu & Thống kê kinh doanh dành cho Quản trị viên.
 * Sử dụng dữ liệu tổng hợp thật từ GET /api/admin/dashboard.
 */
export function AdminReportsPage() {
  const [stats, setStats] = useState(null);
  const [period, setPeriod] = useState('month'); // 'month' | 'today'
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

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
          setError(getFeatureErrorMessage(err, 'Không thể tải dữ liệu báo cáo.'));
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [reloadKey]);

  const isToday = period === 'today';
  const revenue = stats ? (isToday ? stats.revenueToday : stats.revenueThisMonth) : 0;
  const orderCount = stats ? (isToday ? stats.ordersToday : stats.ordersThisMonth) : 0;
  const newUsers = stats ? (isToday ? stats.newUsersToday : stats.newUsersThisMonth) : 0;
  const avgOrder = orderCount > 0 ? Math.round(Number(revenue || 0) / orderCount) : 0;

  const customCounts = stats?.customRequestsByStatus || {};
  const maxCustom = Math.max(1, ...Object.values(customCounts).map((v) => v || 0));
  const totalCustom = Object.values(customCounts).reduce((sum, v) => sum + (v || 0), 0);

  function reloadReports() {
    setLoading(true);
    setError('');
    setReloadKey((key) => key + 1);
  }

  return (
    <div className="km-admin-reports">
      <div className="km-portal-top km-admin-reports__header">
        <div>
          <div className="km-portal-breadcrumb" aria-label="Breadcrumb">
            <span>Quản trị hệ thống</span>
            <span aria-hidden="true">›</span>
            <strong className="km-admin-reports__crumb-current">Báo cáo doanh thu</strong>
          </div>
          <h1 className="km-portal-title">Báo cáo &amp; Thống kê doanh thu</h1>
          <p className="km-portal-subtitle">
            Tổng hợp doanh thu đơn hàng đã thanh toán (PAID), số đơn phát sinh và yêu cầu Custom.
          </p>
        </div>

        <div className="km-admin-reports__actions">
          <div className="km-filter-pills" role="group" aria-label="Chọn khung thời gian báo cáo">
            <button
              type="button"
              className={`km-pill-btn ${isToday ? 'active' : ''}`}
              aria-pressed={isToday}
              onClick={() => setPeriod('today')}
            >
              Hôm nay
            </button>
            <button
              type="button"
              className={`km-pill-btn ${!isToday ? 'active' : ''}`}
              aria-pressed={!isToday}
              onClick={() => setPeriod('month')}
            >
              Tháng này
            </button>
          </div>
          <button
            type="button"
            className="km-btn km-btn-ghost km-admin-reports__refresh"
            disabled={loading}
            onClick={reloadReports}
          >
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M20 7v5h-5M4 17v-5h5" />
              <path d="M6 8a7 7 0 0 1 11-2l3 4M4 14l3 4a7 7 0 0 0 11-2" />
            </svg>
            Làm mới
          </button>
        </div>
      </div>

      {loading && <Loading message="Đang tổng hợp số liệu báo cáo..." />}

      {!loading && error && (
        <ErrorState
          title="Chưa thể tải dữ liệu báo cáo"
          message={error}
          onRetry={reloadReports}
        />
      )}

      {!loading && !error && stats && (
        <>
          <div className="km-stat-grid">
            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">
                  {isToday ? 'Doanh thu hôm nay' : 'Doanh thu tháng này'}
                </span>
                <span className="km-stat-icon km-stat-icon--primary" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M12 2v20M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6" strokeLinecap="round" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">{formatVND(revenue)}</strong>
              <span className="km-stat-sub">Chỉ tính các đơn đã xác nhận thanh toán (PAID)</span>
            </article>

            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">
                  {isToday ? 'Số đơn hôm nay' : 'Số đơn tháng này'}
                </span>
                <span className="km-stat-icon km-stat-icon--success" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M6 2 3 6v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V6l-3-4Z" />
                    <path d="M3 6h18" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">{orderCount}</strong>
              <span className="km-stat-sub">Lũy kế toàn hệ thống: {stats.totalOrders} đơn</span>
            </article>

            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">Giá trị đơn trung bình</span>
                <span className="km-stat-icon km-stat-icon--warning" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M3 3v18h18" strokeLinecap="round" />
                    <path d="M7 14l4-4 4 3 5-6" strokeLinecap="round" strokeLinejoin="round" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">{formatVND(avgOrder)}</strong>
              <span className="km-stat-sub">Doanh thu chia trên tổng đơn kỳ đang chọn</span>
            </article>

            <article className="km-stat-card">
              <div className="km-stat-head">
                <span className="km-stat-label">
                  {isToday ? 'Khách đăng ký hôm nay' : 'Khách đăng ký tháng này'}
                </span>
                <span className="km-stat-icon km-admin-reports__user-icon" aria-hidden="true">
                  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2" />
                    <circle cx="9" cy="7" r="4" />
                    <path d="M20 8v6m-3-3h6" strokeLinecap="round" />
                  </svg>
                </span>
              </div>
              <strong className="km-stat-value">+{newUsers}</strong>
              <span className="km-stat-sub">Tổng tài khoản hệ thống: {stats.totalUsers}</span>
            </article>
          </div>

          <AdminRevenueCharts key={`${period}-${reloadKey}`} period={isToday ? 'TODAY' : 'MONTH'} />

          <div className="km-dashboard-split">
            <section className="km-panel" aria-labelledby="report-custom-chart">
              <div className="km-panel-header">
                <h2 id="report-custom-chart" className="km-panel-title">
                  Biểu đồ yêu cầu Custom theo trạng thái
                </h2>
                <span className="km-panel-meta">Tổng: {totalCustom} yêu cầu</span>
              </div>

              {totalCustom === 0 && (
                <p className="km-panel-meta km-admin-reports__empty">Chưa có yêu cầu Custom.</p>
              )}
              <div className="km-progress-list">
                {Object.entries(customStatusLabels).map(([status, label]) => {
                  const val = customCounts[status] || 0;
                  const barWidth = Math.round((val / maxCustom) * 100);
                  const pct = totalCustom > 0 ? Math.round((val / totalCustom) * 100) : 0;
                  const tone = CUSTOM_TONE[status] || 'neutral';
                  return (
                    <div className="km-progress-row" key={status}>
                      <div className="km-progress-top">
                        <span className="km-progress-label">{label}</span>
                        <span className="km-progress-count">
                          {val} yêu cầu ({pct}%)
                        </span>
                      </div>
                      <div
                        className="km-progress-track"
                        role="progressbar"
                        aria-valuenow={pct}
                        aria-valuemin={0}
                        aria-valuemax={100}
                      >
                        <div className={`km-progress-fill km-progress-fill--${tone}`} style={{ width: `${barWidth}%` }} />
                      </div>
                    </div>
                  );
                })}
              </div>
            </section>

            <section className="km-panel" aria-labelledby="report-summary-table">
              <div className="km-panel-header">
                <h2 id="report-summary-table" className="km-panel-title">
                  So sánh Hôm nay &amp; Tháng này
                </h2>
                <span className="km-panel-meta">Số liệu máy chủ</span>
              </div>

              <div className="km-table-wrap">
                <table className="km-table">
                  <thead>
                    <tr>
                      <th scope="col">Chỉ số</th>
                      <th scope="col">Hôm nay</th>
                      <th scope="col">Tháng này</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr>
                      <th scope="row">Đơn hàng phát sinh</th>
                      <td><strong>{stats.ordersToday}</strong></td>
                      <td><strong>{stats.ordersThisMonth}</strong></td>
                    </tr>
                    <tr>
                      <th scope="row">Doanh thu (PAID)</th>
                      <td><strong>{formatVND(stats.revenueToday)}</strong></td>
                      <td><strong>{formatVND(stats.revenueThisMonth)}</strong></td>
                    </tr>
                    <tr>
                      <th scope="row">Người dùng mới</th>
                      <td><strong>+{stats.newUsersToday}</strong></td>
                      <td><strong>+{stats.newUsersThisMonth}</strong></td>
                    </tr>
                  </tbody>
                </table>
              </div>

              <div className="km-admin-reports__summary-footer" aria-label="Tổng quan vận hành toàn hệ thống">
                <div className="km-admin-reports__summary-item">
                  <span>Đơn đang chờ xử lý</span>
                  <span className={stats.pendingOrders > 0 ? 'km-badge km-badge--warning' : 'km-badge km-badge--success'}>
                    <span className="km-badge-dot" aria-hidden="true" />
                    {stats.pendingOrders} đơn (NEW)
                  </span>
                </div>
                <div className="km-admin-reports__summary-item">
                  <span>Tổng đơn toàn hệ thống</span>
                  <strong>{stats.totalOrders} đơn</strong>
                </div>
                <div className="km-admin-reports__summary-item">
                  <span>Tổng tài khoản</span>
                  <strong>{stats.totalUsers} tài khoản</strong>
                </div>
              </div>
            </section>
          </div>
        </>
      )}
    </div>
  );
}

export default AdminReportsPage;
