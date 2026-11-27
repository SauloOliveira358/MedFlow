package com.medFlow.MedFlow.controller;

import com.medFlow.MedFlow.dto.ProntuarioDTO;
import com.medFlow.MedFlow.dto.ProntuarioDTO.*;
import com.medFlow.MedFlow.repository.ProntuarioRepository;
import com.medFlow.MedFlow.security.AuthenticatedUser;
import com.medFlow.MedFlow.security.AutorizacaoService;
import com.medFlow.MedFlow.service.AuditoriaSegurancaService;
import com.medFlow.MedFlow.service.ProntuarioService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/prontuarios")
@RequiredArgsConstructor
public class ProntuarioController {

    private final ProntuarioService prontuarioService;
    private final ProntuarioRepository prontuarioRepository;
    private final AutorizacaoService autorizacaoService;
    private final AuditoriaSegurancaService auditoriaSegurancaService;

    @GetMapping("/medico/{medicoId}")
    public ResponseEntity<List<ProntuarioDTO>> listarPorMedico(
            @PathVariable Long medicoId,
            HttpServletRequest request) {
        autorizacaoService.exigirMedicoProprioOuClinica(medicoId, request);
        return ResponseEntity.ok(prontuarioService.listarPorMedico(medicoId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ProntuarioDTO> buscarPorId(
            @PathVariable Long id,
            HttpServletRequest request) {
        autorizacaoService.exigirAcessoProntuario(id, prontuarioRepository, request);
        return ResponseEntity.ok(prontuarioService.buscarPorId(id));
    }

    @PostMapping
    public ResponseEntity<ProntuarioDTO> obterOuCriar(
            @RequestBody CriarProntuarioRequest body,
            HttpServletRequest request) {
        AuthenticatedUser user = autorizacaoService.exigirMedicoProprioOuClinica(body.medicoId(), request);
        ProntuarioDTO dto = prontuarioService.obterOuCriar(body.pacienteId(), body.medicoId(), body.resumo());
        auditoriaSegurancaService.registrar(
                user.usuarioId(), user.email(), user.perfil(), "PRONTUARIO_ABERTO", "Prontuario", dto.id(),
                request, 201, "Prontuário #" + dto.id() + " acessado/criado."
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    @PostMapping("/{id}/anotacoes")
    public ResponseEntity<AnotacaoDTO> adicionarAnotacao(
            @PathVariable Long id,
            @RequestBody CriarAnotacaoRequest body,
            HttpServletRequest request) {
        AuthenticatedUser user = autorizacaoService.usuarioAtual();
        autorizacaoService.exigirAcessoProntuario(id, prontuarioRepository, request);
        AnotacaoDTO anotacao = prontuarioService.adicionarAnotacao(id, body.autor(), body.conteudo());
        auditoriaSegurancaService.registrar(
                user.usuarioId(), user.email(), user.perfil(), "PRONTUARIO_ANOTACAO_CRIADA", "Prontuario", id,
                request, 201, "Anotação clínica registrada no prontuário #" + id + "."
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(anotacao);
    }

    @PostMapping("/{id}/procedimentos")
    public ResponseEntity<ProcedimentoDTO> adicionarProcedimento(
            @PathVariable Long id,
            @RequestBody CriarProcedimentoRequest body,
            HttpServletRequest request) {
        AuthenticatedUser user = autorizacaoService.usuarioAtual();
        autorizacaoService.exigirAcessoProntuario(id, prontuarioRepository, request);
        ProcedimentoDTO proc = prontuarioService.adicionarProcedimento(id, body.nome(), body.data(), body.observacoes());
        auditoriaSegurancaService.registrar(
                user.usuarioId(), user.email(), user.perfil(), "PRONTUARIO_PROCEDIMENTO_CRIADO", "Prontuario", id,
                request, 201, "Procedimento registrado no prontuário #" + id + "."
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(proc);
    }
}
