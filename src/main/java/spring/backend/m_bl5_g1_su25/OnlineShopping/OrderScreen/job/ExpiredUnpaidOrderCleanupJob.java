package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.OrderStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.enums.PaymentStatus;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception.InvalidOrderStateException;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.repository.OrderRepository;
import spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.service.OrderService;
import spring.backend.m_bl5_g1_su25.OnlineShopping.PaymentScreen.enums.PaymentType;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class ExpiredUnpaidOrderCleanupJob {

    private final OrderRepository orderRepository;
    private final OrderService orderService;

    @Value("${app.orders.unpaid-expire-minutes:30}")
    private int unpaidExpireMinutes;

    @Scheduled(cron = "${app.orders.auto-cancel-cron:0 * * * * *}")
    @SchedulerLock(name = "cancelExpiredUnpaidOrders", lockAtMostFor = "PT4M", lockAtLeastFor = "PT5S")
    public void cancelExpiredUnpaidOrders() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(Math.max(unpaidExpireMinutes, 1));
        List<Integer> candidateIds = orderRepository.findExpiredUnpaidOnlineOrderIds(
                OrderStatus.PENDING, PaymentStatus.UNPAID, PaymentType.CASH_ON_DELIVERY, cutoff);
        int cancelledCount = 0;
        for (Integer orderId : candidateIds) {
            try {
                if (orderService.cancelUnpaidExpiredOrder(orderId)) {
                    cancelledCount++;
                }
            } catch (InvalidOrderStateException ex) {
                log.debug("Skipped expired auto-cancel for order {}: {}", orderId, ex.getMessage());
            } catch (Exception ex) {
                log.warn("Failed expired auto-cancel for order {}", orderId, ex);
            }
        }
        if (cancelledCount > 0) {
            log.info("Auto-cancelled {} expired unpaid online orders", cancelledCount);
        }
    }
}
