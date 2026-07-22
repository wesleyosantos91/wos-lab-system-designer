package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.application.service.PaymentService;
import io.github.wesleyosantos91.gateway.http.ChargeResult;
import io.github.wesleyosantos91.web.api.request.PaymentRequest;
import io.github.wesleyosantos91.web.api.response.PaymentResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<PaymentResponse> pay(@Valid @RequestBody PaymentRequest request) {
        ChargeResult result = paymentService.pay(request.chargeId(), request.amount());
        return ResponseEntity.ok(new PaymentResponse(result.chargeId(), result.status(), result.attempt()));
    }
}
