import { lazy, Suspense, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { orderApi } from '../../api/orderApi';
import ErrorState from '../../components/ErrorState';
import Loading from '../../components/Loading';
import StatusStepper from '../../components/StatusStepper';
import { formatDateTime } from '../../utils/formatDate';
import formatVND from '../../utils/formatVND';
import {
  orderStatusLabels,
  paymentMethodLabels,
  paymentStatusLabels,
} from '../../utils/orderLabels';
import '../../styles/auth.css';

const VietQrPayment = lazy(() => import('./VietQrPayment'));

function statusBadgeClass(status) {
  if (status === 'COMPLETED') return 'km-badge km-badge--success';
  if (status === 'CANCELLED') return 'km-badge km-badge--danger';
  if (status === 'SHIPPING' || status === 'CONFIRMED') return 'km-badge km-badge--info';
  return 'km-badge km-badge--warning';
}

/**
 * Trang Đặt hàng thành công (success=true, Figma 3:310)
 * và Trang Chi tiết đơn hàng của Customer (Figma 3:538 & 3:542).
 */
export default function CustomerOrderDetailPage({ success = false }) {
  const { id } = useParams();
  return <OrderDetail key={`${id}-${success}`} id={id} success={success} />;
}

function OrderDetail({ id, success }) {
  const [order, setOrder] = useState(null);
  const [error, setError] = useState(null);
  const [reload, setReload] = useState(0);
  const [confirmCancel, setConfirmCancel] = useState(false);
  const [cancelling, setCancelling] = useState(false);
  const [cancelError, setCancelError] = useState('');

  async function cancelOrder() {
    setCancelling(true);
    setCancelError('');
    try {
      setOrder(await orderApi.cancelMine(id));
      setConfirmCancel(false);
    } catch (err) {
      setCancelError(err.response?.data?.message || 'Không thể hủy đơn hàng. Vui lòng thử lại.');
      if (err.response?.status === 409) {
        setConfirmCancel(false);
        setReload((value) => value + 1);
      }
    } finally {
      setCancelling(false);
    }
  }

  useEffect(() => {
    let active = true;
    orderApi
      .getMine(id)
      .then((data) => {
        if (active) setOrder(data);
      })
      .catch((err) => {
        if (active) {
          setError({
            status: err.response?.status,
            message: err.response?.data?.message || 'Không thể tải chi tiết đơn hàng.',
          });
        }
      });
    return () => {
      active = false;
    };
  }, [id, reload]);

  if (error) {
    return (
      <ErrorState
        title="Lỗi tải đơn hàng"
        message={error.message}
        onRetry={
          !error.status || error.status >= 500
            ? () => {
                setError(null);
                setReload((v) => v + 1);
              }
            : undefined
        }
      />
    );
  }

  if (!order) {
    return <Loading message="Đang tải chi tiết đơn hàng..." />;
  }

  const paymentPanel = order.paymentMethod === 'BANK_TRANSFER'
    && order.paymentStatus === 'UNPAID' && order.status !== 'CANCELLED'
    && (
      <Suspense fallback={null}>
        <VietQrPayment order={order} onOrderUpdate={setOrder} />
      </Suspense>
    );

  if (success) {
    return (
      <div className="km-success-card">
        <div className="km-success-icon" aria-hidden="true">
          <svg width="36" height="36" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5">
            <path d="M20 6L9 17l-5-5" strokeLinecap="round" strokeLinejoin="round" />
          </svg>
        </div>
        <h1 className="km-page-title">Đặt hàng thành công!</h1>
        <p className="km-auth-subtitle" style={{ fontSize: 'var(--text-lg)' }}>
          Cảm ơn {order.receiverName} đã chọn KeyMech. Chúng tôi sẽ sớm xác nhận đơn hàng của bạn.
        </p>
        <p className="km-success-code km-tabular">Mã đơn: {order.orderCode}</p>

        <div style={{ width: '100%', display: 'flex', flexDirection: 'column', gap: 'var(--space-3)' }}>
          <ul className="km-spec-list">
            {(order.items ?? []).map((item) => (
              <li key={item.id} className="km-spec-line">
                <div className="km-spec-name">
                  {item.productName} <span className="km-spec-meta">× {item.quantity}</span>
                </div>
                <strong className="km-spec-line-total km-tabular">
                  {formatVND(item.lineTotal)}
                </strong>
              </li>
            ))}
          </ul>

          <div className="km-spec-subtotal">
            <span>Tổng thanh toán</span>
            <strong className="km-tabular">{formatVND(order.totalAmount)}</strong>
          </div>

          <div style={{ display: 'flex', flexDirection: 'column', gap: '4px', fontSize: 'var(--text-sm)', color: 'var(--color-text-muted)' }}>
            <div>
              <strong style={{ color: 'var(--color-text)' }}>
                {paymentMethodLabels[order.paymentMethod] || order.paymentMethod}
              </strong>
              {order.status !== 'CANCELLED' && (
                <> • {paymentStatusLabels[order.paymentStatus] || order.paymentStatus}</>
              )}
            </div>
            <div>
              {order.receiverName} • {order.receiverPhone}
            </div>
            <div>{order.shippingAddress}</div>
          </div>
        </div>

        {paymentPanel}

        <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap', marginTop: '8px' }}>
          <Link to={`/customer/orders/${order.id}`} className="km-btn km-btn-primary">
            Xem đơn hàng
          </Link>
          <Link to="/products" className="km-btn km-btn-soft">
            Tiếp tục mua sắm
          </Link>
        </div>
      </div>
    );
  }

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: 'var(--space-5)' }}>
      <nav className="km-breadcrumb" aria-label="Breadcrumb">
        <Link to="/">Trang chủ</Link>
        <span aria-hidden="true">/</span>
        <Link to="/customer/orders">Đơn hàng của tôi</Link>
        <span aria-hidden="true">/</span>
        <strong style={{ color: 'var(--color-primary)' }}>{order.orderCode}</strong>
      </nav>

      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 className="km-page-title">
            Đơn hàng {order.orderCode}
          </h1>
          <p className="km-auth-subtitle">Đặt lúc {formatDateTime(order.orderDate)}</p>
        </div>
        <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
          <span className={statusBadgeClass(order.status)}>
            <span className="km-badge-dot" aria-hidden="true" />
            {orderStatusLabels[order.status] || order.status}
          </span>
          {order.status !== 'CANCELLED' && (
            <span className={order.paymentStatus === 'PAID' ? 'km-badge km-badge--success' : 'km-badge km-badge--neutral'}>
              <span className="km-badge-dot" aria-hidden="true" />
              {paymentStatusLabels[order.paymentStatus] || order.paymentStatus}
            </span>
          )}
        </div>
      </div>

      <StatusStepper type="order" status={order.status} />

      {order.status === 'CANCELLED' && (
        <div className="km-alert-error">
          Đơn hàng này đã bị hủy. Tồn kho đã được hoàn lại.
        </div>
      )}

      <div className="km-form-row-2">
        <section className="km-account-card">
          <h2>Thông tin người nhận</h2>
          <div style={{ display: 'flex', flexDirection: 'column', gap: '10px', fontSize: 'var(--text-sm)' }}>
            <div>
              <div className="km-field-hint">Họ tên</div>
              <strong>{order.receiverName}</strong>
            </div>
            <div>
              <div className="km-field-hint">Số điện thoại</div>
              <strong className="km-tabular">{order.receiverPhone}</strong>
            </div>
            <div>
              <div className="km-field-hint">Địa chỉ giao hàng</div>
              <strong>{order.shippingAddress}</strong>
            </div>
          </div>
        </section>

        <section className="km-account-card">
          <h2>Thanh toán &amp; Hóa đơn</h2>
          <div style={{ display: 'flex', flexDirection: 'column', gap: '10px', fontSize: 'var(--text-sm)' }}>
            <div>
              <div className="km-field-hint">Phương thức thanh toán</div>
              <strong>{paymentMethodLabels[order.paymentMethod] || order.paymentMethod}</strong>
            </div>
            {order.status !== 'CANCELLED' && (
              <div>
                <div className="km-field-hint" style={{ marginBottom: '4px' }}>Trạng thái thanh toán</div>
                <span className={order.paymentStatus === 'PAID' ? 'km-badge km-badge--success' : 'km-badge km-badge--neutral'}>
                  <span className="km-badge-dot" aria-hidden="true" />
                  {paymentStatusLabels[order.paymentStatus] || order.paymentStatus}
                </span>
              </div>
            )}
          </div>
        </section>
      </div>

      {paymentPanel}

      {(order.canCancel || cancelError) && (
        <section className="km-account-card" aria-label="Thao tác đơn hàng">
          {cancelError && <p className="km-alert-error" role="alert">{cancelError}</p>}
          {order.canCancel && (confirmCancel ? (
            <div>
              <p>Bạn có muốn hủy đơn hàng {order.orderCode}?</p>
              <div className="km-modal-actions">
                <button type="button" className="km-btn km-btn-soft" disabled={cancelling}
                  onClick={() => setConfirmCancel(false)}>Giữ đơn hàng</button>
                <button type="button" className="km-btn km-btn-danger" disabled={cancelling}
                  onClick={cancelOrder}>{cancelling ? 'Đang hủy…' : 'Xác nhận hủy'}</button>
              </div>
            </div>
          ) : (
            <button type="button" className="km-btn km-btn-danger-soft" onClick={() => setConfirmCancel(true)}>
              Hủy đơn
            </button>
          ))}
        </section>
      )}

      <section className="km-account-card">
        <h2>Sản phẩm trong đơn ({(order.items ?? []).length})</h2>
        <ul className="km-spec-list">
          {(order.items ?? []).map((item) => (
            <li key={item.id} className="km-spec-line">
              <div style={{ minWidth: 0 }}>
                <div className="km-spec-name">{item.productName}</div>
                <div className="km-spec-meta km-tabular">
                  Đơn giá tại thời điểm mua: {formatVND(item.unitPrice)} × {item.quantity}
                </div>
              </div>
              <strong className="km-spec-line-total km-tabular">{formatVND(item.lineTotal)}</strong>
            </li>
          ))}
        </ul>
        <div className="km-spec-subtotal">
          <span>Tổng thanh toán</span>
          <strong className="km-tabular">{formatVND(order.totalAmount)}</strong>
        </div>
      </section>
    </div>
  );
}
