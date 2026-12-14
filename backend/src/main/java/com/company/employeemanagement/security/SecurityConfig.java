package com.company.employeemanagement.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final boolean h2ConsoleEnabled;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            @Value("${spring.h2.console.enabled:false}") boolean h2ConsoleEnabled) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.h2ConsoleEnabled = h2ConsoleEnabled;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll();
                    auth.requestMatchers("/api/auth/login", "/api/auth/logout").permitAll();
                    auth.requestMatchers(HttpMethod.POST, "/api/auth/forgot-password").permitAll();
                    if (h2ConsoleEnabled) {
                        auth.requestMatchers("/h2-console/**").permitAll();
                    }

                    auth.requestMatchers("/api/auth/me").authenticated();
                    auth.requestMatchers(HttpMethod.POST, "/api/auth/change-password").authenticated();

                    auth.requestMatchers(HttpMethod.GET, "/api/departments/**")
                            .hasAnyRole("ADMIN", "MANAGER", "EMPLOYEE");
                    auth.requestMatchers("/api/departments/**").hasRole("ADMIN");

                    auth.requestMatchers(HttpMethod.GET, "/api/positions/**")
                            .hasAnyRole("ADMIN", "MANAGER", "EMPLOYEE");
                    auth.requestMatchers("/api/positions/**").hasRole("ADMIN");

                    auth.requestMatchers(HttpMethod.GET, "/api/employees/me").authenticated();
                    auth.requestMatchers(HttpMethod.PUT, "/api/employees/me").authenticated();
                    auth.requestMatchers(HttpMethod.GET, "/api/employees/admin-accounts").hasRole("ADMIN");
                    auth.requestMatchers(HttpMethod.GET, "/api/employees/export").hasAnyRole("ADMIN", "MANAGER");
                    auth.requestMatchers(HttpMethod.GET, "/api/employees").hasAnyRole("ADMIN", "MANAGER");
                    auth.requestMatchers(HttpMethod.GET, "/api/employees/*").authenticated();
                    auth.requestMatchers(HttpMethod.POST, "/api/employees").hasAnyRole("ADMIN", "MANAGER");
                    auth.requestMatchers(HttpMethod.PUT, "/api/employees/*").hasAnyRole("ADMIN", "MANAGER");
                    auth.requestMatchers(HttpMethod.POST, "/api/employees/*/reset-password").hasRole("ADMIN");
                    auth.requestMatchers(HttpMethod.DELETE, "/api/employees/*").hasRole("ADMIN");

                    auth.requestMatchers(HttpMethod.GET, "/api/attendance/summary").hasAnyRole("ADMIN", "MANAGER");
                    auth.requestMatchers(HttpMethod.PUT, "/api/attendance/manual").hasAnyRole("ADMIN", "MANAGER");
                    auth.requestMatchers("/api/attendance/**").authenticated();

                    auth.requestMatchers(HttpMethod.GET, "/api/leave/me").authenticated();
                    auth.requestMatchers(HttpMethod.GET, "/api/leave").hasAnyRole("ADMIN", "MANAGER");
                    auth.requestMatchers(HttpMethod.PUT, "/api/leave/*/approve", "/api/leave/*/reject", "/api/leave/bulk-approve")
                            .hasAnyRole("ADMIN", "MANAGER");
                    auth.requestMatchers("/api/leave/**").authenticated();

                    auth.requestMatchers(HttpMethod.GET, "/api/holidays/**").authenticated();
                    auth.requestMatchers("/api/holidays/**").hasRole("ADMIN");

                    auth.requestMatchers(HttpMethod.GET, "/api/payroll/me").authenticated();
                    auth.requestMatchers("/api/payroll/**").hasRole("ADMIN");

                    auth.requestMatchers(HttpMethod.GET, "/api/dashboard").authenticated();
                    auth.requestMatchers("/api/notifications/**").authenticated();
                    auth.requestMatchers("/api/import/attendance/**").hasAnyRole("ADMIN", "MANAGER");
                    auth.requestMatchers("/api/import/**").hasRole("ADMIN");
                    auth.requestMatchers("/api/password-reset-requests/**").hasRole("ADMIN");

                    auth.anyRequest().authenticated();
                })
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        if (h2ConsoleEnabled) {
            http.headers(headers -> headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::sameOrigin));
        }

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration)
            throws Exception {
        return configuration.getAuthenticationManager();
    }
}
