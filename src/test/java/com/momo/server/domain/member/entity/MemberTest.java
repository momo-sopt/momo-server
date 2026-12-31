package com.momo.server.domain.member.entity;

import com.momo.server.domain.member.exception.InvalidNicknameException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemberTest {

    @Test
    void assignsOneOfTheAvailableImagesAtRegistration() {
        Member member = new Member(1L, "설레는 고래", 3);
        short image = member.getProfileImageId();
        assertThat(image).isBetween((short) 1, (short) 3);
        assertThat(member.getProfileImageId()).isEqualTo(image);
        assertThat(new Member(2L, "작은 별", 1).getProfileImageId()).isEqualTo((short) 1);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\t", "\n\u3000", "\u200B", "\u00A0", " \u200B\t\u00A0", "일이삼사오육칠",
            " 민지", "민지 ", "\t민지", "민지\u3000", "\u200B민지", "민지\u00A0"})
    void rejectsInvalidNicknames(String nickname) {
        assertThatThrownBy(() -> new Member(1L, nickname, 1)).isInstanceOf(InvalidNicknameException.class);
    }

    @Test
    void countsInternalSpacesAndSupplementaryCharactersAsOneCodePointEach() {
        String nickname = "🌙 작은 별";
        assertThat(new Member(1L, nickname, 1).getNickname()).isEqualTo(nickname);
    }

    @Test
    void rejectsInvalidImageCounts() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Member(1L, "맑은 달", 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new Member(1L, "맑은 달", 32768));
    }
}
