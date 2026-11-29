package vn.edu.iuh.keymech.service;

import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.edu.iuh.keymech.repository.OrderRepository;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "payment.expiry.job-enabled", havingValue = "true", matchIfMissing = true)
public class OrderPaymentExpiryJob {

    private static final Logger LOGGER = LoggerFactory.getLogger(OrderPaymentExpiryJob.class);
    private static final PageRequest BATCH = PageRequest.of(0, 100);

    private final OrderRepository orders;
    private final OrderCancellationService cancellations;

    public OrderPaymentExpiryJob(OrderRepository orders, OrderCancellationService cancellations) {
        this.orders = orders;
        this.cancellations = cancellations;
    }

    @Scheduled(fixedDelay = 5_000)
    public void cancelExpiredOrders() {
        LocalDateTime now = LocalDateTime.now();
        for (Long orderId : orders.findDuePaymentIds(now, BATCH)) {
            try {
                cancellations.cancelIfPaymentExpired(orderId, now);
            } catch (RuntimeException error) {
                LOGGER.error("Không thể xử lý đơn quá hạn thanh toán, orderId={}", orderId, error);
            }
        }
    }
}
