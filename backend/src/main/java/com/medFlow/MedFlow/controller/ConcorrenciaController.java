package com.medFlow.MedFlow.controller;

import com.medFlow.MedFlow.concorrencia.*;
import com.medFlow.MedFlow.security.AuthenticatedUser;
import com.medFlow.MedFlow.security.AutorizacaoService;
import com.medFlow.MedFlow.service.AuditoriaSegurancaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Controller de Concorrência e Observabilidade (Itens 12 e 13 do Módulo 3 - POO II).
 * No Módulo 4, acesso protegido exclusivamente para o perfil administração/clínica.
 */
@RestController
@RequestMapping("/api/concorrencia")
@RequiredArgsConstructor
public class ConcorrenciaController {

    private final ConcorrenciaMonitorService monitorService;
    private final SimuladorConcorrenciaService simuladorService;
    private final AutorizacaoService autorizacaoService;
    private final AuditoriaSegurancaService auditoriaSegurancaService;

    @GetMapping("/metricas")
    public ResponseEntity<ConcorrenciaMetricasDTO> obterMetricas(HttpServletRequest request) {
        autorizacaoService.exigirClinica(request, "Concorrencia", null);
        return ResponseEntity.ok(monitorService.obterMetricas());
    }

    @GetMapping("/logs")
    public ResponseEntity<List<ConcorrenciaLogDTO>> listarLogs(HttpServletRequest request) {
        autorizacaoService.exigirClinica(request, "Concorrencia", null);
        return ResponseEntity.ok(monitorService.listarLogsRecentes());
    }

    @PostMapping("/simular")
    public ResponseEntity<SimulacaoResultadoDTO> executarSimulacao(
            @Valid @RequestBody SimulacaoRequestDTO requestDto,
            HttpServletRequest request) {
        AuthenticatedUser user = autorizacaoService.exigirClinica(request, "Concorrencia", requestDto.getMedicoId());
        SimulacaoResultadoDTO resultado = simuladorService.executarSimulacao(requestDto);
        auditoriaSegurancaService.registrar(
                user.usuarioId(), user.email(), user.perfil(), "SIMULACAO_CONCORRENCIA", "Concorrencia", requestDto.getMedicoId(),
                request, 200, "Simulação (" + resultado.getModo() + ") com " + resultado.getOperacoesSolicitadas() + " threads."
        );
        return ResponseEntity.ok(resultado);
    }

    @PostMapping("/resetar-metricas")
    public ResponseEntity<Map<String, String>> resetarMetricas(HttpServletRequest request) {
        AuthenticatedUser user = autorizacaoService.exigirClinica(request, "Concorrencia", null);
        monitorService.resetar();
        auditoriaSegurancaService.registrar(
                user.usuarioId(), user.email(), user.perfil(), "METRICAS_CONCORRENCIA_RESETADAS", "Concorrencia", null,
                request, 200, "Contadores e logs de concorrência resetados pela clínica."
        );
        return ResponseEntity.ok(Map.of("message", "Métricas e histórico de logs resetados com sucesso."));
    }
}
