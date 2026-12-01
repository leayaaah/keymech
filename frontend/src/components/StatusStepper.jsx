const STEP_CONFIG = {
  custom: {
    ariaLabel: 'Tiến trình yêu cầu Custom',
    steps: [
      { key: 'PENDING', label: 'Chờ tiếp nhận' },
      { key: 'QUOTED', label: 'Đã báo giá' },
      { key: 'ACCEPTED', label: 'Đã đồng ý' },
      { key: 'IN_PROGRESS', label: 'Đang lắp ráp' },
      { key: 'READY_TO_SHIP', label: 'Đã lắp xong' },
      { key: 'COMPLETED', label: 'Đã bàn giao' },
    ],
    terminated: {
      REJECTED: { title: 'Yêu cầu đã bị từ chối', tone: 'danger' },
      CANCELLED: { title: 'Yêu cầu đã bị hủy', tone: 'neutral' },
    },
  },
  order: {
    ariaLabel: 'Tiến trình đơn hàng',
    steps: [
      { key: 'NEW', label: 'Mới' },
      { key: 'CONFIRMED', label: 'Đã xác nhận' },
      { key: 'SHIPPING', label: 'Đang giao' },
      { key: 'COMPLETED', label: 'Hoàn thành' },
    ],
    terminated: {
      CANCELLED: { title: 'Đơn hàng đã hủy', tone: 'danger' },
    },
  },
};

/**
 * Thanh tiến trình trạng thái dùng chung cho Custom Request và Order.
 */
export default function StatusStepper({ type, status, linkedDelivery = false, connected = false }) {
  const config = STEP_CONFIG[type];
  if (!config) return null;

  const terminatedInfo = config.terminated[status];
  if (terminatedInfo) {
    return (
      <div
        className={`km-stepper-terminated km-stepper-terminated--${terminatedInfo.tone}`}
        role="status"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
          <circle cx="12" cy="12" r="10" />
          <path d="M12 8v4M12 16h.01" strokeLinecap="round" />
        </svg>
        <span>{terminatedInfo.title}</span>
      </div>
    );
  }

  const steps = config.steps.filter((step) =>
    linkedDelivery ? type !== 'order' || step.key !== 'NEW' : step.key !== 'READY_TO_SHIP',
  );
  const activeIndex = steps.findIndex((step) => step.key === status);
  const lastIndex = steps.length - 1;

  return (
    <ol className={connected ? 'km-stepper km-stepper--connected' : 'km-stepper'} aria-label={config.ariaLabel}>
      {steps.map((step, index) => {
        const isDone =
          activeIndex !== -1 &&
          (index < activeIndex || (index === lastIndex && activeIndex === lastIndex));
        const isActive = activeIndex !== -1 && index === activeIndex && !isDone;
        const stateClass = isDone
          ? 'km-step--done'
          : isActive
            ? 'km-step--active'
            : 'km-step--pending';

        return (
          <li
            key={step.key}
            className={`km-step ${stateClass}`}
            aria-current={isActive ? 'step' : undefined}
          >
            <span className="km-step-circle" aria-hidden="true">
              {isDone ? (
                <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5">
                  <path d="M20 6 9 17l-5-5" strokeLinecap="round" strokeLinejoin="round" />
                </svg>
              ) : (
                <span>{index + 1}</span>
              )}
            </span>
            <span className="km-step-label">
              {linkedDelivery && step.key === 'COMPLETED' ? 'Đã bàn giao' : step.label}
            </span>
          </li>
        );
      })}
    </ol>
  );
}
