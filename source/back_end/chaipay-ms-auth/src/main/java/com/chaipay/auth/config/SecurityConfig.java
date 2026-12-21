package com.chaipay.auth.config;

import com.chaipay.auth.security.JwtAuthenticationFilter;
import com.chaipay.auth.security.LoginUser;
import com.chaipay.common.base.ApiResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authorization.AuthorizationDecision;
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
 *
 * <p>这里只管三件事：放行、拒绝下单、以及「必须是运营台主体」。具体某个动作要哪个权限点，
 * 写在 Controller 方法的 {@code @PreAuthorize} 上——新增接口不用回来改这个文件，
 * 也不会因为漏改配置而把写接口放成登录即可。
 *
 * <p>401 与 403 都按 ApiResult 结构写回，前端按 code 分流。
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
            "/api/channel/chaibank/notify",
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
                        // 登录态自身信息：任何已登录主体都要能取到自己的档案与菜单。
                        // 商户/代理账号没有运营台菜单，进来看到的是空台提示，而不是被 403 挡回登录页。
                        .requestMatchers("/api/auth/info", "/api/auth/menus", "/api/auth/logout",
                                "/api/auth/change-password").authenticated()

                        // 交易发起只走 /openapi，运营台下单入口已下线
                        .requestMatchers(HttpMethod.POST, "/api/payments").denyAll()

                        // 商户自助控制台：只对商户主体开放。
                        // 商户号不认请求参数，一律从令牌里的 subjectNo 取，避免改一个 merchantNo 就跨商户查账。
                        .requestMatchers("/api/mch/**").access((authentication, context) -> new AuthorizationDecision(
                                authentication.get().getPrincipal() instanceof LoginUser loginUser
                                        && "MERCHANT".equals(loginUser.getSubjectType())
                                        && loginUser.getSubjectNo() != null
                                        && !loginUser.getSubjectNo().isBlank()))

                        // 代理服务菜单（运营台视角）：/api/agent/admin/** 是平台运营在看代理发展了多少商户、
                        // 分佣与结算，主体是 PLATFORM，权限点由 Controller 的 @PreAuthorize 管。
                        // 必须排在下面代理自助分支之前，否则会被判成 AGENT 主体才能访问。
                        .requestMatchers("/api/agent/admin/**").access((authentication, context) -> new AuthorizationDecision(
                                authentication.get().getPrincipal() instanceof LoginUser loginUser
                                        && "PLATFORM".equals(loginUser.getSubjectType())))

                        // 代理自助控制台：只对代理主体开放。代理号同样只从令牌取，
                        // 代理之间是竞争关系，不能靠改参数看到别家发展的商户与分佣。
                        .requestMatchers("/api/agent/**").access((authentication, context) -> new AuthorizationDecision(
                                authentication.get().getPrincipal() instanceof LoginUser loginUser
                                        && "AGENT".equals(loginUser.getSubjectType())
                                        && loginUser.getSubjectNo() != null
                                        && !loginUser.getSubjectNo().isBlank()))

                        // 其余写动作的权限点写在 Controller 方法的 @PreAuthorize 上，共 54 处，
                        // 覆盖支付、商户、结算、保证金、对账、风控、拒付、通道、汇率、报表、
                        // 通知、账户、财付宝。这样新增接口只写注解，不用回来改这张表。

                        // 运营台只服务平台主体：商户与代理账号能登录、能取自己的信息，
                        // 但拿不到任何运营台业务接口，避免它们读到别家的交易与资金数据。
                        .anyRequest().access((authentication, context) -> new AuthorizationDecision(
                                authentication.get().getPrincipal() instanceof LoginUser loginUser
                                        && "PLATFORM".equals(loginUser.getSubjectType()))))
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
