package com.medFlow.MedFlow.concorrencia;

import com.medFlow.MedFlow.dto.AgendamentoRequestDTO;
import com.medFlow.MedFlow.exception.RegraNegocioException;
import com.medFlow.MedFlow.model.Consulta;
import com.medFlow.MedFlow.model.Medico;
import com.medFlow.MedFlow.model.Paciente;
import com.medFlow.MedFlow.repository.ConsultaRepository;
import com.medFlow.MedFlow.repository.MedicoRepository;
import com.medFlow.MedFlow.repository.PacienteRepository;
import com.medFlow.MedFlow.service.AgendaService;
import com.medFlow.MedFlow.service.ConsultaService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simulador de Concorrência e Reprodução de Race Condition (Itens 3, 4, 7, 8 e 16 do Módulo 3).
 *
 * Permite demonstrar na prática e ao vivo:
 * 1. O Cenário Vulnerável (Antes da Correção): A falha de Time-Of-Check to Time-Of-Use (TOCTOU)
 *    onde múltiplas threads validam o horário como livre antes da gravação e confirmam múltiplos agendamentos.
 * 2. O Cenário Protegido (Depois da Correção): Preservação estrita da integridade via Pessimistic Lock,
 *    ReentrantLock na JVM e constraint atômica, garantindo exatamente 1 agendamento por vaga.
 */
@Slf4j
@Service
public class SimuladorConcorrenciaService {

    private static final String PREFIXO_MOTIVO_SIMULACAO = "Simulação Concorrente";

    private final ConsultaService consultaService;
    private final AgendaService agendaService;
    private final MedicoRepository medicoRepository;
    private final PacienteRepository pacienteRepository;
    private final ConsultaRepository consultaRepository;
    private final ThreadPoolTaskExecutor concurrencyExecutor;
    private final ConcorrenciaMonitorService monitorService;
    private final AgendamentoLockManager lockManager;

    public SimuladorConcorrenciaService(
            ConsultaService consultaService,
            AgendaService agendaService,
            MedicoRepository medicoRepository,
            PacienteRepository pacienteRepository,
            ConsultaRepository consultaRepository,
            @Qualifier(ThreadPoolConfig.CONCORRENCIA_EXECUTOR) ThreadPoolTaskExecutor concurrencyExecutor,
            ConcorrenciaMonitorService monitorService,
            AgendamentoLockManager lockManager) {
        this.consultaService = consultaService;
        this.agendaService = agendaService;
        this.medicoRepository = medicoRepository;
        this.pacienteRepository = pacienteRepository;
        this.consultaRepository = consultaRepository;
        this.concurrencyExecutor = concurrencyExecutor;
        this.monitorService = monitorService;
        this.lockManager = lockManager;
    }

    public SimulacaoResultadoDTO executarSimulacao(SimulacaoRequestDTO request) {
        if (request.isModoProtegido()) {
            return executarCenarioProtegido(request);
        } else {
            return executarCenarioVulneravel(request);
        }
    }

