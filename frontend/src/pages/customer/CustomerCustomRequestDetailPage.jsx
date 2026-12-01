import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import customRequestApi from '../../api/customRequestApi';
import Loading from '../../components/Loading';
import ErrorState from '../../components/ErrorState';
import formatVND from '../../utils/formatVND';
import CustomConfigurationSummary from '../../components/CustomConfigurationSummary';
import StatusStepper from '../../components/StatusStepper';
import { useAuth } from '../../hooks/useAuth';
import { formatDateTime } from '../../utils/formatDate';
import { customStatusLabels, orderStatusLabels } from '../../utils/orderLabels';
import { getFeatureErrorMessage } from '../../utils/apiError';
import { toast } from '../../utils/toast';
import '../../styles/auth.css';
import '../../styles/customer.css';

const ACTOR_LABELS = { CUSTOMER: 'Khách hàng', STAFF: 'Nhân viên', ADMIN: 'Quản trị viên' };

function customBadgeClass(status) {
  if (status === 'COMPLETED' || status === 'ACCEPTED') return 'km-badge km-badge--success';
  if (status === 'CANCELLED' || status === 'REJECTED') return 'km-badge km-badge--danger';
  if (status === 'QUOTED' || status === 'IN_PROGRESS') return 'km-badge km-badge--info';
  return 'km-badge km-badge--warning';
}

/**
 * Trang chi tiết yêu cầu Custom phía Customer (Figma frames 3:554, 3:558, 3:4299–3:4548).
 * - Đồng ý báo giá gửi kèm quotedPrice; nếu 409 QUOTE_CHANGED → hiện nút "Tải lại báo giá".
 * - Từ chối báo giá → CANCELLED với ghi chú "Khách từ chối báo giá".
 * - Chỉ cho hủy/từ chối khi ở trạng thái PENDING hoặc QUOTED.
 */
export function CustomerCustomRequestDetailPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const [req, setReq] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);

  const [modal, setModal] = useState(null); // 'accept' | 'decline' | 'cancel' | null
  const [quoteChangedError, setQuoteChangedError] = useState(false);
  const [acting, setActing] = useState(false);

  const reload = () => {
    setLoading(true);
    setError('');
    setQuoteChangedError(false);
    setReloadKey((k) => k + 1);
  };

  useEffect(() => {
    let active = true;
    customRequestApi
      .getMine(id)
      .then((data) => {
        if (active) {
          setReq(data);
          setError('');
        }
      })
      .catch((err) => {
        if (active) {
          setError(getFeatureErrorMessage(err, 'Không thể tải chi tiết yêu cầu Custom.'));
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [id, reloadKey]);

  const handleAccept = async (event) => {
    event.preventDefault();
    if (!req || acting) return;
    const fields = new FormData(event.currentTarget);
    const receiverName = fields.get('receiverName').trim();
    const receiverPhone = fields.get('receiverPhone').trim();
    const shippingAddress = fields.get('shippingAddress').trim();
    if (!receiverName || !receiverPhone || !shippingAddress) {
      toast.error('Vui lòng điền đầy đủ thông tin người nhận.');
      return;
    }
    setActing(true);
    try {
      const updated = await customRequestApi.acceptQuote(req.id, {
        quotedPrice: req.quotedPrice,
        receiverName,
        receiverPhone,
        shippingAddress,
      });
      setReq(updated);
      setModal(null);
      toast.success('Đã chốt báo giá và tạo đơn hàng.');
    } catch (err) {
      const code = err?.response?.data?.error;
      if (err?.response?.status === 409 && code === 'QUOTE_CHANGED') {
        setQuoteChangedError(true);
        setModal(null);
      } else {
        toast.error(getFeatureErrorMessage(err, 'Không thể xác nhận báo giá.'));
      }
    } finally {
      setActing(false);
    }
  };

  const handleDeclineOrCancel = async (isDecline) => {
    if (!req || acting) return;
    setActing(true);
    try {
      const updated = await customRequestApi.decline(req.id, {
        note: isDecline ? 'Khách từ chối báo giá' : 'Khách hủy yêu cầu Custom',
      });
      setReq(updated);
      setModal(null);
      toast.success(isDecline ? 'Đã từ chối báo giá.' : 'Đã hủy yêu cầu Custom.');
    } catch (err) {
      toast.error(getFeatureErrorMessage(err, 'Không thể thực hiện thao tác.'));
    } finally {
      setActing(false);
    }
  };

  if (loading) return <Loading message="Đang tải yêu cầu Custom..." />;
  if (error || !req) {
    return (
      <ErrorState
        title="Lỗi tải yêu cầu Custom"
        message={error || 'Không tìm thấy yêu cầu.'}
        onRetry={reload}
      />
    );
  }

  const canCancel = req.status === 'PENDING' || req.status === 'QUOTED';

  return (
    <>
      <nav className="km-breadcrumb" aria-label="Breadcrumb">
        <Link to="/">Trang chủ</Link>
        <span aria-hidden="true">/</span>
        <Link to="/customer/custom-requests">Custom phím</Link>
        <span aria-hidden="true">/</span>
        <strong style={{ color: 'var(--color-primary)' }}>{req.requestCode || `CUS-${req.id}`}</strong>
      </nav>

      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 className="km-page-title">
            {req.requestCode || `CUS-${req.id}`}
          </h1>
          <p className="km-auth-subtitle">
            Ngày tạo: {formatDateTime(req.createdAt)}
          </p>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <span className={customBadgeClass(req.status)}>
            <span className="km-badge-dot" aria-hidden="true" />
            {customStatusLabels[req.status] || req.status}
          </span>
          <button type="button" className="km-btn km-btn-soft km-btn-sm" onClick={reload}>
            Tải lại
          </button>
        </div>
      </div>

      <StatusStepper type="custom" status={req.status} linkedDelivery={Boolean(req.linkedOrder)} connected />

      {req.linkedOrder && (
        <section className="km-account-card">
          <h2>Đơn hàng giao bàn phím</h2>
          <Link to={`/customer/orders/${req.linkedOrder.id}`} className="km-auth-link">
            Xem đơn {req.linkedOrder.orderCode}
          </Link>
          <p>{orderStatusLabels[req.linkedOrder.status]}</p>
          {req.linkedOrder.trackingCode && <p>Mã vận đơn {req.linkedOrder.trackingCode}</p>}
        </section>
      )}

      {quoteChangedError && (
        <div role="alert" className="km-alert-error" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
          <span>Báo giá đã thay đổi trong lúc bạn xem. Vui lòng tải lại báo giá mới nhất trước khi đồng ý.</span>
          <button type="button" className="km-btn km-btn-primary km-btn-sm" onClick={reload}>
            Tải lại báo giá
          </button>
        </div>
      )}

      <div className="km-custom-detail-grid">
        <div className="km-custom-detail-col">
          <section className="km-account-card">
            <h2>Đặc tả cấu hình Custom</h2>
            <CustomConfigurationSummary request={req} />
            {req.note && (
              <div style={{ paddingTop: '8px', borderTop: '1px solid var(--color-border-subtle)' }}>
                <div className="km-field-hint" style={{ fontWeight: 600, marginBottom: '4px' }}>
                  Ghi chú của bạn
                </div>
                <p style={{ margin: 0, fontSize: 'var(--text-sm)', color: 'var(--color-text)' }}>
                  {req.note}
                </p>
              </div>
            )}
          </section>

          <section className="km-account-card">
            <h2>Lịch sử xử lý</h2>
            {(req.history ?? []).length === 0 ? (
              <p className="km-field-hint">Chưa có lịch sử cập nhật.</p>
            ) : (
              <ul className="km-timeline">
                {req.history.map((h) => (
                  <li key={h.id} className="km-timeline-item">
                    <span className="km-timeline-dot" aria-hidden="true" />
                    <div className="km-timeline-content">
                      <span className="km-timeline-date">{formatDateTime(h.createdAt)}</span>
                      <strong style={{ fontSize: 'var(--text-sm)' }}>
                        {h.fromStatus ? `${customStatusLabels[h.fromStatus] || h.fromStatus} → ` : ''}
                        {customStatusLabels[h.toStatus] || h.toStatus}
                      </strong>
                      {ACTOR_LABELS[h.actorRole] && (
                        <span className="km-field-hint">{ACTOR_LABELS[h.actorRole]}</span>
                      )}
                      {h.note && <span className="km-field-hint">{h.note}</span>}
                    </div>
                  </li>
                ))}
              </ul>
            )}
          </section>
        </div>

        <div className="km-custom-detail-col">
          {req.status === 'QUOTED' && req.quotedPrice != null ? (
            <section className="km-quote-highlight">
              <span style={{ fontWeight: 700, fontSize: 'var(--text-sm)', color: 'var(--color-primary-deep)' }}>
                Báo giá dành cho bạn
              </span>
              <div className="km-quote-amount">
                {formatVND(req.quotedPrice)}
              </div>
              <p className="km-field-hint">Tổng tiền đã gồm công lắp và phí giao. Thanh toán khi nhận hàng.</p>
              {req.quoteNote && (
                <p style={{ margin: 0, fontSize: 'var(--text-sm)', color: 'var(--color-text)', lineHeight: 1.5 }}>
                  {req.quoteNote}
                </p>
              )}
              <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
                <button type="button" className="km-btn km-btn-primary" onClick={() => setModal('accept')}>
                  Đồng ý báo giá
                </button>
                <button type="button" className="km-btn km-btn-soft" onClick={() => setModal('decline')}>
                  Từ chối báo giá
                </button>
              </div>
            </section>
          ) : (
            <section className="km-account-card">
              <h2>Trạng thái báo giá &amp; tiến độ</h2>
              {req.quotedPrice != null && (
                <div>
                  <div className="km-field-hint">Mức báo giá</div>
                  <div className="km-quote-amount" style={{ fontSize: 'var(--text-3xl)' }}>
                    {formatVND(req.quotedPrice)}
                  </div>
                </div>
              )}
              {req.quoteNote && (
                <p className="km-field-hint" style={{ fontSize: 'var(--text-sm)' }}>
                  Ghi chú kỹ thuật: {req.quoteNote}
                </p>
              )}

              {req.status === 'PENDING' && (
                <div className="km-alert-info">
                  Yêu cầu đang chờ nhân viên KeyMech tiếp nhận và lên báo giá chi tiết.
                </div>
              )}
              {req.status === 'ACCEPTED' && (
                <div className="km-alert-success">
                  Bạn đã đồng ý báo giá {req.quotedPrice ? formatVND(req.quotedPrice) : ''}. KeyMech sẽ sớm bắt đầu lắp ráp.
                </div>
              )}
              {req.status === 'IN_PROGRESS' && (
                <div className="km-alert-info">
                  Đội ngũ kỹ thuật đang tiến hành lắp ráp và tinh chỉnh bàn phím theo cấu hình của bạn.
                </div>
              )}
              {req.status === 'COMPLETED' && (
                <div className="km-alert-success">
                  Yêu cầu Custom đã hoàn tất. Cảm ơn bạn đã tin tưởng KeyMech.
                </div>
              )}
              {(req.status === 'CANCELLED' || req.status === 'REJECTED') && (
                <div className="km-alert-error">
                  {req.status === 'REJECTED'
                    ? 'Yêu cầu Custom này đã bị từ chối.'
                    : 'Yêu cầu Custom này đã bị hủy.'}
                </div>
              )}
            </section>
          )}

          {canCancel && (
            <div className="km-account-card" style={{ gap: 'var(--space-3)' }}>
              <div className="km-field-hint">
                Bạn có thể hủy yêu cầu khi đơn chưa được xác nhận đồng ý báo giá.
              </div>
              <div>
                <button
                  type="button"
                  className="km-btn km-btn-danger-soft km-btn-full"
                  onClick={() => setModal('cancel')}
                >
                  Hủy yêu cầu Custom
                </button>
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Modals (Figma 3:4507, 3:4518, 3:4529) */}
      {modal && (
        <div className="km-modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="custom-modal-title">
          <div className="km-modal" style={{ maxHeight: '90dvh', overflowY: 'auto' }}>
            {modal === 'accept' && (
              <form className="km-form km-custom-shipping-form" onSubmit={handleAccept}>
                <header className="km-custom-shipping-heading">
                  <h2 id="custom-modal-title">Xác nhận giao hàng</h2>
                  <p className="km-auth-subtitle">Kiểm tra thông tin người nhận trước khi đặt đơn.</p>
                </header>
                <div className="km-field">
                  <label htmlFor="custom-receiver-name" className="km-label">Tên người nhận</label>
                  <input id="custom-receiver-name" name="receiverName" className="km-input"
                    defaultValue={user?.fullName ?? ''} autoComplete="shipping name"
                    maxLength={100} required disabled={acting} />
                </div>
                <div className="km-field">
                  <label htmlFor="custom-receiver-phone" className="km-label">Số điện thoại</label>
                  <input id="custom-receiver-phone" name="receiverPhone" className="km-input" type="tel"
                    defaultValue={user?.phone ?? ''} autoComplete="shipping tel"
                    maxLength={15} required disabled={acting} />
                </div>
                <div className="km-field">
                  <label htmlFor="custom-shipping-address" className="km-label">Địa chỉ giao hàng</label>
                  <textarea id="custom-shipping-address" name="shippingAddress" className="km-textarea" rows={2}
                    defaultValue={user?.address ?? ''} autoComplete="shipping street-address"
                    maxLength={255} required disabled={acting} />
                </div>
                <p className="km-alert-info">
                  Thanh toán <strong>{formatVND(req.quotedPrice)}</strong> khi nhận hàng. Giá đã gồm phí giao.
                  Sau khi xác nhận, bạn không thể hủy đơn Custom.
                </p>
                <div className="km-modal-actions">
                  <button type="button" className="km-btn km-btn-soft" onClick={() => setModal(null)} disabled={acting}>
                    Quay lại
                  </button>
                  <button type="submit" className="km-btn km-btn-primary" disabled={acting}>
                    {acting ? 'Đang xác nhận...' : 'Chốt báo giá và đặt đơn'}
                  </button>
                </div>
              </form>
            )}

            {modal === 'decline' && (
              <>
                <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)' }}>
                  <span className="km-modal-alert-icon" aria-hidden="true">
                    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                      <path d="M10.29 3.86 1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0Z" />
                      <path d="M12 9v4M12 17h.01" strokeLinecap="round" />
                    </svg>
                  </span>
                  <h2 id="custom-modal-title" style={{ margin: 0 }}>Từ chối báo giá?</h2>
                </div>
                <p className="km-auth-subtitle">
                  Từ chối báo giá sẽ chuyển yêu cầu sang trạng thái <strong>Đã hủy</strong> với ghi chú &ldquo;Khách từ chối báo giá&rdquo;.
                </p>
                <div className="km-modal-actions">
                  <button type="button" className="km-btn km-btn-soft" onClick={() => setModal(null)} disabled={acting}>
                    Quay lại
                  </button>
                  <button
                    type="button"
                    className="km-btn km-btn-danger"
                    onClick={() => handleDeclineOrCancel(true)}
                    disabled={acting}
                  >
                    {acting ? 'Đang xử lý...' : 'Xác nhận từ chối'}
                  </button>
                </div>
              </>
            )}

            {modal === 'cancel' && (
              <>
                <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--space-3)' }}>
                  <span className="km-modal-alert-icon" aria-hidden="true">
                    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
                      <path d="M10.29 3.86 1.82 18a2 2 0 0 0 1.71 3h16.94a2 2 0 0 0 1.71-3L13.71 3.86a2 2 0 0 0-3.42 0Z" />
                      <path d="M12 9v4M12 17h.01" strokeLinecap="round" />
                    </svg>
                  </span>
                  <h2 id="custom-modal-title" style={{ margin: 0 }}>Hủy yêu cầu Custom?</h2>
                </div>
                <p className="km-auth-subtitle">
                  Bạn có chắc muốn hủy yêu cầu Custom này? Thao tác không thể hoàn tác.
                </p>
                <div className="km-modal-actions">
                  <button type="button" className="km-btn km-btn-soft" onClick={() => setModal(null)} disabled={acting}>
                    Quay lại
                  </button>
                  <button
                    type="button"
                    className="km-btn km-btn-danger"
                    onClick={() => handleDeclineOrCancel(false)}
                    disabled={acting}
                  >
                    {acting ? 'Đang hủy...' : 'Xác nhận hủy'}
                  </button>
                </div>
              </>
            )}
          </div>
        </div>
      )}
    </>
  );
}

export default CustomerCustomRequestDetailPage;
