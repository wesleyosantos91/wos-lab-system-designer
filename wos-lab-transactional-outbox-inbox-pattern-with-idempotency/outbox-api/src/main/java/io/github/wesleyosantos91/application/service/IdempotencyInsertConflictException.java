package io.github.wesleyosantos91.application.service;

class IdempotencyInsertConflictException extends RuntimeException {

    IdempotencyInsertConflictException(Throwable cause) {
        super(cause);
    }
}
