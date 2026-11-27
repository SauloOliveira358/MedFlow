package com.medFlow.MedFlow.controller;

import com.medFlow.MedFlow.dto.AgendamentoRequestDTO;
import com.medFlow.MedFlow.dto.ConsultaResponseDTO;
import com.medFlow.MedFlow.exception.AcessoNegadoException;
import com.medFlow.MedFlow.repository.ConsultaRepository;
import com.medFlow.MedFlow.security.AuthenticatedUser;
import com.medFlow.MedFlow.security.AutorizacaoService;
import com.medFlow.MedFlow.service.AuditoriaSegurancaService;
import com.medFlow.MedFlow.service.ConsultaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@RestController
@RequestMapping("/api/consultas")
@RequiredArgsConstructor
public class ConsultaController {

    private final ConsultaService consultaService;
    private final ConsultaRepository consultaRepository;
    private final AutorizacaoService autorizacaoService;
    private final AuditoriaSegurancaService auditoriaSegurancaService;

    @GetMapping("/paciente/{pacienteId}")
    public ResponseEntity<List<ConsultaResponseDTO>> listarPorPaciente(
            @PathVariable Long pacienteId,
            HttpServletRequest request) {
        autorizacaoService.exigirPacienteProprioOuClinica(pacienteId, request);
        return ResponseEntity.ok(consultaService.listarPorPaciente(pacienteId));
    }

    @GetMapping("/medico/{medicoId}")
    public ResponseEntity<List<ConsultaResponseDTO>> listarPorMedico(
            @PathVariable Long medicoId,
            HttpServletRequest request) {
        autorizacaoService.exigirMedicoProprioOuClinica(medicoId, request);
        return ResponseEntity.ok(consultaService.listarPorMedico(medicoId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ConsultaResponseDTO> buscarPorId(
            @PathVariable Long id,
            HttpServletRequest request) {
        autorizacaoService.exigirAcessoConsulta(id, consultaRepository, request);
        return ResponseEntity.ok(consultaService.buscarPorId(id));
    }

    @PostMapping
    public ResponseEntity<ConsultaResponseDTO> agendar(
            @Valid @RequestBody AgendamentoRequestDTO consulta,
            HttpServletRequest request) {
        AuthenticatedUser user = autorizacaoService.usuarioAtual();
        if (user.isPaciente() && !Objects.equals(user.pacienteId(), consulta.getPacienteId())) {
            auditoriaSegurancaService.registrar(
                    user.usuarioId(), user.email(), user.perfil(), "ACESSO_NEGADO_IDOR", "Consulta", null,
                    request, 403, "Paciente tentou criar agendamento em nome de outro paciente."
            );
            throw new AcessoNegadoException("Você só pode agendar consultas para a sua própria conta.");
        }
        if (user.isMedico() && !Objects.equals(user.medicoId(), consulta.getMedicoId())) {
            auditoriaSegurancaService.registrar(
                    user.usuarioId(), user.email(), user.perfil(), "ACESSO_NEGADO_IDOR", "Consulta", null,
                    request, 403, "Médico tentou criar agendamento na agenda de outro profissional."
            );
            throw new AcessoNegadoException("Você só pode agendar consultas na sua própria agenda.");
        }

        ConsultaResponseDTO criada = consultaService.agendar(consulta);
        auditoriaSegurancaService.registrar(
                user.usuarioId(), user.email(), user.perfil(), "CONSULTA_AGENDADA", "Consulta", criada.getId(),
                request, 201, "Consulta #" + criada.getId() + " agendada."
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(criada);
    }

    @PutMapping("/{id}")
    public ConsultaResponseDTO reagendar(
            @PathVariable Long id,
            @Valid @RequestBody AgendamentoRequestDTO agendamentoRequest,
            HttpServletRequest request) {
        AuthenticatedUser user = autorizacaoService.usuarioAtual();
        autorizacaoService.exigirAcessoConsulta(id, consultaRepository, request);

        if (user.isPaciente() && !Objects.equals(user.pacienteId(), agendamentoRequest.getPacienteId())) {
            auditoriaSegurancaService.registrar(
                    user.usuarioId(), user.email(), user.perfil(), "ACESSO_NEGADO_IDOR", "Consulta", id,
                    request, 403, "Paciente tentou reagendar informando identificador de outro paciente."
            );
            throw new AcessoNegadoException("Você não pode transferir um agendamento para outro paciente.");
        }

        ConsultaResponseDTO atualizada = consultaService.reagendar(id, agendamentoRequest);
        auditoriaSegurancaService.registrar(
                user.usuarioId(), user.email(), user.perfil(), "CONSULTA_REAGENDADA", "Consulta", atualizada.getId(),
                request, 200, "Consulta #" + id + " reagendada para #" + atualizada.getId() + "."
        );
        return atualizada;
    }

    public record StatusRequest(@jakarta.validation.constraints.NotBlank String status) {}

    @PatchMapping("/{id}/status")
    public ConsultaResponseDTO status(
            @PathVariable Long id,
            @Valid @RequestBody StatusRequest statusRequest,
            HttpServletRequest request) {
        AuthenticatedUser user = autorizacaoService.usuarioAtual();
        autorizacaoService.exigirPermissaoAlterarStatusConsulta(id, consultaRepository, request);
        ConsultaResponseDTO atualizada = consultaService.atualizarStatus(id, statusRequest.status());
        auditoriaSegurancaService.registrar(
                user.usuarioId(), user.email(), user.perfil(), "CONSULTA_STATUS_ALTERADO", "Consulta", id,
                request, 200, "Status da consulta #" + id + " alterado para " + atualizada.getStatus() + "."
        );
        return atualizada;
    }

    @PatchMapping("/{id}/cancelar")
    public ResponseEntity<ConsultaResponseDTO> cancelar(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> payload,
            HttpServletRequest request
    ) {
        AuthenticatedUser user = autorizacaoService.usuarioAtual();
        autorizacaoService.exigirAcessoConsulta(id, consultaRepository, request);
        String motivo = (payload != null && payload.containsKey("motivo")) ? payload.get("motivo") : "Cancelado pelo usuário";
        ConsultaResponseDTO cancelada = consultaService.cancelar(id, motivo);
        auditoriaSegurancaService.registrar(
                user.usuarioId(), user.email(), user.perfil(), "CONSULTA_CANCELADA", "Consulta", id,
                request, 200, "Consulta #" + id + " cancelada."
        );
        return ResponseEntity.ok(cancelada);
    }
}
