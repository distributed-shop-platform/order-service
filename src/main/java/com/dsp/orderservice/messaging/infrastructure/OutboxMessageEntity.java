package com.dsp.orderservice.messaging.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "outbox_message")
class OutboxMessageEntity {

    @Id
    private UUID id;

    private String aggregatetype;

    private String aggregateid;

    private String type;

    private String destination;

    @JdbcTypeCode(SqlTypes.JSON)
    private String payload;

    @Column(name = "created_at")
    private Instant createdAt;

    protected OutboxMessageEntity() {
    }

    OutboxMessageEntity(UUID id, String aggregatetype, String aggregateid, String type,
                        String destination, String payload, Instant createdAt) {
        this.id = id;
        this.aggregatetype = aggregatetype;
        this.aggregateid = aggregateid;
        this.type = type;
        this.destination = destination;
        this.payload = payload;
        this.createdAt = createdAt;
    }
}
