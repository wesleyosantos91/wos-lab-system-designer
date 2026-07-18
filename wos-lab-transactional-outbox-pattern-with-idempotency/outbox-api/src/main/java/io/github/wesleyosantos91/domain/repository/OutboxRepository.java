package io.github.wesleyosantos91.domain.repository;

import io.github.wesleyosantos91.domain.model.OutboxMessage;

public interface OutboxRepository {

    void insert(OutboxMessage message);
}
