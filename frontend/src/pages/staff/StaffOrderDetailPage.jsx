import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { staffOrderApi } from '../../api/staffOrderApi';
import ErrorState from '../../components/ErrorState';
import Loading from '../../components/Loading';
import ProductThumbnail from '../../components/ProductThumbnail';
import StatusStepper from '../../components/StatusStepper';
import { formatDateTime } from '../../utils/formatDate';
import formatVND from '../../utils/formatVND';
import {
  customStatusLabels,
  orderStatusLabels,
  paymentMethodLabels,
  paymentStatusLabels,
} from '../../utils/orderLabels';
import { toast } from '../../utils/toast';
import '../../styles/auth.css';
import '../../styles/customer.css';
import '../../styles/portal.css';
import './staffWorkspace.css';

const nextStatusMap = {
  NEW: 'CONFIRMED',
  CONFIRMED: 'SHIPPING',
  SHIPPING: 'COMPLETED',
};

function statusBadgeClass(status) {
  if (status === 'COMPLETED') return 'km-badge km-badge--success';
  if (status === 'CANCELLED') return 'km-badge km-badge--danger';
  if (status === 'SHIPPING' || status === 'CONFIRMED') return 'km-badge km-badge--info';
  return 'km-badge km-badge--warning';
}

/**
 * Trang Chi tiết đơn hàng Staff/Admin (Figma frames 3:104 & 3:109 modal hủy đơn).
 * - Chỉ sửa số lượng khi NEW hoặc CONFIRMED.
 * - Chỉ hủy khi UNPAID; nếu 409 PAYMENT_NOT_EDITABLE → hiện đúng thông báo quy định.
 */
export default function StaffOrderDetailPage() {
  const { id } = useParams();
  const { search } = useLocation();
  return (
    <div className="km-staff-workspace km-staff-order-detail">
      <nav className="km-portal-breadcrumb" aria-label="Breadcrumb">
        <Link to={{ pathname: '/staff/orders', search }}>Quản lý đơn hàng</Link>
        <span aria-hidden="true">›</span>
        <strong style={{ color: 'var(--color-primary-deep)' }}>Chi tiết đơn hàng</strong>
      </nav>
      <OrderDetail key={id} id={id} />
    </div>
  );
}

