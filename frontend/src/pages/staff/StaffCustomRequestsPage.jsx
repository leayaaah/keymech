import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import customRequestApi from '../../api/customRequestApi';
import Loading from '../../components/Loading';
import EmptyState from '../../components/EmptyState';
import ErrorState from '../../components/ErrorState';
import PageNavigation from '../../components/PageNavigation';
import formatVND from '../../utils/formatVND';
import { formatDate } from '../../utils/formatDate';
import { customStatusLabels } from '../../utils/orderLabels';
import { getFeatureErrorMessage } from '../../utils/apiError';
import '../../styles/auth.css';
import '../../styles/portal.css';

function customBadgeClass(status) {
  if (status === 'COMPLETED' || status === 'ACCEPTED') return 'km-badge km-badge--success';
  if (status === 'CANCELLED' || status === 'REJECTED') return 'km-badge km-badge--danger';
  if (status === 'QUOTED' || status === 'IN_PROGRESS') return 'km-badge km-badge--info';
  return 'km-badge km-badge--warning';
}

/**
 * Trang Danh sách yêu cầu Custom cho Staff/Admin (Figma frame 3:107).
 */
export function StaffCustomRequestsPage() {
  const [statusFilter, setStatusFilter] = useState('');
  const [requests, setRequests] = useState([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let active = true;
    customRequestApi
      .listForStaff({ status: statusFilter || undefined, page })
      .then((res) => {
        if (active) {
          const items = res?.content ?? [];
          setRequests(items);
          setTotalPages(res?.totalPages ?? 0);
          setTotalElements(res?.totalElements ?? items.length);
          setError('');
        }
      })
      .catch((err) => {
        if (active) {
          setError(getFeatureErrorMessage(err, 'Không thể tải danh sách yêu cầu Custom.'));
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [statusFilter, page, reloadKey]);

  const selectStatus = (value) => {
    if (value === statusFilter) return;
    setLoading(true);
    setPage(0);
    setStatusFilter(value);
  };

  const pendingCount = requests.filter((r) => r.status === 'PENDING').length;
  const quotedCount = requests.filter((r) => r.status === 'QUOTED').length;
  const inProgressCount = requests.filter((r) => r.status === 'IN_PROGRESS').length;
  const scopeLabel = totalPages > 1 ? 'Trên trang hiện tại' : `Tổng danh sách: ${totalElements}`;

  return (
    <>
      <div className="km-portal-top">
        <div>
          <h1 className="km-portal-title">Yêu cầu Custom phím</h1>
          <p className="km-portal-subtitle">
            Tiếp nhận cấu hình khách gửi, lập báo giá, từ chối hoặc cập nhật tiến độ lắp ráp.
          </p>
        </div>
      </div>

      {!loading && !error && (
        <div className="km-stat-grid">
          <article className="km-stat-card">
            <div className="km-stat-head">
              <span className="km-stat-label">Chờ tiếp nhận</span>
              <span className="km-stat-icon km-stat-icon--warning" aria-hidden="true">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <circle cx="12" cy="12" r="9" />
                  <path d="M12 7v5l3 2" strokeLinecap="round" />
                </svg>
              </span>
            </div>
            <strong className="km-stat-value km-tabular">{pendingCount}</strong>
            <span className="km-stat-sub">{scopeLabel}</span>
          </article>

          <article className="km-stat-card">
            <div className="km-stat-head">
              <span className="km-stat-label">Đã báo giá</span>
              <span className="km-stat-icon km-stat-icon--primary" aria-hidden="true">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M12 2v20M17 5H9.5a3.5 3.5 0 0 0 0 7h5a3.5 3.5 0 0 1 0 7H6" strokeLinecap="round" />
                </svg>
              </span>
            </div>
            <strong className="km-stat-value km-tabular">{quotedCount}</strong>
            <span className="km-stat-sub">{totalPages > 1 ? 'Trên trang hiện tại' : 'Đang chờ khách phản hồi'}</span>
          </article>

          <article className="km-stat-card">
            <div className="km-stat-head">
              <span className="km-stat-label">Đang lắp ráp</span>
              <span className="km-stat-icon km-stat-icon--success" aria-hidden="true">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76Z" />
                </svg>
              </span>
            </div>
            <strong className="km-stat-value km-tabular">{inProgressCount}</strong>
            <span className="km-stat-sub">{scopeLabel}</span>
          </article>
        </div>
      )}

      <div className="km-filter-bar" style={{ justifyContent: 'space-between', alignItems: 'center' }}>
        <div className="km-filter-pills" role="group" aria-label="Lọc theo trạng thái yêu cầu Custom">
          <button
            type="button"
            className={`km-pill-btn ${statusFilter === '' ? 'active' : ''}`}
            onClick={() => selectStatus('')}
          >
            Tất cả
          </button>
          {Object.entries(customStatusLabels).map(([code, label]) => (
            <button
              key={code}
              type="button"
              className={`km-pill-btn ${statusFilter === code ? 'active' : ''}`}
              onClick={() => selectStatus(code)}
            >
              {label}
            </button>
          ))}
        </div>
        <span className="km-panel-meta">
          {loading ? 'Đang tải...' : `Hiển thị ${requests.length} yêu cầu`}
        </span>
      </div>

      {loading ? (
        <Loading message="Đang tải yêu cầu Custom..." />
      ) : error ? (
        <ErrorState
          title="Lỗi tải yêu cầu Custom"
          message={error}
          onRetry={() => {
            setLoading(true);
            setError('');
            setReloadKey((k) => k + 1);
          }}
        />
      ) : requests.length === 0 ? (
        <EmptyState title="Không có yêu cầu Custom nào" />
      ) : (
        <div className="km-table-wrap">
          <table className="km-table" role="table">
            <thead role="rowgroup">
              <tr role="row">
                <th scope="col" role="columnheader">Mã yêu cầu</th>
                <th scope="col" role="columnheader">Khách hàng</th>
                <th scope="col" role="columnheader">Cấu hình</th>
                <th scope="col" role="columnheader">Báo giá / Ngân sách</th>
                <th scope="col" role="columnheader">Ngày gửi</th>
                <th scope="col" role="columnheader">Trạng thái</th>
                <th scope="col" role="columnheader">Thao tác</th>
              </tr>
            </thead>
            <tbody role="rowgroup">
              {requests.map((req) => (
                <tr role="row" key={req.id}>
                  <td role="cell" data-label="Mã yêu cầu">
                    <strong>{req.requestCode || `CUS-${req.id}`}</strong>
                  </td>
                  <td role="cell" data-label="Khách hàng">
                    #{req.customerId}
                  </td>
                  <td role="cell" data-label="Cấu hình">
                    <div className="km-spec-tags">
                      {req.layout && <span className="km-spec-tag">{req.layout}</span>}
                      {[req.switchType, req.switchName].filter(Boolean).length > 0 && (
                        <span className="km-spec-tag">
                          {[req.switchType, req.switchName].filter(Boolean).join(' • ')}
                        </span>
                      )}
                      {req.hotSwap && <span className="km-spec-tag">Hot-swap</span>}
                    </div>
                  </td>
                  <td role="cell" data-label="Báo giá / Ngân sách">
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '2px' }} className="km-tabular">
                      {req.quotedPrice != null && (
                        <strong style={{ color: 'var(--color-primary-deep)' }}>
                          Báo giá: {formatVND(req.quotedPrice)}
                        </strong>
                      )}
                      {req.budget != null && (
                        <span className="km-field-hint">
                          Ngân sách: {formatVND(req.budget)}
                        </span>
                      )}
                      {req.quotedPrice == null && req.budget == null && '—'}
                    </div>
                  </td>
                  <td role="cell" data-label="Ngày gửi">{formatDate(req.createdAt)}</td>
                  <td role="cell" data-label="Trạng thái">
                    <span className={customBadgeClass(req.status)}>
                      <span className="km-badge-dot" aria-hidden="true" />
                      {customStatusLabels[req.status] || req.status}
                    </span>
                  </td>
                  <td role="cell" data-label="Thao tác">
                    <Link to={`/staff/custom-requests/${req.id}`} className="km-btn km-btn-soft km-btn-sm">
                      Xử lý
                    </Link>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {!loading && !error && (
        <PageNavigation page={page} totalPages={totalPages} label="Phân trang yêu cầu Custom"
          onChange={(next) => {
            setLoading(true);
            setPage(next);
          }}
        />
      )}
    </>
  );
}

export default StaffCustomRequestsPage;
