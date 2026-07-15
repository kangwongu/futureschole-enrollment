package com.study.futureschole.user.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {

    @Test
    void create로_생성하면_CREATOR와_CLASSMATE_각각_name과_role이_그대로_반영된다() {
        // given & when
        User creator = User.create("김강사", UserRole.CREATOR);
        User classmate = User.create("이수강", UserRole.CLASSMATE);

        // then
        assertThat(creator.getName()).isEqualTo("김강사");
        assertThat(creator.getRole()).isEqualTo(UserRole.CREATOR);
        assertThat(classmate.getName()).isEqualTo("이수강");
        assertThat(classmate.getRole()).isEqualTo(UserRole.CLASSMATE);
    }
}
