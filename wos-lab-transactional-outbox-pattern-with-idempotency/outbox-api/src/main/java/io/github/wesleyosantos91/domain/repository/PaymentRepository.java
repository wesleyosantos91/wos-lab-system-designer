package io.github.wesleyosantos91.domain.repository;

import io.github.wesleyosantos91.domain.model.Payment;

public interface PaymentRepository {

    void insert(Payment payment);
}
