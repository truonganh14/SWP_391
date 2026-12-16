package com.dineaura.security;

import com.dineaura.common.ApiResponse;
import com.dineaura.config.AppProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {
    private final JwtAuthFilter jwtAuthFilter;
    private final AppProperties props;
    private final ObjectMapper objectMapper;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(c -> c.configurationSource(corsSource()))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Route cong khai. Them duong dan moi vao day neu khong can dang nhap.
                        .requestMatchers("/", "/error", "/auth/**", "/ws/table-status",
                                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                                "/api-docs/**", "/api-docs", "/api-docs.yaml").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/liveness",
                                "/actuator/health/readiness", "/actuator/health/mongo").permitAll()
                        // WF4: API khach tai ban. Route can phien ban do GuestAuthInterceptor kiem tra token guest.
                        .requestMatchers("/api/customer/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/payments/casso/webhook").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/subscriptions/casso/webhook").permitAll()
                        // Socket.IO (long-polling + websocket): tu xac thuc bang auth.token trong SocketServer.
                        .requestMatchers("/socket.io/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/restaurants/bank-account", "/api/restaurants/bank-account/lookup").hasRole("OWNER")
                        .requestMatchers("/api/restaurants/owned/plan-payments").hasRole("OWNER")
                        .requestMatchers(HttpMethod.POST, "/api/restaurants/", "/api/restaurants/owned/trial").hasRole("OWNER")
                        .requestMatchers(HttpMethod.PUT, "/api/restaurants/").hasRole("OWNER")
                        .requestMatchers(HttpMethod.GET, "/api/restaurants/owned", "/api/restaurants/owned/plans").hasRole("OWNER")
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                write(res, HttpStatus.UNAUTHORIZED, "NOT_LOGGED_IN", "Ban chua dang nhap."))
                        .accessDeniedHandler((req, res, ex) ->
                                write(res, HttpStatus.FORBIDDEN, "FORBIDDEN", "Ban khong co quyen truy cap.")))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private void write(jakarta.servlet.http.HttpServletResponse res, HttpStatus status, String code, String msg)
            throws java.io.IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(res.getWriter(), ApiResponse.error(status, code, msg));
    }

    @Bean
    public CorsConfigurationSource corsSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(props.cors().allowedOrigins());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, HttpHeaders.ACCEPT));
        cfg.setAllowCredentials(true);
        cfg.validateAllowCredentials();
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cfg);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // Doc duoc ca hash bcryptjs ($2a$/$2b$) cua backend Express cu.
        return new BCryptPasswordEncoder(10);
    }
}
