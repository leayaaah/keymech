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
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    let active = true;
    customRequestApi
      .listForStaff({ status: statusFilter || undefined, page })
      .then((res) => {
        if (active) {
          setRequests(res?.content ?? []);
          setTotalPages(res?.totalPages ?? 0);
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
                    {[req.layout, req.switchType, req.switchName].filter(Boolean).join(' • ')}
                  </td>
                  <td role="cell" data-label="Báo giá / Ngân sách">
                    {req.quotedPrice
                      ? formatVND(req.quotedPrice)
                      : req.budget
                        ? `NS: ${formatVND(req.budget)}`
                        : '—'}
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
