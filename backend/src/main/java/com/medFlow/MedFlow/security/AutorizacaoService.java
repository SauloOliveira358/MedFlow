package com.medFlow.MedFlow.security;

import com.medFlow.MedFlow.exception.AcessoNegadoException;
import com.medFlow.MedFlow.exception.RecursoNaoEncontradoException;
import com.medFlow.MedFlow.model.Consulta;
import com.medFlow.MedFlow.model.Prontuario;
import com.medFlow.MedFlow.repository.ConsultaRepository;
import com.medFlow.MedFlow.repository.ProntuarioRepository;
import com.medFlow.MedFlow.service.AuditoriaSegurancaService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Validação centralizada de autorização por perfil e posse de registro (prevenção contra IDOR).
 */
@Component
@RequiredArgsConstructor
public class AutorizacaoService {

    private final AuditoriaSegurancaService auditoriaSegurancaService;

    public AuthenticatedUser usuarioAtual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthenticatedUser user) {
            return user;
        }
        throw new AcessoNegadoException("Autenticação obrigatória para acessar este recurso.");
    }

    public AuthenticatedUser exigirClinica(HttpServletRequest request, String tipoRecurso, Long recursoId) {
        AuthenticatedUser user = usuarioAtual();
        if (!user.isClinica()) {
            registrarNegado(user, "ACESSO_NEGADO", tipoRecurso, recursoId, request,
                    "Perfil '" + user.perfil() + "' tentou executar ação exclusiva da clínica.");
            throw new AcessoNegadoException("Apenas a administração da clínica possui permissão para esta operação.");
        }
        return user;
    }

    public AuthenticatedUser exigirPacienteProprioOuClinica(Long pacienteId, HttpServletRequest request) {
        AuthenticatedUser user = usuarioAtual();
        if (user.isClinica()) {
            return user;
        }
        if (user.isPaciente() && Objects.equals(user.pacienteId(), pacienteId)) {
            return user;
        }
        registrarNegado(user, "ACESSO_NEGADO_IDOR", "Paciente", pacienteId, request,
                "Tentativa de acessar dados ou agendamentos de outro paciente.");
        throw new AcessoNegadoException("Você não tem permissão para acessar os registros de outro paciente.");
    }

    public AuthenticatedUser exigirMedicoProprioOuClinica(Long medicoId, HttpServletRequest request) {
        AuthenticatedUser user = usuarioAtual();
        if (user.isClinica()) {
            return user;
        }
        if (user.isMedico() && Objects.equals(user.medicoId(), medicoId)) {
            return user;
        }
        registrarNegado(user, "ACESSO_NEGADO_IDOR", "Medico", medicoId, request,
                "Tentativa de acessar ou alterar agenda/registros de outro médico.");
        throw new AcessoNegadoException("Você não tem permissão para acessar ou alterar registros de outro profissional.");
    }

    public Consulta exigirAcessoConsulta(Long consultaId, ConsultaRepository consultaRepository, HttpServletRequest request) {
        AuthenticatedUser user = usuarioAtual();
        var opt = consultaRepository.findById(consultaId);
        if (opt.isEmpty()) {
            if (user.isClinica()) {
                throw new RecursoNaoEncontradoException("Consulta não encontrada.");
            }
            registrarNegado(user, "ACESSO_NEGADO_IDOR", "Consulta", consultaId, request,
                    "Tentativa de acessar consulta inexistente ou de outra conta.");
            throw new AcessoNegadoException("Você não tem permissão para acessar ou alterar este agendamento.");
        }

        Consulta consulta = opt.get();
        if (user.isClinica()) {
            return consulta;
        }
        if (user.isPaciente() && consulta.getPaciente() != null && Objects.equals(consulta.getPaciente().getId(), user.pacienteId())) {
            return consulta;
        }
        if (user.isMedico() && consulta.getMedico() != null && Objects.equals(consulta.getMedico().getId(), user.medicoId())) {
            return consulta;
        }

        registrarNegado(user, "ACESSO_NEGADO_IDOR", "Consulta", consultaId, request,
                "Tentativa de consultar ou alterar agendamento pertencente a outra conta.");
        throw new AcessoNegadoException("Você não tem permissão para acessar ou alterar este agendamento.");
    }

    public Consulta exigirPermissaoAlterarStatusConsulta(Long consultaId, ConsultaRepository consultaRepository, HttpServletRequest request) {
        AuthenticatedUser user = usuarioAtual();
        if (user.isPaciente()) {
            registrarNegado(user, "ACESSO_NEGADO", "Consulta", consultaId, request,
                    "Paciente tentou alterar status clínico de consulta.");
            throw new AcessoNegadoException("Apenas o profissional ou a clínica podem alterar o status do atendimento.");
        }
        return exigirAcessoConsulta(consultaId, consultaRepository, request);
    }

    public Prontuario exigirAcessoProntuario(Long prontuarioId, ProntuarioRepository prontuarioRepository, HttpServletRequest request) {
        AuthenticatedUser user = usuarioAtual();
        if (user.isPaciente()) {
            registrarNegado(user, "ACESSO_NEGADO", "Prontuario", prontuarioId, request,
                    "Paciente tentou acessar prontuário clínico restrito.");
            throw new AcessoNegadoException("Pacientes não têm permissão para alterar ou acessar prontuários por esta rota.");
        }

        var opt = prontuarioRepository.findById(prontuarioId);
        if (opt.isEmpty()) {
            if (user.isClinica()) {
                throw new RecursoNaoEncontradoException("Prontuário não encontrado.");
            }
            registrarNegado(user, "ACESSO_NEGADO_IDOR", "Prontuario", prontuarioId, request,
                    "Tentativa de acesso a prontuário fora do escopo do médico.");
            throw new AcessoNegadoException("Você não tem permissão para acessar este prontuário.");
        }

        Prontuario prontuario = opt.get();
        if (user.isClinica()) {
            return prontuario;
        }
        if (user.isMedico() && prontuario.getMedico() != null && Objects.equals(prontuario.getMedico().getId(), user.medicoId())) {
            return prontuario;
        }

        registrarNegado(user, "ACESSO_NEGADO_IDOR", "Prontuario", prontuarioId, request,
                "Médico tentou acessar prontuário de outro profissional.");
        throw new AcessoNegadoException("Este prontuário pertence a outro profissional.");
    }

    public AuthenticatedUser exigirUsuarioProprioOuClinica(Long usuarioId, HttpServletRequest request) {
        AuthenticatedUser user = usuarioAtual();
        if (user.isClinica() || Objects.equals(user.usuarioId(), usuarioId)) {
            return user;
        }
        registrarNegado(user, "ACESSO_NEGADO_IDOR", "Usuario", usuarioId, request,
                "Tentativa de acessar ou alterar conta de outro usuário.");
        throw new AcessoNegadoException("Você não tem permissão para acessar ou alterar dados de outra conta.");
    }

    private void registrarNegado(AuthenticatedUser user, String acao, String tipoRecurso, Long recursoId,
                                 HttpServletRequest request, String detalhes) {
        auditoriaSegurancaService.registrar(
                user.usuarioId(),
                user.email(),
                user.perfil(),
                acao,
                tipoRecurso,
                recursoId,
                request,
                403,
                detalhes
        );
    }
}
