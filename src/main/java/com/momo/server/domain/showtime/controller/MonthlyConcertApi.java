package com.momo.server.domain.showtime.controller;

import com.momo.server.domain.showtime.dto.response.MonthlyConcertResponse;
import com.momo.server.domain.showtime.exception.InvalidYearMonthException;
import com.momo.server.domain.showtime.exception.MissingYearMonthException;
import com.momo.server.domain.showtime.exception.SyncNotStartedException;
import com.momo.server.domain.showtime.exception.SyncInProgressException;
import com.momo.server.domain.showtime.exception.SyncFailedException;
import com.momo.server.global.annotation.ApiExceptions;
import com.momo.server.global.dto.CommonResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "공연")
public interface MonthlyConcertApi {

    @Operation(
            summary = "월별 공연과 회차 조회",
            description = "한국 시간 기준으로 해당 월에 시작하는 회차를 시작 일시 순으로 조회합니다. 취소 회차도 포함합니다."
    )
    @ApiResponse(responseCode = "200", description = "CONCERTS_FOUND · 회차가 없으면 items는 빈 배열입니다.",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "연월 누락 또는 잘못된 연월",
            content = @Content(schema = @Schema(implementation = CommonResponse.class)))
    @ApiExceptions({MissingYearMonthException.class, InvalidYearMonthException.class,
            SyncNotStartedException.class, SyncInProgressException.class, SyncFailedException.class})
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
    CommonResponse<MonthlyConcertResponse> readConcerts(
            @Parameter(name = "yearMonth", description = "조회할 연월 (YYYY-MM)", required = true, example = "2027-01")
            String yearMonth);
}
