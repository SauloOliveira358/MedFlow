package com.medFlow.MedFlow.service;

import com.medFlow.MedFlow.dto.LoginRequestDTO;
import com.medFlow.MedFlow.dto.LoginResponseDTO;
import com.medFlow.MedFlow.dto.RegistroMedicoDTO;
import com.medFlow.MedFlow.dto.RegistroPacienteDTO;
import com.medFlow.MedFlow.exception.AutenticacaoException;
import com.medFlow.MedFlow.exception.RegraNegocioException;
import com.medFlow.MedFlow.model.*;
import com.medFlow.MedFlow.repository.*;
import com.medFlow.MedFlow.security.AuthenticatedUser;
import com.medFlow.MedFlow.security.JwtTokenService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final MedicoRepository medicoRepository;
    private final PacienteRepository pacienteRepository;
    private final ClinicaRepository clinicaRepository;
    private final EspecialidadeRepository especialidadeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final AuditoriaSegurancaService auditoriaSegurancaService;

    @Transactional
    public LoginResponseDTO autenticar(LoginRequestDTO dto) {
        return autenticar(dto, null);
    }

    @Transactional
    public LoginResponseDTO autenticar(LoginRequestDTO dto, HttpServletRequest request) {
        String email = dto.getEmail().trim().toLowerCase();
        auditoriaSegurancaService.verificarBloqueioLogin(email, request);

        Optional<Usuario> usuarioOpt = usuarioRepository.findByEmailIgnoreCase(email);

        if (usuarioOpt.isEmpty()) {
            auditoriaSegurancaService.registrar(
                    null, email, "anonimo", "LOGIN_NEGADO", "Auth", null,
                    request, 401, "Tentativa de login com e-mail não cadastrado."
            );
            throw new AutenticacaoException("E-mail ou senha incorretos. Confira e tente novamente.");
        }

        Usuario usuario = usuarioOpt.get();

        if (Boolean.FALSE.equals(usuario.getAtivo())) {
            auditoriaSegurancaService.registrar(
                    usuario.getId(), usuario.getEmail(), usuario.getPerfil(), "LOGIN_CONTA_SUSPENSA", "Usuario", usuario.getId(),
                    request, 401, "Tentativa de login em conta suspensa ou desativada."
            );
            throw new AutenticacaoException("Esta conta está suspensa ou desativada no sistema.");
        }

        boolean senhaValida = passwordEncoder.matches(dto.getSenha(), usuario.getSenhaHash());
        if (!senhaValida) {
            auditoriaSegurancaService.registrar(
                    usuario.getId(), usuario.getEmail(), usuario.getPerfil(), "LOGIN_NEGADO", "Auth", usuario.getId(),
                    request, 401, "Senha inválida informada na autenticação."
            );
            throw new AutenticacaoException("E-mail ou senha incorretos. Confira e tente novamente.");
        }

        usuario.setUltimoLoginEm(OffsetDateTime.now());
        usuarioRepository.save(usuario);

        auditoriaSegurancaService.registrarSucessoLogin(email, request);
        auditoriaSegurancaService.registrar(
                usuario.getId(), usuario.getEmail(), usuario.getPerfil(), "LOGIN_SUCESSO", "Auth", usuario.getId(),
                request, 200, "Autenticação concluída com emissão de token JWT."
        );

        return construirRespostaLogin(usuario);
    }

    @Transactional
    public LoginResponseDTO cadastrarPaciente(RegistroPacienteDTO dto) {
        return cadastrarPaciente(dto, null);
    }

    @Transactional
    public LoginResponseDTO cadastrarPaciente(RegistroPacienteDTO dto, HttpServletRequest request) {
        String email = dto.getEmail().trim().toLowerCase();

        if (usuarioRepository.existsByEmailIgnoreCase(email)) {
            throw new RegraNegocioException("Este e-mail já possui uma conta cadastrada. Entre com sua senha.");
        }

        if (dto.getCpf() != null && !dto.getCpf().isBlank()) {
            if (pacienteRepository.findByCpf(dto.getCpf().trim()).isPresent()) {
                throw new RegraNegocioException("Já existe um paciente cadastrado com este CPF.");
            }
        }

        Usuario usuario = Usuario.builder()
                .email(email)
                .senhaHash(passwordEncoder.encode(dto.getSenha()))
                .perfil("paciente")
                .fotoUrl(dto.getFotoBase64())
                .ativo(true)
                .ultimoLoginEm(OffsetDateTime.now())
                .build();
        usuario = usuarioRepository.save(usuario);

        LocalDate dataNascimento = LocalDate.of(1995, 1, 1);
        if (dto.getDataNascimento() != null && !dto.getDataNascimento().isBlank()) {
            try {
                dataNascimento = LocalDate.parse(dto.getDataNascimento().trim());
            } catch (DateTimeParseException ignored) {
            }
        }

        Paciente paciente = Paciente.builder()
                .usuario(usuario)
                .nome(dto.getNome().trim())
                .email(email)
                .cpf(dto.getCpf() != null ? dto.getCpf().trim() : null)
                .dataNascimento(dataNascimento)
                .telefone(dto.getTelefone() != null ? dto.getTelefone().trim() : "")
                .fotoUrl(dto.getFotoBase64())
                .ativo(true)
                .build();
        paciente = pacienteRepository.save(paciente);

        auditoriaSegurancaService.registrar(
                usuario.getId(), usuario.getEmail(), "paciente", "REGISTRO_PACIENTE", "Paciente", paciente.getId(),
                request, 201, "Novo paciente cadastrado com sucesso."
        );

        return construirRespostaLogin(usuario);
    }

    @Transactional
    public LoginResponseDTO cadastrarMedico(RegistroMedicoDTO dto) {
        return cadastrarMedico(dto, null);
    }

    @Transactional
    public LoginResponseDTO cadastrarMedico(RegistroMedicoDTO dto, HttpServletRequest request) {
        String email = dto.getEmail().trim().toLowerCase();
        String crm = dto.getCrm().trim().toUpperCase();

        if (usuarioRepository.existsByEmailIgnoreCase(email)) {
            throw new RegraNegocioException("Este e-mail já possui uma conta cadastrada.");
        }

        if (medicoRepository.findByCrm(crm).isPresent()) {
            throw new RegraNegocioException("Este registro profissional (CRM) já está cadastrado.");
        }

        Especialidade especialidade = resolverEspecialidade(dto);
        Clinica clinica = clinicaRepository.findAll().stream().findFirst().orElse(null);

        Usuario usuario = Usuario.builder()
                .email(email)
                .senhaHash(passwordEncoder.encode(dto.getSenha()))
                .perfil("medico")
                .fotoUrl(dto.getFotoBase64())
                .ativo(true)
                .ultimoLoginEm(OffsetDateTime.now())
                .build();
        usuario = usuarioRepository.save(usuario);

        String nomeCompleto = dto.getNome().trim().replaceAll("^(?i)(dr\\(a\\)\\.?|dra?\\.?)\\s*", "").trim();
        String[] partes = nomeCompleto.split("\\s+");
        String primeiroNome = partes.length > 1 ? partes[0] + " " + partes[1] : partes[0];

        Medico medico = Medico.builder()
                .usuario(usuario)
                .clinica(clinica)
                .especialidade(especialidade)
                .nome(nomeCompleto)
                .primeiroNome(primeiroNome)
                .crm(crm)
                .email(email)
                .telefone(dto.getTelefone() != null ? dto.getTelefone().trim() : "")
                .biografia(dto.getBiografia() != null && !dto.getBiografia().isBlank()
                        ? dto.getBiografia().trim()
                        : "Atendimento acolhedor e humanizado com foco no paciente.")
                .avaliacao("5,0")
                .fotoUrl(dto.getFotoBase64())
                .nomeConsultorio(dto.getNomeConsultorio() != null && !dto.getNomeConsultorio().isBlank()
                        ? dto.getNomeConsultorio().trim()
                        : "Consultório " + primeiroNome)
                .endereco(dto.getEndereco() != null && !dto.getEndereco().isBlank()
                        ? dto.getEndereco().trim()
                        : "Rua das Flores, 120 · Funcionários, Belo Horizonte - MG")
                .latitude(dto.getLatitude() != null ? dto.getLatitude() : -19.9227)
                .longitude(dto.getLongitude() != null ? dto.getLongitude() : -43.9451)
                .horarioInicio(LocalTime.of(8, 0))
                .horarioFim(LocalTime.of(18, 0))
                .duracaoConsultaMinutos(30)
                .ativo(true)
                .build();
        medico = medicoRepository.save(medico);

        auditoriaSegurancaService.registrar(
                usuario.getId(), usuario.getEmail(), "medico", "REGISTRO_MEDICO", "Medico", medico.getId(),
                request, 201, "Profissional médico cadastrado pela administração da clínica."
        );

        return construirRespostaLogin(usuario);
    }

    public void logout(AuthenticatedUser user, HttpServletRequest request) {
        if (user != null) {
            jwtTokenService.revogarToken(user.jti(), null);
            auditoriaSegurancaService.registrar(
                    user.usuarioId(), user.email(), user.perfil(), "LOGOUT", "Auth", user.usuarioId(),
                    request, 200, "Sessão encerrada e token JWT revogado."
            );
        }
    }

    private Especialidade resolverEspecialidade(RegistroMedicoDTO dto) {
        if (dto.getEspecialidadeId() != null) {
            Optional<Especialidade> esp = especialidadeRepository.findById(dto.getEspecialidadeId());
            if (esp.isPresent()) return esp.get();
        }

        if (dto.getEspecialidadeNome() != null && !dto.getEspecialidadeNome().isBlank()) {
            String nome = dto.getEspecialidadeNome().trim();
            return especialidadeRepository.findByNomeIgnoreCase(nome)
                    .orElseGet(() -> especialidadeRepository.save(
                            Especialidade.builder()
                                    .nome(nome)
                                    .descricao("Especialidade médica de " + nome)
                                    .icone("stethoscope")
                                    .cor("sage")
                                    .ativo(true)
                                    .build()
                    ));
        }

        return especialidadeRepository.findAll().stream().findFirst()
                .orElseGet(() -> especialidadeRepository.save(
                        Especialidade.builder()
                                .nome("Clínica Geral")
                                .descricao("Cuidado integral e preventivo à saúde")
                                .icone("stethoscope")
                                .cor("sage")
                                .ativo(true)
                                .build()
                ));
    }

    private LoginResponseDTO construirRespostaLogin(Usuario usuario) {
        LoginResponseDTO.LoginResponseDTOBuilder builder = LoginResponseDTO.builder()
                .usuarioId(usuario.getId())
                .email(usuario.getEmail())
                .perfil(usuario.getPerfil())
                .fotoUrl(usuario.getFotoUrl());

        Long medicoId = null;
        Long pacienteId = null;
        Long clinicaId = null;

        if ("medico".equalsIgnoreCase(usuario.getPerfil())) {
            var medicoOpt = medicoRepository.findByUsuarioId(usuario.getId())
                    .or(() -> medicoRepository.findByEmailIgnoreCase(usuario.getEmail()));
            if (medicoOpt.isPresent()) {
                Medico medico = medicoOpt.get();
                medicoId = medico.getId();
                builder.medicoId(medico.getId());
                builder.nome(medico.getNome());
                builder.crm(medico.getCrm());
                builder.telefone(medico.getTelefone());
                if (medico.getEspecialidade() != null) {
                    builder.especialidade(medico.getEspecialidade().getNome());
                }
                if (medico.getClinica() != null) {
                    clinicaId = medico.getClinica().getId();
                    builder.clinicaId(clinicaId);
                }
                if (medico.getFotoUrl() != null && !medico.getFotoUrl().isBlank()) {
                    builder.fotoUrl(medico.getFotoUrl());
                }
            }
        } else if ("paciente".equalsIgnoreCase(usuario.getPerfil())) {
            var pacienteOpt = pacienteRepository.findByUsuarioId(usuario.getId())
                    .or(() -> pacienteRepository.findByEmailIgnoreCase(usuario.getEmail()));
            if (pacienteOpt.isPresent()) {
                Paciente paciente = pacienteOpt.get();
                pacienteId = paciente.getId();
                builder.pacienteId(paciente.getId());
                builder.nome(paciente.getNome());
                builder.telefone(paciente.getTelefone());
                if (paciente.getFotoUrl() != null && !paciente.getFotoUrl().isBlank()) {
                    builder.fotoUrl(paciente.getFotoUrl());
                }
            }
        } else if ("clinica".equalsIgnoreCase(usuario.getPerfil()) || "admin".equalsIgnoreCase(usuario.getPerfil())) {
            var clinicaOpt = clinicaRepository.findByEmail(usuario.getEmail())
                    .or(() -> clinicaRepository.findAll().stream().findFirst());
            if (clinicaOpt.isPresent()) {
                Clinica clinica = clinicaOpt.get();
                clinicaId = clinica.getId();
                builder.clinicaId(clinica.getId());
                builder.nome(clinica.getNome());
                if (clinica.getFotoLogoUrl() != null) {
                    builder.fotoUrl(clinica.getFotoLogoUrl());
                }
            }
        }

        AuthenticatedUser authUser = new AuthenticatedUser(
                usuario.getId(),
                usuario.getEmail(),
                usuario.getPerfil(),
                pacienteId,
                medicoId,
                clinicaId,
                UUID.randomUUID().toString()
        );
        String token = jwtTokenService.generateToken(authUser);
        builder.token(token);

        LoginResponseDTO response = builder.build();
        if (response.getNome() == null || response.getNome().isBlank()) {
            response.setNome(usuario.getEmail().split("@")[0]);
        }
        return response;
    }
}
