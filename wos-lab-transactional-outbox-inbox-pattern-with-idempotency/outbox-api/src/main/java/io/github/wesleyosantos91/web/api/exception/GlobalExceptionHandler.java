package io.github.wesleyosantos91.web.api.exception;

import io.github.wesleyosantos91.domain.exception.IdempotencyKeyReusedException;
import io.github.wesleyosantos91.domain.exception.IdempotencyPendingTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final URI IDEMPOTENCY_KEY_REUSED_TYPE =
            URI.create("https://example.com/problems/idempotency-key-reused");
    private static final URI PAYMENTS_INSTANCE = URI.create("/v1/payments");

    @ExceptionHandler(IdempotencyKeyReusedException.class)
    public ProblemDetail handleIdempotencyKeyReused(IdempotencyKeyReusedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "A mesma chave foi utilizada com um payload diferente.");
        problem.setType(IDEMPOTENCY_KEY_REUSED_TYPE);
        problem.setTitle("Idempotency-Key reutilizada");
        problem.setInstance(PAYMENTS_INSTANCE);
        return problem;
    }

    @ExceptionHandler(IdempotencyPendingTimeoutException.class)
    public ResponseEntity<ProblemDetail> handleIdempotencyPendingTimeout(IdempotencyPendingTimeoutException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "A requisição concorrente com a mesma Idempotency-Key ainda está sendo processada.");
        problem.setTitle("Processamento concorrente em andamento");
        problem.setInstance(PAYMENTS_INSTANCE);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, "2")
                .body(problem);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Payload inválido.");
        problem.setProperty("violations", ex.getBindingResult().getFieldErrors().stream()
                .map(error -> Map.of("field", error.getField(), "message", String.valueOf(error.getDefaultMessage())))
                .toList());
        return problem;
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ProblemDetail handleMissingHeader(MissingRequestHeaderException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Header obrigatório ausente: " + ex.getHeaderName());
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleGeneric(Exception ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Erro interno ao processar a requisição.");
    }
}
