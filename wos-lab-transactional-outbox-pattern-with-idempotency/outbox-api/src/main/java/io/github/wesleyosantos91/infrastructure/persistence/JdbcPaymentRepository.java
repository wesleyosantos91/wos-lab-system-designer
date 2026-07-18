package io.github.wesleyosantos91.infrastructure.persistence;

import io.github.wesleyosantos91.domain.model.Payment;
import io.github.wesleyosantos91.domain.repository.PaymentRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;

@Repository
public class JdbcPaymentRepository implements PaymentRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public JdbcPaymentRepository(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void insert(Payment payment) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("id", payment.id())
                .addValue("idempotencyId", payment.idempotencyId())
                .addValue("externalReference", payment.externalReference())
                .addValue("payerAccountId", payment.payerAccountId())
                .addValue("payeeAccountId", payment.payeeAccountId())
                .addValue("amount", payment.amount())
                .addValue("currency", payment.currency().getCurrencyCode())
                .addValue("description", payment.description())
                .addValue("createdAt", Timestamp.from(payment.createdAt()))
                .addValue("updatedAt", Timestamp.from(payment.updatedAt()));
        jdbcTemplate.update("""
                INSERT INTO tb_payments
                    (id, idempotency_id, external_reference, payer_account_id, payee_account_id,
                     amount, currency, status, description, version, created_at, updated_at)
                VALUES
                    (:id, :idempotencyId, :externalReference, :payerAccountId, :payeeAccountId,
                     :amount, :currency, 'PENDING', :description, 0, :createdAt, :updatedAt)
                """, params);
    }
}
