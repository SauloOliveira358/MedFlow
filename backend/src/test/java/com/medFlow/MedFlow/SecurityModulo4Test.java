package com.medFlow.MedFlow;

import com.medFlow.MedFlow.concorrencia.ConcorrenciaMonitorService;
import com.medFlow.MedFlow.concorrencia.SimulacaoResultadoDTO;
import com.medFlow.MedFlow.concorrencia.SimuladorConcorrenciaService;
import com.medFlow.MedFlow.config.CorsConfig;
import com.medFlow.MedFlow.config.SecurityConfig;
import com.medFlow.MedFlow.controller.*;
import com.medFlow.MedFlow.dto.AgendaRequestDTO;
import com.medFlow.MedFlow.dto.AgendaResponseDTO;
import com.medFlow.MedFlow.dto.ConsultaResponseDTO;
import com.medFlow.MedFlow.dto.ProntuarioDTO;
import com.medFlow.MedFlow.exception.GlobalExceptionHandler;
import com.medFlow.MedFlow.model.*;
import com.medFlow.MedFlow.repository.*;
import com.medFlow.MedFlow.security.AuthenticatedUser;
import com.medFlow.MedFlow.security.AutorizacaoService;
import com.medFlow.MedFlow.security.JwtAuthenticationFilter;
import com.medFlow.MedFlow.security.JwtTokenService;
import com.medFlow.MedFlow.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Testes automatizados de segurança do Módulo 4 (Etapas 3, 4, 5, 6, 7 e Cenário MedFlow).
 * Valida: 401 sem autenticação, 403 por perfil e por posse (IDOR Paciente A vs Paciente B),
 * 400 entrada inválida, 429 bloqueio força bruta, não vazamento de senhaHash/dados,
 * sanitização de logs, revogação de sessão/suspensão e reuso das Threads sob proteção.
 */
@WebMvcTest(controllers = {
        AuthController.class,
        ConsultaController.class,
        AgendaController.class,
        ProntuarioController.class,
        UsuarioController.class,
        MedicoController.class,
        ClinicaController.class,
        EspecialidadeController.class,
        ConcorrenciaController.class,
        SegurancaController.class,
        StatusController.class,
        RootController.class
})
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        JwtTokenService.class,
        JwtAuthenticationFilter.class,
        AutorizacaoService.class,
        AuditoriaSegurancaService.class,
        AuthService.class,
        GlobalExceptionHandler.class
})
class SecurityModulo4Test {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AuditoriaSegurancaService auditoriaService;

    @MockitoBean private UsuarioRepository usuarioRepository;
    @MockitoBean private MedicoRepository medicoRepository;
    @MockitoBean private PacienteRepository pacienteRepository;
    @MockitoBean private ClinicaRepository clinicaRepository;
    @MockitoBean private EspecialidadeRepository especialidadeRepository;
    @MockitoBean private ConsultaRepository consultaRepository;
    @MockitoBean private ProntuarioRepository prontuarioRepository;
    @MockitoBean private EventoAuditoriaRepository eventoAuditoriaRepository;

    @MockitoBean private ConsultaService consultaService;
    @MockitoBean private AgendaService agendaService;
    @MockitoBean private ProntuarioService prontuarioService;
    @MockitoBean private UsuarioService usuarioService;
    @MockitoBean private MedicoService medicoService;
    @MockitoBean private ClinicaService clinicaService;
    @MockitoBean private EspecialidadeService especialidadeService;
    @MockitoBean private ConcorrenciaMonitorService monitorService;
    @MockitoBean private SimuladorConcorrenciaService simuladorService;

    private Usuario userPacienteA;
    private Usuario userPacienteB;
    private Usuario userMedico1;
    private Usuario userClinica;

    private String tokenPacienteA;
    private String tokenPacienteB;
    private String tokenMedico1;
    private String tokenClinica;

    private Consulta consultaA;
    private Consulta consultaB;
    private Prontuario prontuarioMedico1;

