package io.github.wesleyosantos91.core.mapper;

import io.github.wesleyosantos91.domain.model.OutboxRecord;
import io.github.wesleyosantos91.shared.event.OutboxEventEnvelope;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.Map;

@Mapper(componentModel = "spring")
public interface OutboxEventMapper {

    @Mapping(target = "eventId", source = "record.id")
    @Mapping(target = "payload", source = "payload")
    OutboxEventEnvelope toEnvelope(OutboxRecord record, Map<String, Object> payload);
}
