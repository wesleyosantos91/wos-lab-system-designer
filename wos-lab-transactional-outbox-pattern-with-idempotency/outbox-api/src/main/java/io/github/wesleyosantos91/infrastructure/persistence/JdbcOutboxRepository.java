package io.github.wesleyosantos91.infrastructure.persistence;

import io.github.wesleyosantos91.domain.model.OutboxMessage;
import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;

@Repository
public class JdbcOutboxRepository implements OutboxRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public JdbcOutboxRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void insert(OutboxMessage message) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", message.id())
                .addValue("aggregateType", message.aggregateType())
                .addValue("aggregateId", message.aggregateId())
                .addValue("eventType", message.eventType())
                .addValue("eventVersion", message.eventVersion())
                .addValue("payload", message.payloadJson())
                .addValue("headers", message.headersJson())
                .addValue("occurredAt", Timestamp.from(message.occurredAt()))
                .addValue("availableAt", Timestamp.from(message.availableAt()))
                .addValue("correlationId", message.correlationId())
                .addValue("causationId", message.causationId())
                .addValue("traceId", message.traceId());
        jdbcTemplate.update("""
                INSERT INTO tb_message_outbox
                    (id, aggregate_type, aggregate_id, event_type, event_version, payload, headers,
                     status, attempts, occurred_at, available_at, correlation_id, causation_id, trace_id)
                VALUES
                    (:id, :aggregateType, :aggregateId, :eventType, :eventVersion,
                     CAST(:payload AS JSONB), CAST(:headers AS JSONB),
                     'PENDING', 0, :occurredAt, :availableAt, :correlationId, :causationId, :traceId)
                """, params);
    }
}
