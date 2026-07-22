package io.github.wesleyosantos91.web.api.v1;

import io.github.wesleyosantos91.application.service.ChargeAttemptTracker;
import io.github.wesleyosantos91.web.api.request.ChargeRequest;
import io.github.wesleyosantos91.web.api.request.FaultConfigRequest;
import io.github.wesleyosantos91.web.api.response.ChargeResult;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/charges")
public class ChargeController {

    private static final Logger log = LoggerFactory.getLogger(ChargeController.class);

    private final ChargeAttemptTracker tracker;

    public ChargeController(ChargeAttemptTracker tracker) {
        this.tracker = tracker;
    }

    @PutMapping("/{chargeId}/fault")
    public ResponseEntity<Void> configureFault(@PathVariable String chargeId, @Valid @RequestBody FaultConfigRequest request) {
        tracker.configureFault(chargeId, request.failFirstAttempts());
        log.info("Fault configurado chargeId={} failFirstAttempts={}", chargeId, request.failFirstAttempts());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{chargeId}")
    public ResponseEntity<ChargeResult> charge(@PathVariable String chargeId, @Valid @RequestBody ChargeRequest request) {
        int attempt = tracker.registerAttempt(chargeId);
        if (tracker.shouldFail(chargeId, attempt)) {
            log.warn("Falha simulada chargeId={} attempt={} amount={}", chargeId, attempt, request.amount());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new ChargeResult(chargeId, "GATEWAY_UNAVAILABLE", attempt));
        }
        log.info("Cobrança aprovada chargeId={} attempt={} amount={}", chargeId, attempt, request.amount());
        return ResponseEntity.ok(new ChargeResult(chargeId, "APPROVED", attempt));
    }

    @DeleteMapping("/{chargeId}")
    public ResponseEntity<Void> reset(@PathVariable String chargeId) {
        tracker.reset(chargeId);
        return ResponseEntity.noContent().build();
    }
}
