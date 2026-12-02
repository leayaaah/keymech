import { useEffect, useRef, useState } from 'react';
import { QRCodeCanvas } from 'qrcode.react';
import { genQRText } from 'vietqr';
import { orderApi } from '../../api/orderApi';
import { useOrderPaymentCountdown } from '../../hooks/useOrderPaymentCountdown';
import formatVND from '../../utils/formatVND';
import './customerOrders.css';

const EXPIRY_REFRESH_MS = 2000;

function formatRemaining(seconds) {
  const minutes = Math.floor(seconds / 60);
  return `${minutes}:${String(seconds % 60).padStart(2, '0')}`;
}

export default function VietQrPayment({ order, onOrderUpdate }) {
  const { id, orderCode, totalAmount } = order;
  const remaining = useOrderPaymentCountdown(order);
  const expired = remaining === 0;
  const [demoEnabled, setDemoEnabled] = useState(false);
  const [recipient, setRecipient] = useState(null);
  const [recipientError, setRecipientError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const submitLock = useRef(false);

  const payload = !expired && recipient && genQRText({
    acqId: recipient.bankBin,
    accountNo: recipient.accountNumber,
    amount: String(totalAmount),
    addInfo: orderCode,
  });

  useEffect(() => {
    let active = true;
    orderApi.getPaymentDemoConfig().then(({ enabled }) => {
      if (active) setDemoEnabled(enabled === true);
    }).catch(() => {
      if (active) setDemoEnabled(false);
    });
    orderApi.getPaymentRecipient().then((data) => {
      if (active) setRecipient(data);
    }).catch((err) => {
      if (active) setRecipientError(err.response?.data?.message || 'Không thể tải thông tin tài khoản nhận VietQR.');
    });
    return () => { active = false; };
  }, []);

  useEffect(() => {
    if (!expired) return;
    let active = true;
    let timer;
    async function refreshOrder() {
      try {
        const latest = await orderApi.getMine(id);
        if (!active) return;
        if (latest.paymentRemainingSeconds !== 0) {
          onOrderUpdate(latest);
          return;
        }
      } catch {
        if (!active) return;
      }
      timer = window.setTimeout(refreshOrder, EXPIRY_REFRESH_MS);
    }

    refreshOrder();
    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [expired, id, onOrderUpdate]);

  async function simulate() {
    if (expired || submitLock.current) return;
    submitLock.current = true;
    setSubmitting(true);
    setError('');
    try {
      await orderApi.simulateBankTransfer(id);
      onOrderUpdate(await orderApi.getMine(id));
    } catch (err) {
      setError(err.response?.data?.message || 'Không thể cập nhật thanh toán. Vui lòng thử lại.');
    } finally {
      submitLock.current = false;
      setSubmitting(false);
    }
  }

  return (
    <section className="km-account-card km-vietqr">
      <div className="km-vietqr-details">
        <h2>VietQR thử nghiệm</h2>
        <dl className="km-order-facts km-vietqr-facts">
          <div><dt>Số tiền</dt><dd className="km-tabular km-vietqr-amount">{formatVND(totalAmount)}</dd></div>
          <div><dt>Nội dung chuyển khoản</dt><dd className="km-tabular">{orderCode}</dd></div>
        </dl>
        <p className="km-alert-info">Mã dùng để trình diễn. Vui lòng không chuyển tiền thật.</p>
        {remaining !== null && !expired && (
          <p className="km-vietqr-countdown">
            Thời gian còn lại <time className="km-tabular" dateTime={`PT${remaining}S`}>{formatRemaining(remaining)}</time>
          </p>
        )}
        {expired ? (
          <p className="km-field-hint" role="status">Đã hết thời hạn thanh toán. Đang cập nhật trạng thái đơn…</p>
        ) : !payload && (
          <p className="km-field-hint" role="status">{recipientError || 'Đang tải thông tin VietQR…'}</p>
        )}
        {demoEnabled && !expired && (
          <button type="button" className="km-btn km-btn-primary" disabled={submitting} onClick={simulate}>
            {submitting ? 'Đang mô phỏng…' : 'Mô phỏng chuyển khoản'}
          </button>
        )}
        {error && <p role="alert" className="km-alert-error">{error}</p>}
      </div>
      {payload && (
        <div className="km-vietqr-code">
          <QRCodeCanvas
            value={payload}
            size={180}
            marginSize={4}
            role="img"
            aria-label={`Mã VietQR thử nghiệm cho đơn ${orderCode}`}
          />
        </div>
      )}
    </section>
  );
}
