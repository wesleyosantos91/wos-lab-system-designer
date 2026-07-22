package io.github.wesleyosantos91.application.service;

import io.github.wesleyosantos91.domain.exception.PaymentGatewayException;
import io.github.wesleyosantos91.gateway.http.ChargeResult;
import io.github.wesleyosantos91.gateway.http.PaymentGatewayClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentGatewayClient paymentGatewayClient;

    private PaymentService paymentService;

    @Test
    void delegatesToGatewayClientAndReturnsItsResult() {
        paymentService = new PaymentService(paymentGatewayClient);
        BigDecimal amount = new BigDecimal("150.75");
        when(paymentGatewayClient.charge("charge-1", amount))
                .thenReturn(new ChargeResult("charge-1", "APPROVED", 1));

        ChargeResult result = paymentService.pay("charge-1", amount);

        assertThat(result.status()).isEqualTo("APPROVED");
        assertThat(result.attempt()).isEqualTo(1);
    }

    @Test
    void propagatesPaymentGatewayExceptionWhenRetriesAreExhausted() {
        paymentService = new PaymentService(paymentGatewayClient);
        BigDecimal amount = new BigDecimal("150.75");
        when(paymentGatewayClient.charge("charge-2", amount))
                .thenThrow(new PaymentGatewayException("gateway indisponível", new RuntimeException()));

        assertThatThrownBy(() -> paymentService.pay("charge-2", amount))
                .isInstanceOf(PaymentGatewayException.class);
    }
}
