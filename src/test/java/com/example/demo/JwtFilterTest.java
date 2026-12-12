package com.example.demo;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void verifiedJwtRoleBecomesASpringSecurityAuthority() throws ServletException, IOException {
        JwtService jwt = new JwtService(
                "test-secret-with-at-least-32-characters-long",
                60_000
        );
        String token = jwt.generate("admin", "ADMIN");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);

        new JwtFilter(jwt).doFilter(
                request,
                new MockHttpServletResponse(),
                new MockFilterChain()
        );

        String authorities = SecurityContextHolder.getContext()
                .getAuthentication()
                .getAuthorities()
                .stream()
                .map(Object::toString)
                .collect(Collectors.joining(","));
        assertTrue(authorities.contains("ROLE_ADMIN"));
    }
}
