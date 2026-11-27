package com.medFlow.MedFlow.controller;

import com.medFlow.MedFlow.dto.LoginRequestDTO;
import com.medFlow.MedFlow.dto.LoginResponseDTO;
import com.medFlow.MedFlow.dto.RegistroMedicoDTO;
import com.medFlow.MedFlow.dto.RegistroPacienteDTO;
import com.medFlow.MedFlow.dto.UsuarioResponseDTO;
import com.medFlow.MedFlow.security.AuthenticatedUser;
import com.medFlow.MedFlow.security.AutorizacaoService;
import com.medFlow.MedFlow.service.AuthService;
import com.medFlow.MedFlow.service.UsuarioService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final AutorizacaoService autorizacaoService;
    private final UsuarioService usuarioService;

    @PostMapping("/login")
    public ResponseEntity<LoginResponseDTO> login(
            @Valid @RequestBody LoginRequestDTO dto,
            HttpServletRequest request) {
        return ResponseEntity.ok(authService.autenticar(dto, request));
    }

    @PostMapping("/registro/paciente")
    public ResponseEntity<LoginResponseDTO> registrarPaciente(
            @Valid @RequestBody RegistroPacienteDTO dto,
            HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.cadastrarPaciente(dto, request));
    }

    @PostMapping("/registro/medico")
    public ResponseEntity<LoginResponseDTO> registrarMedico(
            @Valid @RequestBody RegistroMedicoDTO dto,
            HttpServletRequest request) {
        autorizacaoService.exigirClinica(request, "Medico", null);
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.cadastrarMedico(dto, request));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request) {
        AuthenticatedUser user = autorizacaoService.usuarioAtual();
        authService.logout(user, request);
        return ResponseEntity.ok(Map.of("message", "Sessão encerrada com sucesso."));
    }

    @GetMapping("/me")
    public ResponseEntity<UsuarioResponseDTO> me() {
        AuthenticatedUser user = autorizacaoService.usuarioAtual();
        return ResponseEntity.ok(UsuarioResponseDTO.from(usuarioService.buscarPorId(user.usuarioId())));
    }
}
