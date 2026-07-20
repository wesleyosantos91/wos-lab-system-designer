package io.github.wesleyosantos91.infrastructure.persistence;

import io.github.wesleyosantos91.domain.model.InboxMessage;
import io.github.wesleyosantos91.domain.repository.InboxRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;

@Repository
public class JdbcInboxRepository implements InboxRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public JdbcInboxRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean insertIfAbsent(InboxMessage message) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", message.id())
                .addValue("eventId", message.eventId())
                .addValue("aggregateType", message.aggregateType())
                .addValue("aggregateId", message.aggregateId())
                .addValue("eventType", message.eventType())
                .addValue("eventVersion", message.eventVersion())
                .addValue("payload", message.payloadJson())
                .addValue("correlationId", message.correlationId())
                .addValue("causationId", message.causationId())
                .addValue("occurredAt", Timestamp.from(message.occurredAt()))
                .addValue("receivedAt", Timestamp.from(message.receivedAt()));
        int rowsInserted = jdbcTemplate.update("""
                INSERT INTO tb_message_inbox
                    (id, event_id, aggregate_type, aggregate_id, event_type, event_version, payload,
                     correlation_id, causation_id, occurred_at, received_at)
                VALUES
                    (:id, :eventId, :aggregateType, :aggregateId, :eventType, :eventVersion,
                     CAST(:payload AS JSONB), :correlationId, :causationId, :occurredAt, :receivedAt)
                ON CONFLICT (event_id) DO NOTHING
                """, params);
        return rowsInserted == 1;
    }
}
