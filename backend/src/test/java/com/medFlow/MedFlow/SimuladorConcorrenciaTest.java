package com.medFlow.MedFlow;

import com.medFlow.MedFlow.concorrencia.*;
import com.medFlow.MedFlow.dto.AgendamentoRequestDTO;
import com.medFlow.MedFlow.dto.ConsultaResponseDTO;
import com.medFlow.MedFlow.exception.ConcorrenciaAgendamentoException;
import com.medFlow.MedFlow.model.Clinica;
import com.medFlow.MedFlow.model.Medico;
import com.medFlow.MedFlow.model.Paciente;
import com.medFlow.MedFlow.repository.ConsultaRepository;
import com.medFlow.MedFlow.repository.MedicoRepository;
import com.medFlow.MedFlow.repository.PacienteRepository;
import com.medFlow.MedFlow.service.AgendaService;
import com.medFlow.MedFlow.service.ConsultaService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SimuladorConcorrenciaTest {

    @Test
    @DisplayName("Simulação protegida envia tipo <= 40 chars, conclui exatamente 1 agendamento e 0 falhas técnicas")
    void simulacaoProtegidaDeveAgendarApenasUmaVagaSemFalhaTecnica() {
        executarTesteCargaProtegida(10);
    }

    @Test
    @DisplayName("Simulação protegida sob carga alta (100 threads) conclui 1 agendamento, 99 conflitos e 0 falhas")
    void simulacaoProtegidaSobCargaAlta100ThreadsDeveManterIntegridade() {
        executarTesteCargaProtegida(100);
    }

    private void executarTesteCargaProtegida(int totalThreads) {
        ConsultaService consultaService = mock(ConsultaService.class);
        AgendaService agendaService = mock(AgendaService.class);
        MedicoRepository medicoRepository = mock(MedicoRepository.class);
        PacienteRepository pacienteRepository = mock(PacienteRepository.class);
        ConsultaRepository consultaRepository = mock(ConsultaRepository.class);
        AgendamentoLockManager lockManager = new AgendamentoLockManager();

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(8);
        executor.setMaxPoolSize(32);
        executor.setQueueCapacity(500);
        executor.initialize();

        ConcorrenciaMonitorService monitorService = new ConcorrenciaMonitorService(executor);
        SimuladorConcorrenciaService simulador = new SimuladorConcorrenciaService(
                consultaService, agendaService, medicoRepository, pacienteRepository,
                consultaRepository, executor, monitorService, lockManager
        );

        Clinica clinica = Clinica.builder().id(1L).nome("Clínica Teste").build();
        Medico medico = Medico.builder().id(1L).nome("Dra. Ana Silva").clinica(clinica).ativo(true).build();
        Paciente paciente = Paciente.builder().id(1L).nome("Maria Oliveira").ativo(true).build();

        when(medicoRepository.findAll()).thenReturn(List.of(medico));
        when(pacienteRepository.findAll()).thenReturn(List.of(paciente));
        when(consultaRepository.findByMedicoIdAndDataConsultaOrderByHorarioConsultaAsc(any(), any())).thenReturn(List.of());

        AtomicBoolean vagaReservada = new AtomicBoolean(false);
        when(consultaService.agendar(any(AgendamentoRequestDTO.class))).thenAnswer(inv -> {
            AgendamentoRequestDTO dto = inv.getArgument(0);
            assertNotNull(dto.getTipo());
            assertTrue(dto.getTipo().length() <= 40, "O campo tipo não pode exceder 40 caracteres");
            if (vagaReservada.compareAndSet(false, true)) {
                return ConsultaResponseDTO.builder().id(99L).status("Confirmado").build();
            }
            throw new ConcorrenciaAgendamentoException(dto.getMedicoId(), dto.getDataConsulta().toString(), dto.getHorarioConsulta(), "Horário indisponível.");
        });

        SimulacaoResultadoDTO res = simulador.executarSimulacao(
                SimulacaoRequestDTO.builder()
                        .totalRequisicoes(totalThreads)
                        .modoProtegido(true)
                        .dataConsulta(LocalDate.now().plusDays(2))
                        .horarioConsulta("14:30")
                        .build()
        );

        assertEquals("PROTEGIDO_COM_LOCK", res.getModo());
        assertEquals(totalThreads, res.getOperacoesSolicitadas());
        assertEquals(1, res.getOperacoesConcluidas());
        assertEquals(totalThreads - 1, res.getOperacoesRejeitadas());
        assertEquals(0, res.getOperacoesFalhas());
        assertEquals(0, res.getInconsistenciasDetectadas());

        executor.shutdown();
    }

    @Test
    @DisplayName("Simulação vulnerável registra eventos RACE_CONDITION_DUPLICADO no console de observabilidade")
    void simulacaoVulneravelDeveRegistrarLogsDeRaceCondition() {
        ConsultaService consultaService = mock(ConsultaService.class);
        AgendaService agendaService = mock(AgendaService.class);
        MedicoRepository medicoRepository = mock(MedicoRepository.class);
        PacienteRepository pacienteRepository = mock(PacienteRepository.class);
        ConsultaRepository consultaRepository = mock(ConsultaRepository.class);
        AgendamentoLockManager lockManager = new AgendamentoLockManager();

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(10);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(500);
        executor.initialize();

        ConcorrenciaMonitorService monitorService = new ConcorrenciaMonitorService(executor);
        SimuladorConcorrenciaService simulador = new SimuladorConcorrenciaService(
                consultaService, agendaService, medicoRepository, pacienteRepository,
                consultaRepository, executor, monitorService, lockManager
        );

        Medico medico = Medico.builder().id(1L).nome("Dra. Ana Silva").ativo(true).build();
        when(medicoRepository.findAll()).thenReturn(List.of(medico));

        SimulacaoResultadoDTO res = simulador.executarSimulacao(
                SimulacaoRequestDTO.builder()
                        .totalRequisicoes(10)
                        .modoProtegido(false)
                        .dataConsulta(LocalDate.now().plusDays(2))
                        .horarioConsulta("15:00")
                        .build()
        );

        assertEquals("VULNERAVEL_RACE_CONDITION", res.getModo());
        assertTrue(res.getOperacoesConcluidas() > 1, "Modo vulnerável deve demonstrar múltiplas autorizações concorrentes");
        assertTrue(res.getInconsistenciasDetectadas() > 0);
        assertTrue(monitorService.listarLogsRecentes().stream().anyMatch(l -> "RACE_CONDITION_DUPLICADO".equals(l.getResultado())));

        executor.shutdown();
    }
}
