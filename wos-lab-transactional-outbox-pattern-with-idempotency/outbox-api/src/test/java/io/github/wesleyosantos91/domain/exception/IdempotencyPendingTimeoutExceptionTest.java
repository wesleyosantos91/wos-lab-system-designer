package io.github.wesleyosantos91.domain.exception;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyPendingTimeoutExceptionTest {

    @Test
    void exposesClientOperationAndIdempotencyKey() {
        IdempotencyPendingTimeoutException exception =
                new IdempotencyPendingTimeoutException("client-test", "CREATE_PAYMENT", "idem-key-stuck");

        assertThat(exception.clientId()).isEqualTo("client-test");
        assertThat(exception.operation()).isEqualTo("CREATE_PAYMENT");
        assertThat(exception.idempotencyKey()).isEqualTo("idem-key-stuck");
        assertThat(exception.getMessage()).contains("idem-key-stuck");
    }
}
