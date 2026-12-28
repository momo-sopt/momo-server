package com.momo.server.domain.member.entity;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class MemberTest {

    @Test
    void assignsOneOfTheAvailableImagesAtRegistration() {
        Member member = new Member(1L, "설레는 고래", 3);
        short image = member.getProfileImageId();
        assertThat(image).isBetween((short) 1, (short) 3);
        assertThat(member.getProfileImageId()).isEqualTo(image);
        assertThat(new Member(2L, "작은 별", 1).getProfileImageId()).isEqualTo((short) 1);
    }

    @Test
    void rejectsInvalidNicknamesAndImageCounts() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Member(1L, "   ", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Member(1L, "\t", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Member(1L, "\n\u3000", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Member(1L, "일이삼사오육칠", 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Member(1L, "맑은 달", 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new Member(1L, "맑은 달", 32768));
    }
}
