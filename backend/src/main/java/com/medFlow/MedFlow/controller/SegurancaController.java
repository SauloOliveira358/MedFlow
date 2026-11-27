package com.medFlow.MedFlow.controller;

import com.medFlow.MedFlow.dto.AlertaSegurancaDTO;
import com.medFlow.MedFlow.dto.AuditoriaEventoDTO;
import com.medFlow.MedFlow.dto.UsuarioResponseDTO;
import com.medFlow.MedFlow.exception.RecursoNaoEncontradoException;
import com.medFlow.MedFlow.exception.RegraNegocioException;
import com.medFlow.MedFlow.model.Usuario;
import com.medFlow.MedFlow.repository.UsuarioRepository;
import com.medFlow.MedFlow.security.AuthenticatedUser;
import com.medFlow.MedFlow.security.AutorizacaoService;
import com.medFlow.MedFlow.security.JwtTokenService;
import com.medFlow.MedFlow.service.AuditoriaSegurancaService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Endpoints administrativos de Segurança, Auditoria e Resposta a Incidentes (Etapas 6 e 7 - Módulo 4).
 * Acesso restrito exclusivamente ao perfil clínica/admin.
 */
@RestController
@RequestMapping("/api/seguranca")
@RequiredArgsConstructor
public class SegurancaController {

    private final AuditoriaSegurancaService auditoriaSegurancaService;
    private final UsuarioRepository usuarioRepository;
    private final JwtTokenService jwtTokenService;
    private final AutorizacaoService autorizacaoService;

    @GetMapping("/auditoria")
    public ResponseEntity<List<AuditoriaEventoDTO>> listarAuditoria(
            @RequestParam(required = false, defaultValue = "TODOS") String acao,
            @RequestParam(required = false, defaultValue = "100") int limite,
            HttpServletRequest request) {
        autorizacaoService.exigirClinica(request, "Auditoria", null);
        return ResponseEntity.ok(auditoriaSegurancaService.listarEventosRecentes(acao, limite));
    }

    @GetMapping("/alertas")
    public ResponseEntity<List<AlertaSegurancaDTO>> listarAlertas(HttpServletRequest request) {
        autorizacaoService.exigirClinica(request, "Alertas", null);
        return ResponseEntity.ok(auditoriaSegurancaService.listarAlertas());
    }

    @GetMapping("/usuarios")
    public ResponseEntity<List<UsuarioResponseDTO>> listarUsuarios(HttpServletRequest request) {
        autorizacaoService.exigirClinica(request, "Usuario", null);
        return ResponseEntity.ok(usuarioRepository.findAll().stream().map(UsuarioResponseDTO::from).toList());
    }

    @PatchMapping("/usuarios/{id}/suspender")
    public ResponseEntity<UsuarioResponseDTO> suspenderUsuario(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body,
            HttpServletRequest request) {
        AuthenticatedUser admin = autorizacaoService.exigirClinica(request, "Usuario", id);
        if (Objects.equals(admin.usuarioId(), id)) {
            throw new RegraNegocioException("Você não pode suspender a própria conta administrativa em uso.");
        }

        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));
        usuario.setAtivo(false);
        usuario = usuarioRepository.save(usuario);
        jwtTokenService.revogarSessoesUsuario(id);

        String motivo = body != null && body.get("motivo") != null && !body.get("motivo").isBlank()
                ? body.get("motivo")
                : "Suspensão preventiva por incidente de segurança.";

        auditoriaSegurancaService.registrar(
                admin.usuarioId(), admin.email(), admin.perfil(), "CONTA_SUSPENSA", "Usuario", id,
                request, 200, "Conta #" + id + " (" + usuario.getEmail() + ") suspensa e sessões revogadas. Motivo: " + motivo
        );

        return ResponseEntity.ok(UsuarioResponseDTO.from(usuario));
    }

    @PatchMapping("/usuarios/{id}/reativar")
    public ResponseEntity<UsuarioResponseDTO> reativarUsuario(
            @PathVariable Long id,
            HttpServletRequest request) {
        AuthenticatedUser admin = autorizacaoService.exigirClinica(request, "Usuario", id);
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));
        usuario.setAtivo(true);
        usuario = usuarioRepository.save(usuario);

        auditoriaSegurancaService.registrar(
                admin.usuarioId(), admin.email(), admin.perfil(), "CONTA_REATIVADA", "Usuario", id,
                request, 200, "Conta #" + id + " (" + usuario.getEmail() + ") reativada após validação."
        );

        return ResponseEntity.ok(UsuarioResponseDTO.from(usuario));
    }

    @PostMapping("/usuarios/{id}/revogar-sessoes")
    public ResponseEntity<Map<String, String>> revogarSessoes(
            @PathVariable Long id,
            HttpServletRequest request) {
        AuthenticatedUser admin = autorizacaoService.exigirClinica(request, "Usuario", id);
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário não encontrado."));
        jwtTokenService.revogarSessoesUsuario(id);

        auditoriaSegurancaService.registrar(
                admin.usuarioId(), admin.email(), admin.perfil(), "SESSOES_REVOGADAS", "Usuario", id,
                request, 200, "Todas as sessões da conta #" + id + " (" + usuario.getEmail() + ") foram revogadas."
        );

        return ResponseEntity.ok(Map.of("message", "Sessões do usuário revogadas com sucesso."));
    }
}
