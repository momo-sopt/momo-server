package com.momo.server.domain.party.dto.request;

import com.momo.server.domain.party.entity.PartyDirection;
import com.momo.server.domain.party.exception.InvalidPartyQueryException;
import com.momo.server.domain.party.exception.InvalidPartyPageException;
import com.momo.server.domain.party.exception.InvalidPartyPageSizeException;

public record PartyListRequest(long showtimeId, PartyDirection direction, int page, int size) {

    public static PartyListRequest of(String showtimeId, String direction, String page, String size) {
        long parsedId;
        PartyDirection parsedDirection;
        try {
            parsedId = Long.parseLong(showtimeId);
            parsedDirection = PartyDirection.valueOf(direction);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new InvalidPartyQueryException();
        }
        if (parsedId <= 0) {
            throw new InvalidPartyQueryException();
        }

        int parsedPage;
        try {
            parsedPage = Integer.parseInt(page);
        } catch (NumberFormatException e) {
            throw new InvalidPartyPageException();
        }
        if (parsedPage < 1) {
            throw new InvalidPartyPageException();
        }

        int parsedSize;
        try {
            parsedSize = Integer.parseInt(size);
        } catch (NumberFormatException e) {
            throw new InvalidPartyPageSizeException();
        }
        if (parsedSize < 1 || parsedSize > 100) {
            throw new InvalidPartyPageSizeException();
        }
        if ((parsedPage - 1L) * parsedSize > Integer.MAX_VALUE) {
            throw new InvalidPartyPageException();
        }
        return new PartyListRequest(parsedId, parsedDirection, parsedPage, parsedSize);
    }
}