package com.medFlow.MedFlow.controller;

import com.medFlow.MedFlow.dto.AgendaRequestDTO;
import com.medFlow.MedFlow.dto.AgendaResponseDTO;
import com.medFlow.MedFlow.security.AuthenticatedUser;
import com.medFlow.MedFlow.security.AutorizacaoService;
import com.medFlow.MedFlow.service.AgendaService;
import com.medFlow.MedFlow.service.AuditoriaSegurancaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/medicos/{medicoId}/agenda")
@RequiredArgsConstructor
public class AgendaController {

    private final AgendaService service;
    private final AutorizacaoService autorizacaoService;
    private final AuditoriaSegurancaService auditoriaSegurancaService;

    @GetMapping
    public AgendaResponseDTO buscar(@PathVariable Long medicoId, @RequestParam LocalDate data) {
        return service.buscar(medicoId, data);
    }

    @GetMapping("/lote")
    public java.util.List<AgendaResponseDTO> buscarLote(@PathVariable Long medicoId, @RequestParam java.util.List<LocalDate> datas) {
        return service.buscarLote(medicoId, datas);
    }

    @PutMapping("/{data}")
    public AgendaResponseDTO salvar(
            @PathVariable Long medicoId,
            @PathVariable LocalDate data,
            @Valid @RequestBody AgendaRequestDTO request,
            HttpServletRequest httpRequest) {
        AuthenticatedUser user = autorizacaoService.exigirMedicoProprioOuClinica(medicoId, httpRequest);
        AgendaResponseDTO saved = service.salvar(medicoId, data, request);
        auditoriaSegurancaService.registrar(
                user.usuarioId(), user.email(), user.perfil(), "AGENDA_ATUALIZADA", "AgendaMedico", medicoId,
                httpRequest, 200, "Agenda do médico #" + medicoId + " atualizada para " + data + "."
        );
        return saved;
    }
}
