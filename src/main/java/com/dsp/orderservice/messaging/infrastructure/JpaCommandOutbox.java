package com.dsp.orderservice.messaging.infrastructure;

import com.dsp.orderservice.messaging.command.CommandEnvelope;
import com.dsp.orderservice.messaging.command.CommandOutbox;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JpaCommandOutbox implements CommandOutbox {

    private final EntityManager entityManager;
    private final JsonMapper jsonMapper;

    JpaCommandOutbox(EntityManager entityManager, JsonMapper jsonMapper) {
        this.entityManager = entityManager;
        this.jsonMapper = jsonMapper;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void append(String topic, String aggregateType, String aggregateId, CommandEnvelope<?> envelope) {
        entityManager.persist(new OutboxMessageEntity(envelope.messageId(), aggregateType, aggregateId,
                envelope.messageType(), topic, jsonMapper.writeValueAsString(envelope), envelope.occurredAt()));
    }
}
