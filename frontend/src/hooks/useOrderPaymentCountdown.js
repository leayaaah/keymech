import { useEffect, useState } from 'react';

export function useOrderPaymentCountdown(order) {
  const initialSeconds = order?.paymentRemainingSeconds ?? null;
  const [countdown, setCountdown] = useState(null);

  useEffect(() => {
    if (initialSeconds === null || initialSeconds === 0) return;

    const deadline = performance.now() + initialSeconds * 1000;
    const interval = window.setInterval(() => {
      const remaining = Math.max(0, Math.ceil((deadline - performance.now()) / 1000));
      setCountdown({ order, remaining });
      if (remaining === 0) window.clearInterval(interval);
    }, 1000);
    return () => window.clearInterval(interval);
  }, [order, initialSeconds]);

  return countdown && countdown.order === order ? countdown.remaining : initialSeconds;
}
