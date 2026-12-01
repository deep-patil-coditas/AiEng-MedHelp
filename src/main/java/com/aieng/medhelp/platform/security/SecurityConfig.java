package com.aieng.medhelp.platform.security;

import com.aieng.medhelp.platform.config.MedHelpProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/** HTTP Basic, stateless, CSRF off, role rules for /api/** (PLAT-S01..S03). */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {

    static final String DOCTOR = "DOCTOR";
    static final String ADMIN = "ADMIN";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JsonAuthHandlers handlers) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(b -> b.realmName(JsonAuthHandlers.REALM).authenticationEntryPoint(handlers))
                .exceptionHandling(e -> e.authenticationEntryPoint(handlers).accessDeniedHandler(handlers))
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.DELETE, "/api/documents/**").hasRole(ADMIN)
                        .requestMatchers("/api/metrics/**").hasRole(ADMIN)
                        .requestMatchers("/api/**").hasAnyRole(DOCTOR, ADMIN)
                        .anyRequest().denyAll());
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Two in-memory users; fails startup when a password env var is missing (PLAT-S01). */
    @Bean
    UserDetailsService userDetailsService(MedHelpProperties props, PasswordEncoder encoder) {
        String doctor = require(props.security().doctorPassword(), "MEDHELP_DOCTOR_PASSWORD");
        String admin = require(props.security().adminPassword(), "MEDHELP_ADMIN_PASSWORD");
        return new InMemoryUserDetailsManager(
                User.withUsername("doctor").password(encoder.encode(doctor)).roles(DOCTOR).build(),
                User.withUsername("admin").password(encoder.encode(admin)).roles(ADMIN).build());
    }

    private static String require(String value, String envVar) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(envVar + " is not set");
        }
        return value;
    }
}
