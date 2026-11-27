package com.medFlow.MedFlow.security;

import com.medFlow.MedFlow.model.Usuario;
import com.medFlow.MedFlow.repository.UsuarioRepository;
import com.medFlow.MedFlow.service.AuditoriaSegurancaService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Filtro stateless que valida o JWT Bearer enviado no header Authorization,
 * confere no banco se a conta continua ativa e preenche o SecurityContext.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenService jwtTokenService;
    private final UsuarioRepository usuarioRepository;
    private final AuditoriaSegurancaService auditoriaSegurancaService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            Optional<AuthenticatedUser> parsed = jwtTokenService.parseAndValidate(token);

            if (parsed.isPresent()) {
                AuthenticatedUser user = parsed.get();
                Optional<Usuario> usuarioBanco = usuarioRepository.findById(user.usuarioId());

                if (usuarioBanco.isPresent() && Boolean.TRUE.equals(usuarioBanco.get().getAtivo())) {
                    var auth = new UsernamePasswordAuthenticationToken(
                            user,
                            null,
                            List.of(new SimpleGrantedAuthority(user.getRoleAuthority()))
                    );
                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                } else {
                    SecurityContextHolder.clearContext();
                    auditoriaSegurancaService.registrar(
                            user.usuarioId(),
                            user.email(),
                            user.perfil(),
                            "TOKEN_CONTA_SUSPENSA_OU_INEXISTENTE",
                            "Auth",
                            user.usuarioId(),
                            request,
                            HttpServletResponse.SC_UNAUTHORIZED,
                            "Tentativa de uso de token para conta suspensa ou inexistente."
                    );
                }
            } else {
                SecurityContextHolder.clearContext();
                auditoriaSegurancaService.registrar(
                        null,
                        null,
                        null,
                        "TOKEN_INVALIDO_OU_REVOGADO",
                        "Auth",
                        null,
                        request,
                        HttpServletResponse.SC_UNAUTHORIZED,
                        "Token JWT ausente de validade, expirado ou revogado em " + request.getRequestURI()
                );
            }
        }

        filterChain.doFilter(request, response);
    }
}