    /**
     * CENÁRIO PROTEGIDO (Itens 6 e 16):
     * Utiliza ExecutorService, ThreadPool com fila, ReentrantLock e Pessimistic Lock.
     */
    private SimulacaoResultadoDTO executarCenarioProtegido(SimulacaoRequestDTO request) {
        long inicioGeral = System.currentTimeMillis();
        int total = request.getTotalRequisicoes();

        Medico medico = obterOuCriarMedicoValido(request.getMedicoId());
        List<Paciente> pacientes = pacienteRepository.findAll();
        Paciente pacientePadrao = pacientes.isEmpty() ? null : pacientes.get(0);
        Long pacienteId = pacientePadrao != null ? pacientePadrao.getId() : 1L;

        LocalDate data = request.getDataConsulta() != null ? request.getDataConsulta() : LocalDate.now().plusDays(2);
        String horario = request.getHorarioConsulta() != null ? request.getHorarioConsulta() : "14:30";

        // Limpa eventual agendamento de simulação anterior no mesmo slot para permitir repetição pela banca
        limparConsultaSimulacaoAnterior(medico.getId(), data, horario);
        if (lockManager != null) {
            lockManager.marcarLivre(lockManager.gerarChave(medico.getId(), data, horario));
        }

        // Garante apenas o horário disputado disponível sem apagar outros horários do médico
        try {
            agendaService.garantirHorarioDisponivel(medico.getId(), data, horario);
        } catch (Exception ex) {
            log.warn("[SIMULAÇÃO-PROTEGIDA] Não foi possível preparar o horário {}/{}: {}", data, horario, ex.getMessage());
        }

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(total);

        AtomicInteger sucessos = new AtomicInteger(0);
        AtomicInteger rejeitados = new AtomicInteger(0);
        AtomicInteger falhas = new AtomicInteger(0);

        List<ConcorrenciaLogDTO> logsSimulacao = Collections.synchronizedList(new ArrayList<>());

        log.info("[SIMULAÇÃO-PROTEGIDA] Iniciando bateria com {} Threads concorrentes para médico {} em {} {}...",
                total, medico.getNome(), data, horario);

        for (int i = 1; i <= total; i++) {
            final int idTarefa = i;
            final String nomePaciente = "Paciente Concorrente #" + idTarefa;

            AgendamentoSimuladoTask task = new AgendamentoSimuladoTask(
                    idTarefa,
                    medico.getId(),
                    medico.getNome(),
                    data,
                    horario,
                    nomePaciente,
                    true,
                    startLatch,
                    doneLatch,
                    (id, mId, d, h, pNome, prot) -> {
                        long t0 = System.currentTimeMillis();
                        try {
                            AgendamentoRequestDTO req = AgendamentoRequestDTO.builder()
                                    .pacienteId(pacienteId)
                                    .medicoId(mId)
                                    .clinicaId(medico.getClinica() != null ? medico.getClinica().getId() : null)
                                    .dataConsulta(d)
                                    .horarioConsulta(h)
                                    .tipo("Primeira consulta")
                                    .motivo(PREFIXO_MOTIVO_SIMULACAO + " Módulo 3 - Thread #" + id)
                                    .build();

                            consultaService.agendar(req);
                            sucessos.incrementAndGet();
                            long t1 = System.currentTimeMillis();

                            logsSimulacao.add(ConcorrenciaLogDTO.builder()
                                    .id("sim-" + id)
                                    .timestamp(OffsetDateTime.now())
                                    .threadNome(Thread.currentThread().getName())
                                    .operacao("SIMULACAO_AGENDAMENTO")
                                    .medicoId(mId)
                                    .medicoNome(medico.getNome())
                                    .dataConsulta(d.toString())
                                    .horarioConsulta(h)
                                    .pacienteNome(pNome)
                                    .resultado("SUCESSO_AGENDADO")
                                    .duracaoMs(t1 - t0)
                                    .detalhes("Autorizado com trava de segurança.")
                                    .build());

                            return new AgendamentoSimuladoTask.ResultadoAgendamento(true, false, "Agendado com sucesso!");

                        } catch (RegraNegocioException ce) {
                            rejeitados.incrementAndGet();
                            long t1 = System.currentTimeMillis();

                            logsSimulacao.add(ConcorrenciaLogDTO.builder()
                                    .id("sim-" + id)
                                    .timestamp(OffsetDateTime.now())
                                    .threadNome(Thread.currentThread().getName())
                                    .operacao("SIMULACAO_AGENDAMENTO")
                                    .medicoId(mId)
                                    .medicoNome(medico.getNome())
                                    .dataConsulta(d.toString())
                                    .horarioConsulta(h)
                                    .pacienteNome(pNome)
                                    .resultado("REJEITADO_CONFLITO")
                                    .duracaoMs(t1 - t0)
                                    .detalhes("Bloqueado: vaga ocupada por outra thread.")
                                    .build());

                            return new AgendamentoSimuladoTask.ResultadoAgendamento(false, true, ce.getMessage());

                        } catch (Exception ex) {
                            falhas.incrementAndGet();
                            long t1 = System.currentTimeMillis();
                            logsSimulacao.add(ConcorrenciaLogDTO.builder()
                                    .id("sim-err-" + id)
                                    .timestamp(OffsetDateTime.now())
                                    .threadNome(Thread.currentThread().getName())
                                    .operacao("SIMULACAO_AGENDAMENTO")
                                    .medicoId(mId)
                                    .medicoNome(medico.getNome())
                                    .dataConsulta(d.toString())
                                    .horarioConsulta(h)
                                    .pacienteNome(pNome)
                                    .resultado("FALHA_TECNICA")
                                    .duracaoMs(t1 - t0)
                                    .detalhes("Erro técnico: " + ex.getMessage())
                                    .build());
                            return new AgendamentoSimuladoTask.ResultadoAgendamento(false, false, "Falha técnica: " + ex.getMessage());
                        }
                    }
            );

            concurrencyExecutor.execute(task);
        }

        startLatch.countDown();

        try {
            doneLatch.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }

        long duracaoTotal = System.currentTimeMillis() - inicioGeral;
        double media = total > 0 ? (double) duracaoTotal / total : 0;
        int totalSucessos = sucessos.get();
        int totalRejeitados = rejeitados.get();
        int totalFalhas = falhas.get();
        int inconsistencias = Math.max(0, totalSucessos - 1) + totalFalhas;

        String explicacao = totalFalhas > 0
                ? "ALERTA TÉCNICO: Ocorreram " + totalFalhas + " falha(s) técnica(s) durante a execução concorrente. Verifique os logs de observabilidade."
                : "A região crítica foi protegida via Pessimistic Lock no banco e ReentrantLock na aplicação. As " + total
                + " requisições simultâneas foram avaliadas atomicamente, garantindo exatamente " + totalSucessos
                + " agendamento(s) e " + totalRejeitados + " rejeição(ões) íntegra(s) por conflito.";

        return SimulacaoResultadoDTO.builder()
                .modo("PROTEGIDO_COM_LOCK")
                .operacoesSolicitadas(total)
                .operacoesConcluidas(totalSucessos)
                .operacoesRejeitadas(totalRejeitados)
                .operacoesFalhas(totalFalhas)
                .inconsistenciasDetectadas(inconsistencias)
                .tempoTotalMs(duracaoTotal)
                .tempoMedioMs(Math.round(media * 100.0) / 100.0)
                .estadoInicial("Vaga aberta (1 horário livre disponível para disputa)")
                .estadoFinal("Vaga preenchida (" + totalSucessos + " agendamento autorizado, " + totalRejeitados + " rejeitados por conflito, " + totalFalhas + " falhas técnicas)")
                .explicacaoTecnica(explicacao)
                .registrosExecucao(logsSimulacao)
                .build();
    }

