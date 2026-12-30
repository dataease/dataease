package io.dataease.api.ai.conversation;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.io.IOException;

/** 内部调用，支持登录态和网关认证后的 API Key 身份。只交付本轮正式 SQL 建议，不创建可继续的编辑器会话。 */
@Hidden
public interface AiSqlGenerateApi {
    record Request(@NotBlank @Pattern(regexp = "[1-9][0-9]{0,18}") @Max(Long.MAX_VALUE)
                   @JsonDeserialize(using = Text.class) String datasourceId,
                   @NotBlank @JsonDeserialize(using = Text.class) String question) { }

    // Do not coerce a JSON number (potentially rounded by the caller) into a resource ID.
    final class Text extends JsonDeserializer<String> {
        @Override public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING))
                return (String) context.handleUnexpectedToken(String.class, parser);
            return parser.getText();
        }
    }

    @JsonInclude(JsonInclude.Include.ALWAYS)
    record Response(String status, String executionId, String sql, String sqlValidation) { }

    @PostMapping("/ai/sql/generate")
    Response generate(@Valid @RequestBody Request request);
}
