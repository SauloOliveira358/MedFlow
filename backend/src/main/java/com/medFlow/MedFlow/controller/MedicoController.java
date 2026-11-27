package com.medFlow.MedFlow.controller;

import com.medFlow.MedFlow.dto.MedicoCatalogoDTO;
import com.medFlow.MedFlow.model.Medico;
import com.medFlow.MedFlow.security.AutorizacaoService;
import com.medFlow.MedFlow.service.MedicoService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/medicos")
@RequiredArgsConstructor
public class MedicoController {

    private final MedicoService medicoService;
    private final AutorizacaoService autorizacaoService;

    @GetMapping("/catalogo")
    public List<MedicoCatalogoDTO> catalogo() {
        return medicoService.catalogo();
    }

    @GetMapping
    public ResponseEntity<List<MedicoCatalogoDTO>> listarTodos(
            @RequestParam(required = false) Long especialidadeId
    ) {
        List<Medico> medicos = especialidadeId != null
                ? medicoService.listarPorEspecialidade(especialidadeId)
                : medicoService.listarTodos();
        return ResponseEntity.ok(medicos.stream().map(MedicoCatalogoDTO::from).toList());
    }

    @GetMapping("/{id}")
    public ResponseEntity<MedicoCatalogoDTO> buscarPorId(@PathVariable Long id) {
        return ResponseEntity.ok(MedicoCatalogoDTO.from(medicoService.buscarPorId(id)));
    }

    @PostMapping
    public ResponseEntity<MedicoCatalogoDTO> criar(
            @RequestBody Medico medico,
            HttpServletRequest request) {
        autorizacaoService.exigirClinica(request, "Medico", null);
        return ResponseEntity.status(HttpStatus.CREATED).body(MedicoCatalogoDTO.from(medicoService.salvar(medico)));
    }
}