    /**
     * CENÁRIO VULNERÁVEL (Itens 3 e 4):
     * Reproduz propositalmente a Race Condition (Check-Then-Act) simulando a aplicação
     * sem locks, registrando os eventos no monitor para visualização imediata no Console.
     */
    private SimulacaoResultadoDTO executarCenarioVulneravel(SimulacaoRequestDTO request) {
        long inicioGeral = System.currentTimeMillis();
        int total = request.getTotalRequisicoes();

        Medico medico = obterOuCriarMedicoValido(request.getMedicoId());
        LocalDate data = request.getDataConsulta() != null ? request.getDataConsulta() : LocalDate.now().plusDays(2);
        String horario = request.getHorarioConsulta() != null ? request.getHorarioConsulta() : "15:00";

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(total);

        AtomicInteger comprasAutorizadasIndevidas = new AtomicInteger(0);
        AtomicInteger rejeitados = new AtomicInteger(0);
        List<ConcorrenciaLogDTO> logsSimulacao = Collections.synchronizedList(new ArrayList<>());

        final AtomicBoolean slotDisponivel = new AtomicBoolean(true);

        for (int i = 1; i <= total; i++) {
            final int idTarefa = i;
            final String nomePaciente = "Paciente Disputa #" + idTarefa;

            concurrencyExecutor.execute(() -> {
                try {
                    startLatch.await();
                    long t0 = System.currentTimeMillis();

                    boolean estavaLivre = slotDisponivel.get();
                    Thread.sleep(25);

                    if (estavaLivre) {
                        slotDisponivel.set(false);
                        int autorizados = comprasAutorizadasIndevidas.incrementAndGet();
                        long t1 = System.currentTimeMillis();
                        String resultado = autorizados == 1 ? "SUCESSO_AGENDADO" : "RACE_CONDITION_DUPLICADO";
                        String detalhes = autorizados == 1
                                ? "Primeiro agendamento."
                                : "FALHA: Conseguiu agendar o mesmo horário por falta de lock!";

                        monitorService.registrar(
                                "VULNERAVEL_SEM_LOCK",
                                medico.getId(),
                                medico.getNome(),
                                data.toString(),
                                horario,
                                nomePaciente,
                                resultado,
                                t1 - t0,
                                detalhes
                        );

                        logsSimulacao.add(ConcorrenciaLogDTO.builder()
                                .id("sim-vuln-" + idTarefa)
                                .timestamp(OffsetDateTime.now())
                                .threadNome(Thread.currentThread().getName())
                                .operacao("VULNERAVEL_SEM_LOCK")
                                .medicoId(medico.getId())
                                .medicoNome(medico.getNome())
                                .dataConsulta(data.toString())
                                .horarioConsulta(horario)
                                .pacienteNome(nomePaciente)
                                .resultado(resultado)
                                .duracaoMs(t1 - t0)
                                .detalhes(detalhes)
                                .build());
                    } else {
                        rejeitados.incrementAndGet();
                        long t1 = System.currentTimeMillis();

                        monitorService.registrar(
                                "VULNERAVEL_SEM_LOCK",
                                medico.getId(),
                                medico.getNome(),
                                data.toString(),
                                horario,
                                nomePaciente,
                                "REJEITADO",
                                t1 - t0,
                                "Horário detectado como indisponível."
                        );

                        logsSimulacao.add(ConcorrenciaLogDTO.builder()
                                .id("sim-vuln-" + idTarefa)
                                .timestamp(OffsetDateTime.now())
                                .threadNome(Thread.currentThread().getName())
                                .operacao("VULNERAVEL_SEM_LOCK")
                                .medicoId(medico.getId())
                                .medicoNome(medico.getNome())
                                .dataConsulta(data.toString())
                                .horarioConsulta(horario)
                                .pacienteNome(nomePaciente)
                                .resultado("REJEITADO")
                                .duracaoMs(t1 - t0)
                                .detalhes("Horário detectado como indisponível.")
                                .build());
                    }

                } catch (Exception ex) {
                    rejeitados.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();

        try {
            doneLatch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }

        long duracaoTotal = System.currentTimeMillis() - inicioGeral;
        double media = total > 0 ? (double) duracaoTotal / total : 0;
        int totalAutorizados = comprasAutorizadasIndevidas.get();
        int inconsistencias = Math.max(0, totalAutorizados - 1);

        return SimulacaoResultadoDTO.builder()
                .modo("VULNERAVEL_RACE_CONDITION")
                .operacoesSolicitadas(total)
                .operacoesConcluidas(totalAutorizados)
                .operacoesRejeitadas(rejeitados.get())
                .operacoesFalhas(0)
                .inconsistenciasDetectadas(inconsistencias)
                .tempoTotalMs(duracaoTotal)
                .tempoMedioMs(Math.round(media * 100.0) / 100.0)
                .estadoInicial("1 vaga disponível")
                .estadoFinal(totalAutorizados + " agendamentos realizados para o mesmo slot! (" + inconsistencias + " duplicidades/overbooking)")
                .explicacaoTecnica("EVIDÊNCIA DA FALHA: Sem mecanismo de lock ou sincronização na leitura/gravação, várias threads leram a vaga como disponível simultaneamente durante o intervalo de I/O, gerando " + inconsistencias + " duplo(s) agendamento(s) indevido(s).")
                .registrosExecucao(logsSimulacao)
                .build();
    }

    private void limparConsultaSimulacaoAnterior(Long medicoId, LocalDate data, String horario) {
        try {
            List<Consulta> existentes = consultaRepository.findByMedicoIdAndDataConsultaOrderByHorarioConsultaAsc(medicoId, data);
            for (Consulta c : existentes) {
                if (horario.equals(c.getHorarioConsulta())
                        && !"Cancelado".equalsIgnoreCase(c.getStatus())
                        && c.getMotivo() != null
                        && c.getMotivo().startsWith(PREFIXO_MOTIVO_SIMULACAO)) {
                    consultaService.cancelar(c.getId(), "Limpeza automática pré-simulação de concorrência");
                }
            }
        } catch (Exception ex) {
            log.debug("[SIMULAÇÃO] Sem limpeza prévia necessária: {}", ex.getMessage());
        }
    }

    private Medico obterOuCriarMedicoValido(Long medicoId) {
        if (medicoId != null) {
            return medicoRepository.findById(medicoId)
                    .orElseGet(() -> medicoRepository.findAll().stream().findFirst().orElseThrow());
        }
        return medicoRepository.findAll().stream().findFirst().orElseThrow();
    }
}
