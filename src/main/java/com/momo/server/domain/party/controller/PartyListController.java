package com.momo.server.domain.party.controller;

import com.momo.server.domain.party.code.PartySuccessCode;
import com.momo.server.domain.party.dto.request.PartyListRequest;
import com.momo.server.domain.party.dto.response.PartyListResponse;
import com.momo.server.domain.party.exception.UnauthorizedPartyRequestException;
import com.momo.server.domain.party.service.PartyListService;
import com.momo.server.global.dto.CommonResponse;
import java.security.Principal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PartyListController implements PartyListApi {

    private final PartyListService partyListService;

    @Override
    @GetMapping(value = "/v1/parties", produces = MediaType.APPLICATION_JSON_VALUE)
    public CommonResponse<PartyListResponse> readParties(
            @RequestParam(name = "showtimeId", required = false) String showtimeId,
            @RequestParam(name = "direction", required = false) String direction,
            @RequestParam(name = "page", required = false, defaultValue = "1") String page,
            @RequestParam(name = "size", required = false, defaultValue = "20") String size,
            Principal principal,
            @RequestHeader(name = "Authorization", required = false) String authorization) {
        PartyListRequest request = PartyListRequest.of(showtimeId, direction, page, size);
        Long memberId = authenticatedMemberId(principal, authorization);
        return CommonResponse.success(PartySuccessCode.PARTIES_FOUND, partyListService.readParties(request, memberId));
    }

    private static Long authenticatedMemberId(Principal principal, String authorization) {
        // 인증 파트가 검증한 Principal만 신뢰한다. 토큰을 직접 파싱하거나 회원 ID 헤더를 신뢰하지 않는다.
        if (principal == null) {
            if (authorization != null) {
                throw new UnauthorizedPartyRequestException();
            }
            return null;
        }
        try {
            long memberId = Long.parseLong(principal.getName());
            if (memberId <= 0) {
                throw new UnauthorizedPartyRequestException();
            }
            return memberId;
        } catch (NumberFormatException e) {
            throw new UnauthorizedPartyRequestException();
        }
    }
}