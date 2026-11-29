import { useEffect, useRef, useState } from 'react';
import { QRCodeCanvas } from 'qrcode.react';
import { genQRText } from 'vietqr';
import { orderApi } from '../../api/orderApi';
import formatVND from '../../utils/formatVND';
import './customerOrders.css';

export default function VietQrPayment({ order, onOrderUpdate }) {
  const { id, orderCode, totalAmount } = order;
  const [demoEnabled, setDemoEnabled] = useState(false);
  const [recipient, setRecipient] = useState(null);
  const [recipientError, setRecipientError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const submitLock = useRef(false);

  const payload = recipient && genQRText({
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

  async function simulate() {
    if (submitLock.current) return;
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
    <section className="km-panel km-vietqr">
      <div>
        <h2>VietQR thử nghiệm</h2>
        <dl>
          <dt>Số tiền</dt><dd>{formatVND(totalAmount)}</dd>
          <dt>Nội dung chuyển khoản</dt><dd>{orderCode}</dd>
        </dl>
        <p className="km-field-hint">Mã dùng để trình diễn. Vui lòng không chuyển tiền thật.</p>
        {demoEnabled && (
          <button type="button" className="km-btn km-btn-primary" disabled={submitting} onClick={simulate}>
            {submitting ? 'Đang mô phỏng…' : 'Mô phỏng chuyển khoản'}
          </button>
        )}
        {error && <p role="alert" className="km-alert-error">{error}</p>}
      </div>
      {payload ? (
        <QRCodeCanvas
          value={payload}
          size={180}
          marginSize={4}
          role="img"
          aria-label={`Mã VietQR thử nghiệm cho đơn ${orderCode}`}
        />
      ) : (
        <p className="km-field-hint" role="status">{recipientError || 'Đang tải thông tin VietQR…'}</p>
      )}
    </section>
  );
}
