package com.momo.server.domain.showtime.controller;

import com.momo.server.domain.showtime.code.ShowtimeSuccessCode;
import com.momo.server.domain.showtime.dto.request.MonthlyConcertRequest;
import com.momo.server.domain.showtime.dto.response.MonthlyConcertResponse;
import com.momo.server.domain.showtime.service.MonthlyConcertService;
import com.momo.server.global.dto.CommonResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MonthlyConcertController implements MonthlyConcertApi {

    private final MonthlyConcertService monthlyConcertService;

    @Override
    @GetMapping(value = "/v1/concerts", produces = MediaType.APPLICATION_JSON_VALUE)
    public CommonResponse<MonthlyConcertResponse> readConcerts(
            @RequestParam(name = "yearMonth", required = false) String yearMonth) {
        MonthlyConcertRequest request = new MonthlyConcertRequest(yearMonth);
        return CommonResponse.success(ShowtimeSuccessCode.CONCERTS_FOUND,
                monthlyConcertService.readConcerts(request.parseYearMonth()));
    }
}
