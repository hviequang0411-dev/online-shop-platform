package spring.backend.m_bl5_g1_su25.OnlineShopping.common.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
public class OutboxEventListener {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onOrderPlaced(OrderPlacedEvent event) {
        saveOutbox("ORDER", String.valueOf(event.orderId()), "ORDER_PLACED", event);
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        saveOutbox("ORDER", String.valueOf(event.orderId()), "ORDER_STATUS_CHANGED", event);
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onPaymentSucceeded(PaymentSucceededEvent event) {
        saveOutbox("PAYMENT", String.valueOf(event.orderId()), "PAYMENT_SUCCEEDED", event);
    }

    private void saveOutbox(String aggregateType, String aggregateId, String eventType, Object event) {
        try {
            String json = objectMapper.writeValueAsString(event);
            outboxEventRepository.save(OutboxEvent.builder()
                    .aggregateType(aggregateType)
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .payload(json)
                    .status(OutboxStatus.PENDING)
                    .attempts(0)
                    .nextRetryAt(LocalDateTime.now())
                    .build());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot serialize outbox event " + eventType, ex);
        }
    }
}
