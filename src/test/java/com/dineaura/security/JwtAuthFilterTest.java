package com.dineaura.security;

import com.dineaura.config.AppProperties;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.dineaura.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** SPEC WF1: BR1-7 va BR1-11 o phia access token (AC1-4: token cu o may B nhan 401 sau khi doi mat khau o may A). */
class JwtAuthFilterTest {
    private static final String ID = "6748762d9758a962e4dfbd81";

    private final JwtService jwt = new JwtService(new AppProperties(
            new AppProperties.Jwt("0123456789abcdef0123456789abcdef", Duration.ofHours(24), Duration.ofDays(30)),
            new AppProperties.Cors(List.of())));
    private final UserRepository users = mock(UserRepository.class);
    private final JwtAuthFilter filter = new JwtAuthFilter(jwt, users, new ObjectMapper(),
            mock(HandlerExceptionResolver.class));
    private User user;

    @BeforeEach
    void givenAnActiveManager() {
        user = new User();
        user.setId(ID);
        user.setEmail("manager@dineaura.vn");
        user.setRole(Role.MANAGER);
        user.setStatus(User.STATUS_ACTIVE);
        when(users.findById(ID)).thenReturn(Optional.of(user));
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private record Result(MockHttpServletResponse response, MockFilterChain chain) {
        boolean reachedController() {
            return chain.getRequest() != null;
        }
    }

    private Result call(String token) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users/me");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return new Result(response, chain);
    }

    @Test
    void validTokenAuthenticatesTheCaller() throws Exception {
        Result r = call(jwt.accessToken(user));

        assertThat(r.reachedController()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal())
                .isInstanceOfSatisfying(AuthUser.class, p -> assertThat(p.id()).isEqualTo(ID));
    }

    @Test
    void tokenIssuedBeforeTokensValidAfterGets401TokenRevoked() throws Exception {
        String token = jwt.accessToken(user);
        user.setTokensValidAfter(Instant.now().plusSeconds(5));

        Result r = call(token);

        assertThat(r.response().getStatus()).isEqualTo(401);
        assertThat(r.response().getContentAsString()).contains("TOKEN_REVOKED");
        assertThat(r.reachedController()).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void accountBannedAfterTheTokenWasIssuedIsRejectedWith403() throws Exception {
        String token = jwt.accessToken(user);
        user.setStatus(User.STATUS_BANNED);

        Result r = call(token);

        assertThat(r.response().getStatus()).isEqualTo(403);
        assertThat(r.response().getContentAsString()).contains("ACCOUNT_BANNED");
        assertThat(r.reachedController()).isFalse();
    }

    @Test
    void refreshTokenIsNotAcceptedAsAnAccessToken() throws Exception {
        Result r = call(jwt.refreshToken(user));

        assertThat(r.response().getStatus()).isEqualTo(401);
        assertThat(r.response().getContentAsString()).contains("INVALID_TOKEN");
    }
}
