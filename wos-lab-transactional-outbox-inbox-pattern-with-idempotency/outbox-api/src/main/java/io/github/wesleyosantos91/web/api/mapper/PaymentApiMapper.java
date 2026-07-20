package io.github.wesleyosantos91.web.api.mapper;

import io.github.wesleyosantos91.application.command.CreatePaymentCommand;
import io.github.wesleyosantos91.application.dto.PaymentResult;
import io.github.wesleyosantos91.web.api.request.CreatePaymentRequest;
import io.github.wesleyosantos91.web.api.response.PaymentResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface PaymentApiMapper {

    @Mapping(target = "clientId", source = "clientId")
    @Mapping(target = "idempotencyKey", source = "idempotencyKey")
    CreatePaymentCommand toCommand(CreatePaymentRequest request, String clientId, String idempotencyKey);

    PaymentResponse toResponse(PaymentResult result);
}
