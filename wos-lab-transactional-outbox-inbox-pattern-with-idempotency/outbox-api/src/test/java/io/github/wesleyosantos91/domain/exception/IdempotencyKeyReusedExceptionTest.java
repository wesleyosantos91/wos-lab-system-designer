package io.github.wesleyosantos91.domain.exception;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyKeyReusedExceptionTest {

    @Test
    void exposesClientOperationAndIdempotencyKey() {
        IdempotencyKeyReusedException exception =
                new IdempotencyKeyReusedException("client-test", "CREATE_PAYMENT", "idem-key-1");

        assertThat(exception.clientId()).isEqualTo("client-test");
        assertThat(exception.operation()).isEqualTo("CREATE_PAYMENT");
        assertThat(exception.idempotencyKey()).isEqualTo("idem-key-1");
        assertThat(exception.getMessage()).contains("idem-key-1", "CREATE_PAYMENT", "client-test");
    }
}
