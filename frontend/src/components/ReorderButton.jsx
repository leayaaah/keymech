import { useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { orderApi } from '../api/orderApi';
import { getFeatureErrorMessage } from '../utils/apiError';
import { toast } from '../utils/toast';

export default function ReorderButton({ orderId }) {
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const pending = useRef(false);

  async function reorder() {
    if (pending.current) return;
    pending.current = true;
    setBusy(true);
    try {
      const result = await orderApi.reorder(orderId);
      if (result.customParts != null) {
        navigate('/customer/custom-requests', { state: { reorderParts: result.customParts } });
      } else {
        window.dispatchEvent(new CustomEvent('keymech:cart-updated'));
        toast.success('Đã thêm sản phẩm vào giỏ. Vui lòng kiểm tra trước khi đặt hàng.');
        navigate('/cart');
      }
    } catch (err) {
      toast.error(getFeatureErrorMessage(err, 'Không thể mua lại đơn hàng.'));
    } finally {
      pending.current = false;
      setBusy(false);
    }
  }

  return (
    <button className="km-btn km-btn-soft" type="button" onClick={reorder} disabled={busy}>
      {busy ? 'Đang chuẩn bị…' : 'Mua lại'}
    </button>
  );
}
