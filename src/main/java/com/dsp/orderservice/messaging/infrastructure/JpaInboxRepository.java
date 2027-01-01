package com.dsp.orderservice.messaging.infrastructure;

import com.dsp.orderservice.messaging.event.InboxRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaInboxRepository implements InboxRepository {

    private final EntityManager entityManager;

    JpaInboxRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public boolean markProcessed(UUID messageId, Instant processedAt) {
        return entityManager.createNativeQuery(
                        "insert into inbox_message (message_id, processed_at) values (:messageId, :processedAt) "
                                + "on conflict (message_id) do nothing")
                .setParameter("messageId", messageId)
                .setParameter("processedAt", processedAt)
                .executeUpdate() == 1;
    }
}
