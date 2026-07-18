package io.github.wesleyosantos91.infrastructure.persistence;

import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.domain.repository.OutboxRepository;
import io.github.wesleyosantos91.shared.outbox.OutboxStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcOutboxRepository implements OutboxRepository {

    private static final RowMapper<OutboxRecord> CLAIMED_ROW_MAPPER = (rs, rowNum) -> new OutboxRecord(
            rs.getObject("id", UUID.class),
            rs.getString("aggregate_type"),
            rs.getObject("aggregate_id", UUID.class),
            rs.getString("event_type"),
            rs.getInt("event_version"),
            rs.getString("payload"),
            rs.getString("headers"),
            OutboxStatus.PROCESSING,
            rs.getInt("attempts"),
            rs.getTimestamp("occurred_at").toInstant(),
            rs.getTimestamp("available_at").toInstant(),
            rs.getString("correlation_id"),
            rs.getString("causation_id"),
            rs.getString("trace_id"));

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public JdbcOutboxRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<OutboxRecord> claimBatch(int batchSize, int maxAttempts, String instanceId) {
        MapSqlParameterSource selectParams = new MapSqlParameterSource()
                .addValue("maxAttempts", maxAttempts)
                .addValue("batchSize", batchSize);
        List<UUID> candidateIds = jdbcTemplate.query("""
                SELECT id FROM tb_message_outbox
                WHERE status IN ('PENDING','FAILED')
                  AND attempts < :maxAttempts
                  AND available_at <= CURRENT_TIMESTAMP
                ORDER BY occurred_at
                FOR UPDATE SKIP LOCKED
                LIMIT :batchSize
                """, selectParams, (rs, rowNum) -> rs.getObject("id", UUID.class));

        if (candidateIds.isEmpty()) {
            return List.of();
        }

        MapSqlParameterSource updateParams = new MapSqlParameterSource()
                .addValue("ids", candidateIds)
                .addValue("instanceId", instanceId);
        return jdbcTemplate.query("""
                UPDATE tb_message_outbox
                SET status = 'PROCESSING', locked_at = CURRENT_TIMESTAMP, locked_by = :instanceId, attempts = attempts + 1
                WHERE id IN (:ids)
                RETURNING id, aggregate_type, aggregate_id, event_type, event_version, payload, headers,
                          attempts, occurred_at, available_at, correlation_id, causation_id, trace_id
                """, updateParams, CLAIMED_ROW_MAPPER);
    }

    @Override
    public void markPublished(UUID id, Instant publishedAt) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("publishedAt", Timestamp.from(publishedAt));
        jdbcTemplate.update("""
                UPDATE tb_message_outbox SET status = 'PUBLISHED', published_at = :publishedAt WHERE id = :id
                """, params);
    }

    @Override
    public void markFailed(UUID id, String lastError, Instant nextAvailableAt) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("lastError", lastError)
                .addValue("availableAt", Timestamp.from(nextAvailableAt));
        jdbcTemplate.update("""
                UPDATE tb_message_outbox
                SET status = 'FAILED', last_error = :lastError, available_at = :availableAt
                WHERE id = :id
                """, params);
    }

    @Override
    public int recoverStuckLocks(Instant lockedBefore) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("lockedBefore", Timestamp.from(lockedBefore));
        return jdbcTemplate.update("""
                UPDATE tb_message_outbox
                SET status = 'PENDING', locked_at = NULL, locked_by = NULL
                WHERE status = 'PROCESSING' AND locked_at < :lockedBefore
                """, params);
    }

    @Override
    public Optional<Instant> oldestPendingOrFailedOccurredAt() {
        Timestamp oldest = jdbcTemplate.queryForObject("""
                SELECT MIN(occurred_at) FROM tb_message_outbox WHERE status IN ('PENDING','FAILED')
                """, new MapSqlParameterSource(), Timestamp.class);
        return Optional.ofNullable(oldest).map(Timestamp::toInstant);
    }
}
