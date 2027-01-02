package com.momo.server.domain.party.controller;

import com.momo.server.domain.party.dto.response.PartyListResponse;
import com.momo.server.domain.party.exception.InvalidPartyPageException;
import com.momo.server.domain.party.exception.InvalidPartyPageSizeException;
import com.momo.server.domain.party.exception.InvalidPartyQueryException;
import com.momo.server.domain.party.exception.UnauthorizedPartyRequestException;
import com.momo.server.domain.party.exception.ShowtimeNotFoundException;
import com.momo.server.global.annotation.ApiExceptions;
import com.momo.server.global.dto.CommonResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.security.Principal;

@Tag(name = "귀가팟")
public interface PartyListApi {

    @Operation(summary = "회차와 방향별 팟 목록 조회",
            description = "공개 API입니다. 인증된 회원에게는 본인 팟과 생성·참여 가능 여부를 반환합니다.")
    @ApiResponse(responseCode = "200", description = "PARTIES_FOUND · 조회 결과가 없으면 빈 배열",
            useReturnTypeSchema = true)
    @ApiExceptions({InvalidPartyQueryException.class, InvalidPartyPageException.class,
            InvalidPartyPageSizeException.class, UnauthorizedPartyRequestException.class, ShowtimeNotFoundException.class})
    @ApiResponse(responseCode = "503", description = "일시적인 서비스 장애",
            content = @Content(schema = @Schema(implementation = CommonResponse.class),
                    examples = @ExampleObject(value = """
                            {"status":503,"code":"SERVICE_UNAVAILABLE","message":"일시적으로 서비스를 이용할 수 없습니다.","data":null}
                            """)))
    @ApiResponse(responseCode = "500", description = "예상하지 못한 서버 오류",
            content = @Content(schema = @Schema(implementation = CommonResponse.class),
                    examples = @ExampleObject(value = """
                            {"status":500,"code":"INTERNAL_SERVER_ERROR","message":"오류가 발생했습니다. 다시 시도해 주세요.","data":null}
                            """)))
    CommonResponse<PartyListResponse> readParties(
            @Parameter(name = "showtimeId", required = true, example = "102", schema = @Schema(type = "integer", format = "int64")) String showtimeId,
            @Parameter(name = "direction", required = true, example = "FROM_VENUE",
                    schema = @Schema(allowableValues = {"TO_VENUE", "FROM_VENUE"})) String direction,
            @Parameter(name = "page", example = "1", schema = @Schema(type = "integer", minimum = "1", defaultValue = "1")) String page,
            @Parameter(name = "size", example = "20", schema = @Schema(type = "integer", minimum = "1", maximum = "100", defaultValue = "20")) String size,
            @Parameter(hidden = true) Principal principal,
            @Parameter(hidden = true) String authorization);
}