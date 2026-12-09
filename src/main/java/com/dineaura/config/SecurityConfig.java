package com.dineaura.config;

import com.dineaura.dto.response.ApiResponse;
import com.dineaura.security.JwtAuthFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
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

import java.time.Duration;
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
                        // Doi mat khau can dang nhap, phai khai bao TRUOC "/auth/**" (cong khai) ben duoi.
                        .requestMatchers(HttpMethod.POST, "/auth/change-password").authenticated()
                        // Route cong khai. Them duong dan moi vao day neu khong can dang nhap.
                        .requestMatchers("/", "/error", "/auth/**",
                                "/v3/api-docs/**", "/swagger-ui/**", "/api-docs/**", "/api-docs").permitAll()
                        // WF4: API khach tai ban. Route can phien ban do GuestAuthInterceptor kiem tra token guest.
                        .requestMatchers("/api/customer/**").permitAll()
                        // Socket.IO (long-polling + websocket): tu xac thuc bang auth.token trong SocketServer.
                        .requestMatchers("/socket.io/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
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

    /**
     * CORS cho moi route (ke ca /socket.io/ long-polling). Origin lay tu {@code app.cors.allowed-origins}
     * (bien moi truong CORS_ORIGINS, phan tach bang dau phay, ho tro "*" o phan cong: http://localhost:*).
     */
    @Bean
    public CorsConfigurationSource corsSource() {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOriginPatterns(props.cors().allowedOrigins());
        cfg.setAllowedMethods(List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("*"));
        // Trinh duyet chi cho JavaScript doc header tra ve neu duoc liet ke o day. Retry-After la so giay phai
        // cho khi bi gioi han so lan goi / khoa tam tai khoan (429), frontend can doc de dem nguoc.
        cfg.setExposedHeaders(List.of("Retry-After"));
        cfg.setAllowCredentials(true);
        // Trinh duyet nho ket qua preflight 1 gio, do phai gui them 1 request OPTIONS truoc moi POST/PUT.
        cfg.setMaxAge(Duration.ofHours(1));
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
