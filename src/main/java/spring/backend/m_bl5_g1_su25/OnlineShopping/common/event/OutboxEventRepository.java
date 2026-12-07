package spring.backend.m_bl5_g1_su25.OnlineShopping.common.event;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    List<OutboxEvent> findTop50ByStatusAndNextRetryAtLessThanEqualOrderByOutboxIdAsc(
            OutboxStatus status, LocalDateTime now);
}
