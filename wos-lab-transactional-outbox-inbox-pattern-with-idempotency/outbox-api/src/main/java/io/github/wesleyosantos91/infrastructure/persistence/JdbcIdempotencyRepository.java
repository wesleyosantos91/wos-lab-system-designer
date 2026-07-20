package io.github.wesleyosantos91.infrastructure.persistence;

import io.github.wesleyosantos91.domain.model.IdempotencyRecord;
import io.github.wesleyosantos91.domain.model.IdempotencyStatus;
import io.github.wesleyosantos91.domain.repository.IdempotencyRepository;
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
public class JdbcIdempotencyRepository implements IdempotencyRepository {

    private static final RowMapper<IdempotencyRecord> ROW_MAPPER = (rs, rowNum) -> new IdempotencyRecord(
            rs.getObject("id", UUID.class),
            rs.getString("client_id"),
            rs.getString("operation"),
            rs.getString("idempotency_key"),
            rs.getString("request_hash"),
            IdempotencyStatus.valueOf(rs.getString("status")),
            rs.getObject("resource_id", UUID.class),
            rs.getObject("http_status", Integer.class),
            rs.getString("response_body"),
            rs.getString("error_code"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant(),
            rs.getTimestamp("expires_at").toInstant());

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public JdbcIdempotencyRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void insert(IdempotencyRecord record) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", record.id())
                .addValue("clientId", record.clientId())
                .addValue("operation", record.operation())
                .addValue("idempotencyKey", record.idempotencyKey())
                .addValue("requestHash", record.requestHash())
                .addValue("createdAt", Timestamp.from(record.createdAt()))
                .addValue("updatedAt", Timestamp.from(record.updatedAt()))
                .addValue("expiresAt", Timestamp.from(record.expiresAt()));
        jdbcTemplate.update("""
                INSERT INTO tb_idempotency
                    (id, client_id, operation, idempotency_key, request_hash, status, created_at, updated_at, expires_at)
                VALUES
                    (:id, :clientId, :operation, :idempotencyKey, :requestHash, 'PROCESSING', :createdAt, :updatedAt, :expiresAt)
                """, params);
    }

    @Override
    public Optional<IdempotencyRecord> findByClientOperationKey(String clientId, String operation, String idempotencyKey) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("clientId", clientId)
                .addValue("operation", operation)
                .addValue("idempotencyKey", idempotencyKey);
        List<IdempotencyRecord> results = jdbcTemplate.query("""
                SELECT id, client_id, operation, idempotency_key, request_hash, status,
                       resource_id, http_status, response_body, error_code, created_at, updated_at, expires_at
                FROM tb_idempotency
                WHERE client_id = :clientId AND operation = :operation AND idempotency_key = :idempotencyKey
                """, params, ROW_MAPPER);
        return results.stream().findFirst();
    }

    @Override
    public void markCompleted(UUID id, UUID resourceId, int httpStatus, String responseBodyJson, Instant updatedAt) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("resourceId", resourceId)
                .addValue("httpStatus", httpStatus)
                .addValue("responseBody", responseBodyJson)
                .addValue("updatedAt", Timestamp.from(updatedAt));
        jdbcTemplate.update("""
                UPDATE tb_idempotency
                SET status = 'COMPLETED', resource_id = :resourceId, http_status = :httpStatus,
                    response_body = CAST(:responseBody AS JSONB), updated_at = :updatedAt
                WHERE id = :id
                """, params);
    }
}
