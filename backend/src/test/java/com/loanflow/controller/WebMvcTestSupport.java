package com.loanflow.controller;

import com.loanflow.entity.Role;
import com.loanflow.security.UserPrincipal;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

/** Authenticates a MockMvc request as a {@link UserPrincipal}, the type our controllers expect. */
final class WebMvcTestSupport {

    private WebMvcTestSupport() {
    }

    static RequestPostProcessor as(Role role) {
        UserPrincipal principal = new UserPrincipal(role.ordinal() + 1L, role.name().toLowerCase() + "@test.in",
                "Test " + role, role, "", true);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
