package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.web.api.request.CreatePaymentRequest;
import io.github.wesleyosantos91.web.api.response.PaymentResponse;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentIdempotencyConcurrencyIT extends AbstractPaymentApiIT {

    private static final int CONCURRENT_REQUESTS = 20;

    @Test
    void concurrentIdenticalRequestsResultInExactlyOnePaymentAndOutboxRow() throws Exception {
        CreatePaymentRequest request = samplePaymentRequest();
        String idempotencyKey = "idem-key-concurrent";

        ExecutorService executor = Executors.newFixedThreadPool(CONCURRENT_REQUESTS);
        CyclicBarrier barrier = new CyclicBarrier(CONCURRENT_REQUESTS);
        try {
            List<Callable<PaymentResponse>> tasks = new ArrayList<>();
            for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
                tasks.add(() -> {
                    barrier.await();
                    MvcResult result = postPayment(request, idempotencyKey, "client-test")
                            .andExpect(status().isCreated())
                            .andReturn();
                    return readPaymentResponse(result);
                });
            }

            List<Future<PaymentResponse>> futures = executor.invokeAll(tasks);
            List<PaymentResponse> responses = new ArrayList<>();
            for (Future<PaymentResponse> future : futures) {
                responses.add(future.get());
            }

            assertThat(responses).hasSize(CONCURRENT_REQUESTS);
            UUID firstPaymentId = responses.get(0).paymentId();
            assertThat(responses).extracting(PaymentResponse::paymentId).containsOnly(firstPaymentId);

            assertThat(countRows("tb_idempotency")).isEqualTo(1);
            assertThat(countRows("tb_payments")).isEqualTo(1);
            assertThat(countRows("tb_message_outbox")).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }
}