    @BeforeEach
    void setup() {
        jwtTokenService.limparRevogacoes();
        auditoriaService.resetarEstadoEmMemoria();

        String hash = passwordEncoder.encode("SeguraM4#2026");

        userPacienteA = Usuario.builder().id(10L).email("paciente.a@medflow.example").senhaHash(hash).perfil("paciente").ativo(true).build();
        userPacienteB = Usuario.builder().id(11L).email("paciente.b@medflow.example").senhaHash(hash).perfil("paciente").ativo(true).build();
        userMedico1 = Usuario.builder().id(20L).email("dra.ana@medflow.example").senhaHash(hash).perfil("medico").ativo(true).build();
        userClinica = Usuario.builder().id(1L).email("admin@medflow.example").senhaHash(hash).perfil("clinica").ativo(true).build();

        Paciente pacA = Paciente.builder().id(100L).usuario(userPacienteA).nome("Paciente A Fictício").email(userPacienteA.getEmail()).ativo(true).build();
        Paciente pacB = Paciente.builder().id(200L).usuario(userPacienteB).nome("Paciente B Fictício").email(userPacienteB.getEmail()).ativo(true).build();
        Medico med1 = Medico.builder().id(1L).usuario(userMedico1).nome("Dra. Ana Silva").crm("CRM 123456/MG").email(userMedico1.getEmail()).ativo(true).build();
        Clinica clinica = Clinica.builder().id(1L).nome("Clínica MedFlow").email("contato@clinica.example").ativo(true).build();

        consultaA = Consulta.builder()
                .id(501L).paciente(pacA).medico(med1).clinica(clinica)
                .dataConsulta(LocalDate.now().plusDays(3)).horarioConsulta("09:00").status("Confirmado").build();
        consultaB = Consulta.builder()
                .id(502L).paciente(pacB).medico(med1).clinica(clinica)
                .dataConsulta(LocalDate.now().plusDays(3)).horarioConsulta("10:00").status("Confirmado").build();

        prontuarioMedico1 = Prontuario.builder().id(701L).paciente(pacA).medico(med1).resumo("Resumo clínico").build();

        when(usuarioRepository.findById(10L)).thenReturn(Optional.of(userPacienteA));
        when(usuarioRepository.findById(11L)).thenReturn(Optional.of(userPacienteB));
        when(usuarioRepository.findById(20L)).thenReturn(Optional.of(userMedico1));
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(userClinica));
        when(usuarioRepository.findAll()).thenReturn(List.of(userClinica, userMedico1, userPacienteA, userPacienteB));
        when(usuarioRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        when(usuarioRepository.findByEmailIgnoreCase("paciente.a@medflow.example")).thenReturn(Optional.of(userPacienteA));
        when(usuarioRepository.findByEmailIgnoreCase("paciente.b@medflow.example")).thenReturn(Optional.of(userPacienteB));
        when(usuarioRepository.findByEmailIgnoreCase("admin@medflow.example")).thenReturn(Optional.of(userClinica));

        when(pacienteRepository.findByUsuarioId(10L)).thenReturn(Optional.of(pacA));
        when(pacienteRepository.findByUsuarioId(11L)).thenReturn(Optional.of(pacB));
        when(medicoRepository.findByUsuarioId(20L)).thenReturn(Optional.of(med1));
        when(clinicaRepository.findAll()).thenReturn(List.of(clinica));

        when(consultaRepository.findById(501L)).thenReturn(Optional.of(consultaA));
        when(consultaRepository.findById(502L)).thenReturn(Optional.of(consultaB));
        when(prontuarioRepository.findById(701L)).thenReturn(Optional.of(prontuarioMedico1));

        when(usuarioService.buscarPorId(10L)).thenReturn(userPacienteA);

        when(consultaService.listarPorPaciente(100L)).thenReturn(List.of(
                ConsultaResponseDTO.builder().id(501L).pacienteId(100L).pacienteNome("Paciente A Fictício")
                        .medicoId(1L).medicoNome("Dra. Ana Silva").dataConsulta(consultaA.getDataConsulta())
                        .horarioConsulta("09:00").status("Confirmado").build()
        ));
        when(consultaService.buscarPorId(501L)).thenReturn(
                ConsultaResponseDTO.builder().id(501L).pacienteId(100L).pacienteNome("Paciente A Fictício")
                        .medicoId(1L).medicoNome("Dra. Ana Silva").dataConsulta(consultaA.getDataConsulta())
                        .horarioConsulta("09:00").status("Confirmado").build()
        );
        when(consultaService.listarPorMedico(1L)).thenReturn(List.of());
        when(prontuarioService.buscarPorId(701L)).thenReturn(
                new ProntuarioDTO(701L, 100L, "Paciente A Fictício", "", 1L, "Dra. Ana Silva", "Resumo", "", "", List.of(), List.of(), List.of())
        );

        tokenPacienteA = jwtTokenService.generateToken(new AuthenticatedUser(10L, userPacienteA.getEmail(), "paciente", 100L, null, null, "jti-a"));
        tokenPacienteB = jwtTokenService.generateToken(new AuthenticatedUser(11L, userPacienteB.getEmail(), "paciente", 200L, null, null, "jti-b"));
        tokenMedico1 = jwtTokenService.generateToken(new AuthenticatedUser(20L, userMedico1.getEmail(), "medico", null, 1L, 1L, "jti-m1"));
        tokenClinica = jwtTokenService.generateToken(new AuthenticatedUser(1L, userClinica.getEmail(), "clinica", null, null, 1L, "jti-cli"));
    }

