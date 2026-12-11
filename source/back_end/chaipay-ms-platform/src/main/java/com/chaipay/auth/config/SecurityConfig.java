package com.chaipay.auth.config;

import com.chaipay.auth.security.JwtAuthenticationFilter;
import com.chaipay.common.base.ApiResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;

/**
 * 运营台安全链：无状态 JWT，不建 Session。
 *
 * <p>白名单分三组，前提不同：
 * <ul>
 *   <li>登录入口：登录前没有令牌，只能匿名；验证码必须一起放行，否则登录页拿不到图。</li>
 *   <li>开放平台 /openapi/**：调用方是商户服务器，身份由 RSA2 验签证明，不走运营台令牌。</li>
 *   <li>支付结果回调 /api/chaipay/notify：渠道服务器推送，端点内验签。</li>
 * </ul>
 * 其余一律要求已登录。401 与 403 都按 ApiResult 结构写回，前端按 code 分流。
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] WHITE_LIST = {
            "/api/auth/login",
            "/api/auth/captcha",
            "/openapi/**",
            "/api/chaipay/notify",
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs/**",
            "/error",
            "/actuator/**"
    };

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ObjectMapper objectMapper;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter, ObjectMapper objectMapper) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.objectMapper = objectMapper;
    }

    /**
     * 安全规则：放行登录与验证码，其余接口要求已认证。
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(WHITE_LIST).permitAll()
                        // 交易发起只走 /openapi，运营台下单入口已下线；这条必须排在 /** 之前才生效
                        .requestMatchers(HttpMethod.POST, "/api/payments").denyAll()
                        // 业务写操作按权限点收口，读接口只要登录即可（行级数据权限在服务层）
                        .requestMatchers(HttpMethod.POST, "/api/payments/*/refund").hasAuthority("refund:create")
                        .requestMatchers(HttpMethod.POST, "/api/payments/**").hasAuthority("payment:operate")
                        .requestMatchers(HttpMethod.PATCH, "/api/merchants/**").hasAuthority("merchant:edit")
                        .requestMatchers(HttpMethod.POST, "/api/merchants").hasAuthority("merchant:create")
                        .requestMatchers(HttpMethod.POST, "/api/merchants/rate-changes/*/approve",
                                "/api/merchants/rate-changes/*/reject").hasAuthority("merchant:rate:approve")
                        .requestMatchers(HttpMethod.POST, "/api/merchants/*/rate-changes").hasAuthority("merchant:edit")
                        .requestMatchers(HttpMethod.PATCH, "/api/channels/**").hasAuthority("channel:edit")
                        .requestMatchers(HttpMethod.POST, "/api/settlements/run").hasAuthority("settlement:run")
                        .requestMatchers(HttpMethod.POST, "/api/settlements/payout").hasAuthority("settlement:payout")
                        .requestMatchers(HttpMethod.POST, "/api/settlements/payout-orders/**").hasAuthority("settlement:payout")
                        .requestMatchers(HttpMethod.POST, "/api/settlements/schedules/**").hasAuthority("settlement:run")
                        // 保证金释放会动商户可打款余额，按资金岗权限收口
                        .requestMatchers(HttpMethod.POST, "/api/settlements/reserves/**").hasAuthority("settlement:payout")
                        .requestMatchers(HttpMethod.POST, "/api/risk/rules/**").hasAuthority("risk:rule")
                        .requestMatchers(HttpMethod.POST, "/api/reports/generate").hasAuthority("report:export")
                        .requestMatchers(HttpMethod.POST, "/api/recon/run").hasAuthority("recon:run")
                        .requestMatchers(HttpMethod.POST, "/api/recon/*/resolve").hasAuthority("recon:resolve")
                        .requestMatchers(HttpMethod.POST, "/api/disputes/**").hasAuthority("dispute:operate")
                        .requestMatchers(HttpMethod.POST, "/api/fx/quotes").hasAuthority("fx:quote")
                        .requestMatchers(HttpMethod.POST, "/api/chaipay/accounts/**").hasAuthority("account:operate")
                        .requestMatchers(HttpMethod.POST, "/api/chaipay/account-tools/**").hasAuthority("account:operate")
                        .requestMatchers(HttpMethod.POST, "/api/chaipay/recharges/**").hasAuthority("account:operate")
                        .requestMatchers(HttpMethod.POST, "/api/chaipay/withdraws/**").hasAuthority("account:operate")
                        .requestMatchers(HttpMethod.POST, "/api/chaipay/precreate").hasAuthority("chaipay:operate")
                        .requestMatchers(HttpMethod.POST, "/api/chaipay/*/close").hasAuthority("chaipay:operate")
                        .requestMatchers(HttpMethod.POST, "/api/chaipay/*/refund").hasAuthority("chaipay:operate")
                        .requestMatchers(HttpMethod.POST, "/api/notify/**").hasAuthority("notify:retry")
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, e) ->
                                writeJson(response, HttpStatus.UNAUTHORIZED, "未登录或登录已过期"))
                        .accessDeniedHandler((request, response, e) ->
                                writeJson(response, HttpStatus.FORBIDDEN, "没有权限执行该操作")))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private void writeJson(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(ApiResult.fail(status.value(), message)));
    }

    /**
     * 口令加密器，统一用 BCrypt。
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 暴露认证管理器给登录逻辑使用。
     */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