function OrderDetail({ id }) {
  const [order, setOrder] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [notice, setNotice] = useState(null);
  const [reload, setReload] = useState(0);
  const [busy, setBusy] = useState(false);
  const [cancelModalOpen, setCancelModalOpen] = useState(false);
  const [trackingCode, setTrackingCode] = useState('');
  const saving = useRef(false);

  useEffect(() => {
    let active = true;
    staffOrderApi
      .detail(id)
      .then((data) => {
        if (active) setOrder(data);
      })
      .catch((error) => {
        if (active) {
          setLoadError(error.response?.data?.message || 'Không thể tải chi tiết đơn hàng.');
        }
      });
    return () => {
      active = false;
    };
  }, [id, reload]);

  function refresh() {
    setOrder(null);
    setLoadError('');
    setReload((v) => v + 1);
  }

  async function update(operation) {
    if (saving.current) return;
    saving.current = true;
    setBusy(true);
    setNotice(null);
    try {
      const updated = await operation();
      setOrder(updated);
      setCancelModalOpen(false);
      toast.success('Đã cập nhật đơn hàng.');
    } catch (error) {
      const status = error.response?.status;
      const body = error.response?.data;
      const isPaidLock = status === 409 && body?.error === 'PAYMENT_NOT_EDITABLE' && order?.customRequestId == null;
      const msg = isPaidLock
        ? 'Đơn hàng đã thanh toán, không thể hủy hoặc sửa số lượng.'
        : body?.message || 'Không thể cập nhật đơn hàng.';
      setNotice({ error: true, message: msg });
      setCancelModalOpen(false);
      if (!status || status >= 500 || status === 409 || status === 404) {
        refresh();
      }
    } finally {
      saving.current = false;
      setBusy(false);
    }
  }

  function changeQuantity(event, item) {
    event.preventDefault();
    const quantity = Number(new FormData(event.currentTarget).get('quantity'));
    if (Number.isInteger(quantity) && quantity >= 1 && quantity !== item.quantity) {
      update(() => staffOrderApi.updateQuantity(id, item.id, quantity));
    }
  }

  if (loadError) {
    return <ErrorState title="Lỗi tải đơn hàng" message={loadError} onRetry={refresh} />;
  }
  if (!order) {
    return <Loading message="Đang tải chi tiết đơn hàng..." />;
  }

  const isCustom = order.customRequestId != null;
  const canEditItems = !isCustom &&
    (order.status === 'NEW' || order.status === 'CONFIRMED') &&
    order.paymentStatus === 'UNPAID';
  const canPay = order.status !== 'CANCELLED' && order.paymentStatus === 'UNPAID'
    && (!isCustom || order.status === 'SHIPPING');
  const next = nextStatusMap[order.status];
  const awaitsAssembly = isCustom && next === 'SHIPPING' && order.customStatus !== 'READY_TO_SHIP';
  const awaitsCod = isCustom && next === 'COMPLETED' && order.paymentStatus !== 'PAID';
  const canEnterTracking = isCustom && next === 'SHIPPING' && !awaitsAssembly;

  return (
    <>
      {notice && (
        <div role={notice.error ? 'alert' : 'status'} className={notice.error ? 'km-alert-error' : 'km-alert-success'}>
          {notice.message}
        </div>
      )}

      <header className="km-portal-top km-staff-order-heading">
        <div>
          <h1 className="km-portal-title">{isCustom ? 'Đơn Custom' : 'Đơn mua hàng'} {order.orderCode}</h1>
          <p className="km-portal-subtitle">Đặt lúc {formatDateTime(order.orderDate)}</p>
        </div>
        <div className="km-staff-actions">
          <span className={statusBadgeClass(order.status)}>
            <span className="km-badge-dot" aria-hidden="true" />
            {orderStatusLabels[order.status] || order.status}
          </span>
          <span className={order.paymentStatus === 'PAID' ? 'km-badge km-badge--success' : 'km-badge km-badge--neutral'}>
            <span className="km-badge-dot" aria-hidden="true" />
            {paymentStatusLabels[order.paymentStatus] || order.paymentStatus}
          </span>
        </div>
      </header>

      <StatusStepper type="order" status={order.status} linkedDelivery={isCustom} connected />

      {(next || canPay || canEditItems || isCustom) && (
        <section className="km-panel km-staff-section" aria-label="Thao tác đơn hàng">
          {isCustom && (
            <Link className="km-auth-link" to={`/staff/custom-requests/${order.customRequestId}`}>
              Xem tiến độ lắp ráp Custom
            </Link>
          )}
          {isCustom && order.customStatus && <p className="km-field-hint">{customStatusLabels[order.customStatus]}</p>}
          {awaitsAssembly && <p className="km-field-hint">Xác nhận hoàn tất lắp ráp trước khi giao.</p>}
          {awaitsCod && <p className="km-field-hint">Xác nhận đã thu COD trước khi đánh dấu đã giao.</p>}
          {canEnterTracking && (
            <div className="km-field">
              <label htmlFor="custom-tracking-code" className="km-label">Mã vận đơn (tùy chọn)</label>
              <input id="custom-tracking-code" className="km-input" maxLength={100} disabled={busy}
                value={trackingCode} onChange={(event) => setTrackingCode(event.target.value)} />
            </div>
          )}
          <div className="km-staff-actions">
            {next && (
              <button
                type="button"
                className="km-btn km-btn-primary"
                disabled={busy || awaitsAssembly || awaitsCod}
                onClick={() => update(() => staffOrderApi.updateStatus(
                  id, next, canEnterTracking ? trackingCode.trim() || undefined : undefined,
                ))}
              >
                {next === 'CONFIRMED'
                  ? 'Xác nhận đơn'
                  : next === 'SHIPPING'
                    ? 'Bắt đầu giao'
                    : isCustom ? 'Xác nhận đã giao' : 'Hoàn thành đơn'}
              </button>
            )}
            {canPay && (
              <button
                type="button"
                className="km-btn km-btn-soft"
                disabled={busy}
                onClick={() => update(() => staffOrderApi.markPaid(id))}
              >
                {isCustom ? 'Xác nhận đã thu COD' : 'Xác nhận đã thanh toán'}
              </button>
            )}
            {canEditItems && (
              <button
                type="button"
                className="km-btn km-btn-danger-soft"
                disabled={busy}
                onClick={() => setCancelModalOpen(true)}
              >
                Hủy đơn
              </button>
            )}
          </div>
        </section>
      )}

      <div className="km-staff-detail-grid">
        <div className="km-staff-column">
          <section className="km-panel km-staff-section">
            <h2 className="km-panel-title">Thông tin khách hàng</h2>
            <div>
              <strong>{order.customerName}</strong>
              <div className="km-field-hint">{order.customerEmail}</div>
            </div>
            <dl className="km-staff-facts">
              <div><dt>Người nhận</dt><dd>{order.receiverName}</dd></div>
              <div><dt>Số điện thoại</dt><dd>{order.receiverPhone}</dd></div>
              <div><dt>Địa chỉ giao nhận</dt><dd>{order.shippingAddress}</dd></div>
              {order.trackingCode && <div><dt>Mã vận đơn</dt><dd>{order.trackingCode}</dd></div>}
            </dl>
          </section>

          <section className="km-panel km-staff-section">
            <h2 className="km-panel-title">Thanh toán</h2>
            <dl className="km-staff-facts">
              <div><dt>Phương thức</dt><dd>{paymentMethodLabels[order.paymentMethod] || order.paymentMethod}</dd></div>
              <div><dt>Trạng thái</dt><dd>{paymentStatusLabels[order.paymentStatus] || order.paymentStatus}</dd></div>
            </dl>
          </section>
        </div>

        <section className="km-table-wrap km-staff-order-items">
          <header className="km-staff-section">
            <h2 className="km-panel-title">Sản phẩm trong đơn</h2>
            <span className="km-badge km-badge--info">{(order.items ?? []).length} dòng sản phẩm</span>
          </header>
            <table className="km-table" role="table">
              <thead role="rowgroup">
                <tr role="row">
                  <th scope="col" role="columnheader">Sản phẩm</th>
                  <th scope="col" role="columnheader">{isCustom ? 'Đơn giá tham chiếu' : 'Đơn giá'}</th>
                  <th scope="col" role="columnheader">Số lượng</th>
                  <th scope="col" role="columnheader">{isCustom ? 'Tạm tính linh kiện' : 'Thành tiền'}</th>
                </tr>
              </thead>
              <tbody role="rowgroup">
                {(order.items ?? []).map((item) => (
                  <tr role="row" key={item.id}>
                    <td role="cell" data-label="Sản phẩm">
                      <div className="km-staff-product-cell">
                        <ProductThumbnail src={item.imageUrl} name={item.productName} />
                        <strong>{item.productName}</strong>
                      </div>
                    </td>
                    <td role="cell" data-label={isCustom ? 'Đơn giá tham chiếu' : 'Đơn giá'}>{formatVND(item.unitPrice)}</td>
                    <td role="cell" data-label="Số lượng">
                      {canEditItems ? (
                        <form
                          key={item.quantity}
                          style={{ display: 'inline-flex', gap: '8px', alignItems: 'center' }}
                          onSubmit={(event) => changeQuantity(event, item)}
                        >
                          <input
                            type="number"
                            name="quantity"
                            min={1}
                            step={1}
                            required
                            defaultValue={item.quantity}
                            disabled={busy}
                            className="km-input"
                            style={{ width: '84px', padding: '6px 10px' }}
                            aria-label={`Số lượng ${item.productName}`}
                          />
                          <button type="submit" className="km-btn km-btn-soft km-btn-sm" disabled={busy}>
                            Lưu
                          </button>
                        </form>
                      ) : (
                        item.quantity
                      )}
                    </td>
                    <td role="cell" data-label={isCustom ? 'Tạm tính linh kiện' : 'Thành tiền'}>
                      <strong>{formatVND(item.lineTotal)}</strong>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          <div className="km-staff-order-total">
            <strong>{isCustom ? 'Giá chốt gồm công lắp và phí giao' : 'Tổng thanh toán'}</strong>
            <strong className="km-tabular">{formatVND(order.totalAmount)}</strong>
          </div>
        </section>
      </div>

      {/* Modal Xác nhận hủy đơn (Figma 3:109) */}
      {cancelModalOpen && (
        <div className="km-modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="staff-cancel-title">
          <div className="km-modal">
            <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)' }}>
              <span className="km-modal-alert-icon" aria-hidden="true">
                <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                  <path d="M10.29 3.86 1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0Z" />
                  <path d="M12 9v4M12 17h.01" strokeLinecap="round" />
                </svg>
              </span>
              <h2 id="staff-cancel-title">Xác nhận hủy đơn hàng?</h2>
            </div>
            <p className="km-portal-subtitle">
              Hủy đơn <strong>{order.orderCode}</strong> sẽ hoàn trả toàn bộ số lượng sản phẩm về tồn kho. Thao tác này không thể hoàn tác.
            </p>
            <div className="km-modal-actions">
              <button
                type="button"
                className="km-btn km-btn-soft"
                disabled={busy}
                onClick={() => setCancelModalOpen(false)}
              >
                Quay lại
              </button>
              <button
                type="button"
                className="km-btn km-btn-danger"
                disabled={busy}
                onClick={() => update(() => staffOrderApi.updateStatus(id, 'CANCELLED'))}
              >
                {busy ? 'Đang hủy...' : 'Xác nhận hủy đơn'}
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
}
