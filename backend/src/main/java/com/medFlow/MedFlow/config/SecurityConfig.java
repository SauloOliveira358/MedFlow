package com.medFlow.MedFlow.config;

import com.medFlow.MedFlow.security.AuthenticatedUser;
import com.medFlow.MedFlow.security.JwtAuthenticationFilter;
import com.medFlow.MedFlow.service.AuditoriaSegurancaService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final CorsConfigurationSource corsConfigurationSource;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final AuditoriaSegurancaService auditoriaSegurancaService;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource))
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, authException) -> {
                    auditoriaSegurancaService.registrar(
                            null,
                            null,
                            "anonimo",
                            "ACESSO_NAO_AUTENTICADO",
                            "Endpoint",
                            null,
                            request,
                            HttpServletResponse.SC_UNAUTHORIZED,
                            "Requisição sem autenticação válida para " + request.getMethod() + " " + request.getRequestURI()
                    );
                    escreverErroJson(response, HttpServletResponse.SC_UNAUTHORIZED, "Não autenticado",
                            "Autenticação obrigatória. Faça login para continuar.");
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                    AuthenticatedUser user = (auth != null && auth.getPrincipal() instanceof AuthenticatedUser u) ? u : null;
                    auditoriaSegurancaService.registrar(
                            user != null ? user.usuarioId() : null,
                            user != null ? user.email() : null,
                            user != null ? user.perfil() : "anonimo",
                            "ACESSO_NEGADO",
                            "Endpoint",
                            null,
                            request,
                            HttpServletResponse.SC_FORBIDDEN,
                            "Perfil sem permissão para " + request.getMethod() + " " + request.getRequestURI()
                    );
                    escreverErroJson(response, HttpServletResponse.SC_FORBIDDEN, "Acesso negado",
                            "Você não possui permissão para realizar esta operação.");
                })
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/", "/api/status").permitAll()
                .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/registro/paciente").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/especialidades", "/api/medicos/catalogo").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/registro/medico").hasAnyRole("CLINICA", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/medicos").hasAnyRole("CLINICA", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/clinicas").hasAnyRole("CLINICA", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/clinicas/**").hasAnyRole("CLINICA", "ADMIN")
                .requestMatchers("/api/concorrencia/**").hasAnyRole("CLINICA", "ADMIN")
                .requestMatchers("/api/seguranca/**").hasAnyRole("CLINICA", "ADMIN")
                .requestMatchers("/api/prontuarios/**").hasAnyRole("MEDICO", "CLINICA", "ADMIN")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().denyAll()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static void escreverErroJson(HttpServletResponse response, int status, String error, String message) throws java.io.IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        String body = "{\"timestamp\":\"" + OffsetDateTime.now() + "\",\"status\":" + status
                + ",\"error\":\"" + error + "\",\"message\":\"" + message + "\"}";
        response.getWriter().write(body);
    }
}
