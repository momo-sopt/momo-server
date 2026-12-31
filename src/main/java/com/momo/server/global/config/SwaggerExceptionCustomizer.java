package com.momo.server.global.config;

import com.momo.server.global.annotation.ApiExceptions;
import com.momo.server.global.code.ErrorCode;
import com.momo.server.global.dto.CommonResponse;
import com.momo.server.global.exception.BusinessException;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import java.util.LinkedHashMap;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.properties.SpringDocConfigProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@Component
@RequiredArgsConstructor
@ConditionalOnBooleanProperty(name = "springdoc.api-docs.enabled", matchIfMissing = true)
public class SwaggerExceptionCustomizer implements OperationCustomizer {

    private final ObjectMapper objectMapper;
    private final SpringDocConfigProperties springDoc;

    @Override
    public Operation customize(Operation operation, HandlerMethod handlerMethod) {
        ApiExceptions exceptions = handlerMethod.getMethodAnnotation(ApiExceptions.class);
        if (exceptions == null) {
            return operation;
        }
        if (operation.getResponses() == null) {
            operation.setResponses(new ApiResponses());
        }
        for (Class<? extends BusinessException> type : exceptions.value()) {
            addExample(operation.getResponses(), errorCodeOf(type));
        }
        return operation;
    }

    private ErrorCode errorCodeOf(Class<? extends BusinessException> type) {
        try {
            return type.getConstructor().newInstance().getErrorCode();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("@ApiExceptions 예외의 public 기본 생성자를 확인해 주세요. " + type.getName(), e);
        }
    }

    private void addExample(ApiResponses responses, ErrorCode errorCode) {
        var status = errorCode.getStatus();
        ApiResponse response = responses.computeIfAbsent(Integer.toString(status.value()),
                key -> new ApiResponse().description(status.getReasonPhrase()));
        if (response.get$ref() != null) {
            return;
        }
        if (response.getContent() == null) {
            response.setContent(new Content());
        }
        MediaType json = response.getContent().computeIfAbsent(APPLICATION_JSON_VALUE, key -> new MediaType());
        if (json.getSchema() == null) {
            json.setSchema(ModelConverters.getInstance(springDoc.isOpenapi31())
                    .readAllAsResolvedSchema(CommonResponse.class).schema);
        }
        if (json.getExamples() == null) {
            json.setExamples(new LinkedHashMap<>());
        }
        // OpenAPI의 example과 examples는 함께 쓸 수 없어 기존 단일 예시도 목록에 넣는다.
        if (json.getExample() != null) {
            json.getExamples().putIfAbsent("default", new Example().value(json.getExample()));
            json.setExample(null);
            json.setExampleSetFlag(false);
        }
        json.getExamples().putIfAbsent(errorCode.name(), new Example()
                .value(objectMapper.valueToTree(CommonResponse.error(errorCode))));
    }
}