    @Test
    @DisplayName("Etapa 5: Requisições sem autenticação devem retornar 401 sem vazar dados protegidos")
    void deveBloquearRequisicoesSemAutenticacao() throws Exception {
        mockMvc.perform(get("/api/consultas/paciente/100"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(not(containsString("Paciente A"))));

        mockMvc.perform(get("/api/prontuarios/701"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/concorrencia/metricas"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/seguranca/auditoria"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Etapa 3 e 4: Backdoor de senha antiga removido e logs nunca gravam senha")
    void deveRejeitarSenhaIncorretaEBackdoorSemGravarSenhaNosLogs() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"paciente.a@medflow.example\",\"senha\":\"Senha123\"}"))
                .andExpect(status().isUnauthorized());

        String eventos = auditoriaService.listarEventosRecentes("LOGIN_NEGADO", 20).toString();
        assertTrue(eventos.contains("LOGIN_NEGADO"));
        assertFalse(eventos.contains("Senha123"));
    }

    @Test
    @DisplayName("Etapa 6: 5 falhas de login seguidas disparam alerta de sequência suspeita e bloqueio 429")
    void deveDetectarSequenciaSuspeitaELancar429() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"paciente.a@medflow.example\",\"senha\":\"SenhaErrada" + i + "\"}"))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"paciente.a@medflow.example\",\"senha\":\"SeguraM4#2026\"}"))
                .andExpect(status().isTooManyRequests());

        assertFalse(auditoriaService.listarAlertas().isEmpty());
        assertTrue(auditoriaService.listarAlertas().get(0).tipoAlerta().contains("FORCA_BRUTA"));
    }

    @Test
    @DisplayName("Cenário específico MedFlow: Paciente A acessa própria consulta, mas recebe 403 em consultas de Paciente B sem vazar dados")
    void cenarioMedFlowPacienteAVersusPacienteB() throws Exception {
        // Caso permitido: Paciente A consulta seu próprio agendamento
        mockMvc.perform(get("/api/consultas/paciente/100")
                        .header("Authorization", "Bearer " + tokenPacienteA))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Paciente A")));

        mockMvc.perform(get("/api/consultas/501")
                        .header("Authorization", "Bearer " + tokenPacienteA))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("501")));

        // Casos negados (IDOR): Paciente A tenta acessar/alterar agendamento do Paciente B
        mockMvc.perform(get("/api/consultas/paciente/200")
                        .header("Authorization", "Bearer " + tokenPacienteA))
                .andExpect(status().isForbidden())
                .andExpect(content().string(not(containsString("Paciente B"))));

        mockMvc.perform(get("/api/consultas/502")
                        .header("Authorization", "Bearer " + tokenPacienteA))
                .andExpect(status().isForbidden())
                .andExpect(content().string(not(containsString("Paciente B"))));

        mockMvc.perform(patch("/api/consultas/502/cancelar")
                        .header("Authorization", "Bearer " + tokenPacienteA))
                .andExpect(status().isForbidden());

        String reagendamentoIndevido = """
                {
                  "pacienteId": 200,
                  "medicoId": 1,
                  "dataConsulta": "%s",
                  "horarioConsulta": "11:00",
                  "tipo": "Primeira consulta"
                }
                """.formatted(LocalDate.now().plusDays(4));

        mockMvc.perform(put("/api/consultas/502")
                        .header("Authorization", "Bearer " + tokenPacienteA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reagendamentoIndevido))
                .andExpect(status().isForbidden());

        // Paciente A tentando criar consulta passando pacienteId de B
        mockMvc.perform(post("/api/consultas")
                        .header("Authorization", "Bearer " + tokenPacienteA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reagendamentoIndevido))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Etapa 5: Controle RBAC por perfil (paciente, médico e clínica) + entrada inválida 400")
    void deveValidarPerfisEEntradaInvalida() throws Exception {
        // Paciente não acessa prontuário, registro de médico, nem concorrência/segurança
        mockMvc.perform(get("/api/prontuarios/701")
                        .header("Authorization", "Bearer " + tokenPacienteA))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/auth/registro/medico")
                        .header("Authorization", "Bearer " + tokenPacienteA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Dr X\",\"crm\":\"CRM 1\",\"email\":\"x@med.ex\",\"senha\":\"SenhaForte123\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/concorrencia/simular")
                        .header("Authorization", "Bearer " + tokenPacienteA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalRequisicoes\":10,\"modoProtegido\":true}"))
                .andExpect(status().isForbidden());

        // Médico não acessa agenda nem consultas de outro médico, nem endpoints exclusivos da clínica
        mockMvc.perform(put("/api/medicos/999/agenda/" + LocalDate.now().plusDays(3))
                        .header("Authorization", "Bearer " + tokenMedico1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"horarios\":[\"09:00\"]}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/seguranca/auditoria")
                        .header("Authorization", "Bearer " + tokenMedico1))
                .andExpect(status().isForbidden());

        // Médico acessa seus próprios prontuários e consultas
        mockMvc.perform(get("/api/prontuarios/701")
                        .header("Authorization", "Bearer " + tokenMedico1))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/consultas/medico/1")
                        .header("Authorization", "Bearer " + tokenMedico1))
                .andExpect(status().isOk());

        // Entrada inválida (horário fora do padrão HH:mm) -> 400
        String payloadInvalido = """
                {
                  "pacienteId": 100,
                  "medicoId": 1,
                  "dataConsulta": "%s",
                  "horarioConsulta": "99:99"
                }
                """.formatted(LocalDate.now().plusDays(4));
        mockMvc.perform(post("/api/consultas")
                        .header("Authorization", "Bearer " + tokenPacienteA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payloadInvalido))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Etapa 4 e Reuso Módulo 3: UsuarioController não vaza senhaHash e Threads funcionam autenticadas como Clínica")
    void deveOcultarSenhaHashEPermitirThreadsParaClinica() throws Exception {
        mockMvc.perform(get("/api/usuarios/10")
                        .header("Authorization", "Bearer " + tokenPacienteA))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("senhaHash"))))
                .andExpect(content().string(not(containsString("$2a$"))));

        when(simuladorService.executarSimulacao(any())).thenReturn(
                SimulacaoResultadoDTO.builder()
                        .modo("PROTEGIDO_COM_LOCK")
                        .operacoesSolicitadas(10)
                        .operacoesConcluidas(1)
                        .operacoesRejeitadas(9)
                        .operacoesFalhas(0)
                        .inconsistenciasDetectadas(0)
                        .build()
        );

        mockMvc.perform(post("/api/concorrencia/simular")
                        .header("Authorization", "Bearer " + tokenClinica)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"totalRequisicoes\":10,\"modoProtegido\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operacoesConcluidas").value(1))
                .andExpect(jsonPath("$.operacoesRejeitadas").value(9))
                .andExpect(jsonPath("$.operacoesFalhas").value(0));
    }

    @Test
    @DisplayName("Etapa 7: Logout e suspensão de conta revogam sessões imediatamente")
    void deveRevogarSessoesNoLogoutENaSuspensao() throws Exception {
        // Logout revoga token imediatamente
        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + tokenPacienteB))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/consultas/paciente/200")
                        .header("Authorization", "Bearer " + tokenPacienteB))
                .andExpect(status().isUnauthorized());

        // Suspensão pela clínica bloqueia token ativo do Paciente A imediatamente
        mockMvc.perform(patch("/api/seguranca/usuarios/10/suspender")
                        .header("Authorization", "Bearer " + tokenClinica)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivo\":\"Teste de resposta a incidente\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false));

        mockMvc.perform(get("/api/consultas/paciente/100")
                        .header("Authorization", "Bearer " + tokenPacienteA))
                .andExpect(status().isUnauthorized());
    }
}
