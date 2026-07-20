package io.github.wesleyosantos91.domain.repository;

import io.github.wesleyosantos91.domain.model.InboxMessage;

public interface InboxRepository {

    boolean insertIfAbsent(InboxMessage message);
}
