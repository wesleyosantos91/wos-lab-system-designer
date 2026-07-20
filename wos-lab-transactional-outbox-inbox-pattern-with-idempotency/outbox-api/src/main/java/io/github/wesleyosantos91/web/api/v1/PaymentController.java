package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.application.command.CreatePaymentCommand;
import io.github.wesleyosantos91.application.service.IdempotencyOutcome;
import io.github.wesleyosantos91.application.service.PaymentService;
import io.github.wesleyosantos91.domain.exception.IdempotencyKeyReusedException;
import io.github.wesleyosantos91.web.api.mapper.PaymentApiMapper;
import io.github.wesleyosantos91.web.api.request.CreatePaymentRequest;
import io.github.wesleyosantos91.web.api.response.PaymentResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final PaymentApiMapper paymentApiMapper;

    public PaymentController(PaymentService paymentService, PaymentApiMapper paymentApiMapper) {
        this.paymentService = paymentService;
        this.paymentApiMapper = paymentApiMapper;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> create(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestHeader("X-Client-Id") String clientId,
            @Valid @RequestBody CreatePaymentRequest request) {
        CreatePaymentCommand command = paymentApiMapper.toCommand(request, clientId, idempotencyKey);
        IdempotencyOutcome outcome = paymentService.createPayment(command);
        return switch (outcome) {
            case IdempotencyOutcome.Fresh fresh ->
                    ResponseEntity.status(fresh.httpStatus()).body(paymentApiMapper.toResponse(fresh.result()));
            case IdempotencyOutcome.Replayed replayed ->
                    ResponseEntity.status(replayed.httpStatus()).body(paymentApiMapper.toResponse(replayed.result()));
            case IdempotencyOutcome.Conflicted conflicted -> throw new IdempotencyKeyReusedException(
                    conflicted.clientId(), conflicted.operation(), conflicted.idempotencyKey());
        };
    }
}
