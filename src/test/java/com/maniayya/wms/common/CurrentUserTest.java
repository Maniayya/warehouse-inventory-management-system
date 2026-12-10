package com.maniayya.wms.common;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

class CurrentUserTest {

    @AfterEach
    void clearLogin() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void nobodyLoggedInMeansSystem() {
        assertThat(CurrentUser.name()).isEqualTo("system");
    }

    @Test
    void anonymousMeansSystem() {
        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken("key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertThat(CurrentUser.name()).isEqualTo("system");
    }

    @Test
    void loggedInUserIsReturnedByName() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("maya", "n/a", "ROLE_MANAGER"));
        assertThat(CurrentUser.name()).isEqualTo("maya");
    }
}
