import { lazy, Suspense, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { orderApi } from '../../api/orderApi';
import ErrorState from '../../components/ErrorState';
import Loading from '../../components/Loading';
import ProductThumbnail from '../../components/ProductThumbnail';
import ReorderButton from '../../components/ReorderButton';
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

function OrderPaymentStatus({ order }) {
  if (order.status === 'CANCELLED') return null;

  const tone = order.paymentStatus === 'PAID' ? 'success' : 'neutral';
  return (
    <span className={`km-badge km-badge--${tone}`}>
      <span className="km-badge-dot" aria-hidden="true" />
      {paymentStatusLabels[order.paymentStatus] || order.paymentStatus}
    </span>
  );
}

function OrderItems({ items = [], showUnitPrice = false, isCustom = false }) {
  return (
    <section className="km-account-card km-order-items">
      <h2>Sản phẩm trong đơn ({items.length})</h2>
      {isCustom && <p className="km-field-hint">Đơn giá và thành tiền linh kiện dùng để tham chiếu.</p>}
      <ul className="km-spec-list">
        {items.map((item) => (
          <li key={item.id} className="km-spec-line">
            <div className="km-order-item-description">
              <ProductThumbnail src={item.imageUrl} name={item.productName} />
              <div>
                <div className="km-spec-name">{item.productName}</div>
                <div className="km-spec-meta km-tabular">
                  {showUnitPrice && <>{formatVND(item.unitPrice)} · </>}
                  Số lượng: {item.quantity}
                </div>
              </div>
            </div>
            <strong className="km-spec-line-total km-tabular">{formatVND(item.lineTotal)}</strong>
          </li>
        ))}
      </ul>
    </section>
  );
}

function OrderTotal({ amount, isCustom = false }) {
  return (
    <div className="km-order-grand-total">
      <strong>{isCustom ? 'Giá chốt gồm công lắp và phí giao' : 'Tổng thanh toán'}</strong>
      <strong className="km-tabular">{formatVND(amount)}</strong>
    </div>
  );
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

  const paymentMethod = paymentMethodLabels[order.paymentMethod] || order.paymentMethod;

  if (success) {
    return (
      <div className="km-order-success">
        <header className="km-order-success-heading">
          <div className="km-success-icon" aria-hidden="true">
            <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5">
              <path d="M20 6L9 17l-5-5" strokeLinecap="round" strokeLinejoin="round" />
            </svg>
          </div>
          <h1 className="km-page-title">Đặt hàng thành công!</h1>
          <p className="km-auth-subtitle">
            Cảm ơn {order.receiverName} đã chọn KeyMech. Hệ thống đã ghi nhận đơn hàng của bạn.
          </p>
        </header>

        <div className="km-account-card km-order-success-summary">
          <div className="km-order-status-banner">
            <strong>Trạng thái đơn hàng</strong>
            <span className={statusBadgeClass(order.status)}>
              <span className="km-badge-dot" aria-hidden="true" />
              {orderStatusLabels[order.status] || order.status}
            </span>
          </div>

          <div className="km-order-success-facts">
            <section>
              <h2>Mã đơn hàng</h2>
              <strong className="km-tabular">{order.orderCode}</strong>
              <p>{formatDateTime(order.orderDate)}</p>
            </section>
            <section>
              <h2>Thanh toán</h2>
              <strong>{paymentMethod}</strong>
              <OrderPaymentStatus order={order} />
            </section>
            <section>
              <h2>Thông tin nhận hàng</h2>
              <strong>{order.receiverName}</strong>
              <p className="km-tabular">{order.receiverPhone}</p>
              <p>{order.shippingAddress}</p>
            </section>
          </div>

          <OrderItems items={order.items ?? []} />
          <OrderTotal amount={order.totalAmount} />
          {paymentPanel}

          <div className="km-order-success-actions">
            <Link to={`/customer/orders/${order.id}`} className="km-btn km-btn-primary">
              Xem đơn hàng
            </Link>
            <Link to="/products" className="km-btn km-btn-soft">
              Tiếp tục mua sắm
            </Link>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="km-order-detail">
      <Link to="/customer/orders" className="km-order-back">
        Quay lại danh sách đơn hàng
      </Link>

      <header className="km-account-card km-order-detail-heading">
        <div className="km-order-card-row">
          <div>
            <p className="km-auth-subtitle">Đặt lúc {formatDateTime(order.orderDate)}</p>
            <h1 className="km-page-title">Chi tiết đơn hàng {order.orderCode}</h1>
          </div>
          <span className={statusBadgeClass(order.status)}>
            <span className="km-badge-dot" aria-hidden="true" />
            {orderStatusLabels[order.status] || order.status}
          </span>
        </div>
        <StatusStepper type="order" status={order.status} linkedDelivery={order.customRequestId != null} connected />
      </header>

      {order.status === 'CANCELLED' && (
        <div className="km-alert-error">
          Đơn hàng này đã bị hủy. Tồn kho đã được hoàn lại.
        </div>
      )}

      {paymentPanel}

      {(order.canCancel || cancelError || order.customRequestId || order.status === 'COMPLETED') && (
        <section className="km-account-card" aria-label="Thao tác đơn hàng">
          {order.customRequestId && (
            <Link className="km-auth-link" to={`/customer/custom-requests/${order.customRequestId}`}>
              Xem tiến độ lắp ráp Custom
            </Link>
          )}
          {order.status === 'COMPLETED' && <ReorderButton orderId={order.id} />}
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

      <div className="km-order-detail-grid">
        <div className="km-order-detail-column">
          <section className="km-account-card">
            <h2>Thông tin người nhận</h2>
            <dl className="km-order-facts">
              <div><dt>Họ tên</dt><dd>{order.receiverName}</dd></div>
              <div><dt>Số điện thoại</dt><dd className="km-tabular">{order.receiverPhone}</dd></div>
              <div className="km-order-address"><dt>Địa chỉ giao hàng</dt><dd>{order.shippingAddress}</dd></div>
              {order.trackingCode && <div><dt>Mã vận đơn</dt><dd>{order.trackingCode}</dd></div>}
            </dl>
          </section>

          <section className="km-account-card">
            <h2>Thông tin thanh toán</h2>
            <dl className="km-order-facts">
              <div><dt>Phương thức thanh toán</dt><dd>{paymentMethod}</dd></div>
              {order.status !== 'CANCELLED' && (
                <div><dt>Trạng thái thanh toán</dt><dd><OrderPaymentStatus order={order} /></dd></div>
              )}
            </dl>
          </section>
        </div>

        <div className="km-order-detail-column">
          <OrderItems items={order.items ?? []} showUnitPrice isCustom={order.customRequestId != null} />
          <section className="km-account-card">
            <h2>Tóm tắt thanh toán</h2>
            <OrderTotal amount={order.totalAmount} isCustom={order.customRequestId != null} />
          </section>
        </div>
      </div>
    </div>
  );
}
