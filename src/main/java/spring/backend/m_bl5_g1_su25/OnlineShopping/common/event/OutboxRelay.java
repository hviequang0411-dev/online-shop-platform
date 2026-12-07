package spring.backend.m_bl5_g1_su25.OnlineShopping.common.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import spring.backend.m_bl5_g1_su25.OnlineShopping.AuthorizedScreen.service.EmailService;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelay {

    private static final int MAX_ATTEMPTS = 5;

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final EmailService emailService;

    @Scheduled(fixedDelayString = "${app.outbox.poll-ms:5000}")
    @SchedulerLock(name = "relayOutboxEvents", lockAtMostFor = "PT2M", lockAtLeastFor = "PT1S")
    public void relayPendingEvents() {
        LocalDateTime now = LocalDateTime.now();
        List<OutboxEvent> pending = outboxEventRepository
                .findTop50ByStatusAndNextRetryAtLessThanEqualOrderByOutboxIdAsc(OutboxStatus.PENDING, now);
        for (OutboxEvent event : pending) {
            try {
                dispatch(event);
                event.setStatus(OutboxStatus.PROCESSED);
                event.setProcessedAt(LocalDateTime.now());
                event.setLastError(null);
            } catch (Exception ex) {
                int nextAttempt = (event.getAttempts() != null ? event.getAttempts() : 0) + 1;
                event.setAttempts(nextAttempt);
                String msg = ex.getMessage();
                event.setLastError(msg != null && msg.length() > 500 ? msg.substring(0, 500) : msg);
                if (nextAttempt >= MAX_ATTEMPTS) {
                    event.setStatus(OutboxStatus.FAILED);
                } else {
                    event.setNextRetryAt(LocalDateTime.now().plusSeconds(30L * nextAttempt));
                }
                log.warn("Outbox event {} ({}) attempt {} failed: {}",
                        event.getOutboxId(), event.getEventType(), nextAttempt, msg);
            }
            outboxEventRepository.save(event);
        }
    }

    private void dispatch(OutboxEvent event) throws Exception {
        switch (event.getEventType()) {
            case "ORDER_PLACED" -> {
                OrderPlacedEvent payload = objectMapper.readValue(event.getPayload(), OrderPlacedEvent.class);
                emailService.sendOrderPlacedEmail(payload).get(15, TimeUnit.SECONDS);
            }
            case "ORDER_STATUS_CHANGED" -> {
                OrderStatusChangedEvent payload = objectMapper.readValue(event.getPayload(), OrderStatusChangedEvent.class);
                emailService.sendOrderStatusChangedEmail(payload).get(15, TimeUnit.SECONDS);
            }
            case "PAYMENT_SUCCEEDED" -> {
                PaymentSucceededEvent payload = objectMapper.readValue(event.getPayload(), PaymentSucceededEvent.class);
                emailService.sendPaymentSucceededEmail(payload).get(15, TimeUnit.SECONDS);
            }
            default -> log.debug("Ignoring unknown outbox event type: {}", event.getEventType());
        }
    }
}
