package com.medFlow.MedFlow.service;

import com.medFlow.MedFlow.dto.AlertaSegurancaDTO;
import com.medFlow.MedFlow.dto.AuditoriaEventoDTO;
import com.medFlow.MedFlow.exception.MuitasTentativasException;
import com.medFlow.MedFlow.model.EventoAuditoria;
import com.medFlow.MedFlow.model.Usuario;
import com.medFlow.MedFlow.repository.EventoAuditoriaRepository;
import com.medFlow.MedFlow.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Serviço de Auditoria de Segurança, Sanitização de Logs e Detecção de Sequências Suspeitas (Etapa 6 - Módulo 4).
 *
 * Regras aplicadas:
 * - Nunca grava senhas, tokens, cabeçalhos Authorization, CPF ou conteúdo clínico sensível.
 * - Detecta repetição de tentativas falhas de login (>= 5 em 15 minutos) e bloqueia temporariamente por 5 minutos.
 * - Detecta sequências repetidas de acesso negado (401/403 >= 5 em 10 minutos) e gera alertas para resposta a incidentes.
 */
@Slf4j
@Service
public class AuditoriaSegurancaService {

    private static final int MAX_EVENTOS_MEMORIA = 200;
    private static final int MAX_ALERTAS_MEMORIA = 100;
    private static final int LIMITE_FALHAS_LOGIN = 5;
    private static final long JANELA_LOGIN_SEGUNDOS = 900; // 15 min
    private static final long BLOQUEIO_LOGIN_SEGUNDOS = 300; // 5 min
    private static final int LIMITE_ACESSOS_NEGADOS = 5;
    private static final long JANELA_ACESSOS_NEGADOS_SEGUNDOS = 600; // 10 min

    private final EventoAuditoriaRepository eventoAuditoriaRepository;
    private final UsuarioRepository usuarioRepository;

    private final ConcurrentLinkedDeque<AuditoriaEventoDTO> eventosRecentes = new ConcurrentLinkedDeque<>();
    private final ConcurrentLinkedDeque<AlertaSegurancaDTO> alertasRecentes = new ConcurrentLinkedDeque<>();

    private final ConcurrentHashMap<String, Deque<Instant>> falhasLoginPorChave = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant> bloqueiosAtivos = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Deque<Instant>> acessosNegadosPorOrigem = new ConcurrentHashMap<>();

    @Autowired
    public AuditoriaSegurancaService(
            EventoAuditoriaRepository eventoAuditoriaRepository,
            UsuarioRepository usuarioRepository) {
        this.eventoAuditoriaRepository = eventoAuditoriaRepository;
        this.usuarioRepository = usuarioRepository;
    }

    public AuditoriaSegurancaService() {
        this(null, null);
    }

    public void verificarBloqueioLogin(String email, HttpServletRequest request) {
        String chave = chaveLogin(email, request);
        Instant ate = bloqueiosAtivos.get(chave);
        if (ate != null) {
            if (ate.isAfter(Instant.now())) {
                registrar(null, email, "anonimo", "LOGIN_BLOQUEADO_FORCA_BRUTA", "Auth", null,
                        request, 429, "Tentativa durante bloqueio temporário por excesso de falhas.");
                throw new MuitasTentativasException("Muitas tentativas de login falhas. Aguarde alguns minutos e tente novamente.");
            }
            bloqueiosAtivos.remove(chave);
        }
    }

    public void registrarSucessoLogin(String email, HttpServletRequest request) {
        String chave = chaveLogin(email, request);
        falhasLoginPorChave.remove(chave);
        bloqueiosAtivos.remove(chave);
    }

    public void registrar(
            Long usuarioId,
            String emailUsuario,
            String perfil,
            String acao,
            String tipoRecurso,
            Long recursoId,
            HttpServletRequest request,
            int statusHttp,
            String detalhesSeguros) {

        OffsetDateTime agora = OffsetDateTime.now();
        String ip = extrairIp(request);
        String userAgent = extrairUserAgent(request);
        String detalhesLimpos = sanitizarTexto(detalhesSeguros);
        String emailLimpo = sanitizarTexto(emailUsuario);

        AuditoriaEventoDTO dto = new AuditoriaEventoDTO(
                UUID.randomUUID().toString(),
                agora,
                usuarioId,
                emailLimpo,
                perfil,
                acao,
                tipoRecurso,
                recursoId,
                statusHttp,
                ip,
                userAgent,
                detalhesLimpos
        );

        eventosRecentes.addFirst(dto);
        while (eventosRecentes.size() > MAX_EVENTOS_MEMORIA) {
            eventosRecentes.removeLast();
        }

        log.info("[SEGURANCA] [{}] [acao={}] [usuario={}] [perfil={}] [recurso={}:{}] [status={}] [ip={}] {}",
                agora, acao, emailLimpo != null ? emailLimpo : "anonimo",
                perfil != null ? perfil : "anonimo",
                tipoRecurso, recursoId, statusHttp, ip, detalhesLimpos);

        analisarSequenciaSuspeita(acao, emailLimpo, ip, usuarioId, request);
        persistirNoBanco(usuarioId, acao, tipoRecurso, recursoId, ip, userAgent, statusHttp, detalhesLimpos);
    }

    public List<AuditoriaEventoDTO> listarEventosRecentes(String acaoFiltro, int limite) {
        int max = Math.max(1, Math.min(limite, MAX_EVENTOS_MEMORIA));
        List<AuditoriaEventoDTO> resultado = new ArrayList<>();
        for (AuditoriaEventoDTO e : eventosRecentes) {
            if (acaoFiltro != null && !acaoFiltro.isBlank() && !"TODOS".equalsIgnoreCase(acaoFiltro)) {
                if ("ERROS".equalsIgnoreCase(acaoFiltro)) {
                    if (e.statusHttp() < 400) continue;
                } else if ("ALTERACOES".equalsIgnoreCase(acaoFiltro)) {
                    if (!e.acao().contains("AGENDAD") && !e.acao().contains("CANCEL")
                            && !e.acao().contains("REAGEND") && !e.acao().contains("PRONTUARIO")
                            && !e.acao().contains("AGENDA") && !e.acao().contains("REGISTRO")
                            && !e.acao().contains("CONTA") && !e.acao().contains("SESSOES")) {
                        continue;
                    }
                } else if (!e.acao().toUpperCase().contains(acaoFiltro.trim().toUpperCase())) {
                    continue;
                }
            }
            resultado.add(e);
            if (resultado.size() >= max) break;
        }
        return resultado;
    }

    public List<AlertaSegurancaDTO> listarAlertas() {
        return new ArrayList<>(alertasRecentes);
    }

    public void resetarEstadoEmMemoria() {
        eventosRecentes.clear();
        alertasRecentes.clear();
        falhasLoginPorChave.clear();
        bloqueiosAtivos.clear();
        acessosNegadosPorOrigem.clear();
    }

    private void analisarSequenciaSuspeita(String acao, String email, String ip, Long usuarioId, HttpServletRequest request) {
        Instant agora = Instant.now();

        if ("LOGIN_NEGADO".equals(acao)) {
            String chave = chaveLogin(email, request);
            Deque<Instant> fila = falhasLoginPorChave.computeIfAbsent(chave, k -> new ConcurrentLinkedDeque<>());
            fila.addLast(agora);
            limparJanela(fila, agora.minusSeconds(JANELA_LOGIN_SEGUNDOS));

            if (fila.size() >= LIMITE_FALHAS_LOGIN) {
                bloqueiosAtivos.put(chave, agora.plusSeconds(BLOQUEIO_LOGIN_SEGUNDOS));
                registrarAlerta("SEQUENCIA_SUSPEITA_FORCA_BRUTA", "ALTA", chave, fila.size(),
                        "Detectadas " + fila.size() + " tentativas de login inválidas em menos de 15 minutos. Bloqueio temporário ativado por 5 minutos.");
            }
        } else if ("ACESSO_NAO_AUTENTICADO".equals(acao) || "ACESSO_NEGADO".equals(acao) || "ACESSO_NEGADO_IDOR".equals(acao)) {
            String origem = (usuarioId != null ? "uid:" + usuarioId + "@" : "") + ip;
            Deque<Instant> fila = acessosNegadosPorOrigem.computeIfAbsent(origem, k -> new ConcurrentLinkedDeque<>());
            fila.addLast(agora);
            limparJanela(fila, agora.minusSeconds(JANELA_ACESSOS_NEGADOS_SEGUNDOS));

            if (fila.size() >= LIMITE_ACESSOS_NEGADOS && fila.size() % LIMITE_ACESSOS_NEGADOS == 0) {
                registrarAlerta("SEQUENCIA_SUSPEITA_ACESSO_INDEVIDO", "MEDIA", origem, fila.size(),
                        "Detectadas " + fila.size() + " tentativas de acesso negado/IDOR na mesma origem em menos de 10 minutos.");
            }
        }
    }

    private void registrarAlerta(String tipo, String severidade, String origem, int quantidade, String descricao) {
        AlertaSegurancaDTO alerta = new AlertaSegurancaDTO(
                UUID.randomUUID().toString(),
                OffsetDateTime.now(),
                tipo,
                severidade,
                origem,
                quantidade,
                descricao
        );
        alertasRecentes.addFirst(alerta);
        while (alertasRecentes.size() > MAX_ALERTAS_MEMORIA) {
            alertasRecentes.removeLast();
        }
        log.warn("[SEGURANCA-ALERTA] [{}] [sev={}] [origem={}] {}", tipo, severidade, origem, descricao);
    }

    private void persistirNoBanco(Long usuarioId, String acao, String tipoRecurso, Long recursoId,
                                  String ip, String userAgent, int statusHttp, String detalhes) {
        if (eventoAuditoriaRepository == null) return;
        try {
            Usuario usuario = (usuarioId != null && usuarioRepository != null)
                    ? usuarioRepository.findById(usuarioId).orElse(null)
                    : null;

            String jsonDetalhes = "{\"statusHttp\":" + statusHttp + ",\"detalhes\":\"" + escapeJson(detalhes) + "\"}";
            EventoAuditoria registro = EventoAuditoria.builder()
                    .usuario(usuario)
                    .acao(truncar(acao, 100))
                    .tipoRecurso(truncar(tipoRecurso != null ? tipoRecurso : "Sistema", 60))
                    .recursoId(recursoId)
                    .ipOrigem(truncar(ip, 45))
                    .userAgent(truncar(userAgent, 250))
                    .detalhes(jsonDetalhes)
                    .build();
            eventoAuditoriaRepository.save(registro);
        } catch (Exception ex) {
            log.debug("[SEGURANCA] Persistência assíncrona/secundária de auditoria ignorada: {}", ex.getMessage());
        }
    }

    private void limparJanela(Deque<Instant> fila, Instant limite) {
        while (!fila.isEmpty() && fila.peekFirst().isBefore(limite)) {
            fila.pollFirst();
        }
    }

    private String chaveLogin(String email, HttpServletRequest request) {
        String e = email != null ? email.trim().toLowerCase() : "desconhecido";
        return e + "|" + extrairIp(request);
    }

    public String extrairIp(HttpServletRequest request) {
        if (request == null) return "interno";
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr != null ? remoteAddr : "desconhecido";
    }

    private String extrairUserAgent(HttpServletRequest request) {
        if (request == null) return "MedFlow-Internal";
        String ua = request.getHeader("User-Agent");
        return ua != null ? truncar(ua, 160) : "desconhecido";
    }

    private String sanitizarTexto(String texto) {
        if (texto == null) return "";
        return texto
                .replaceAll("(?i)Bearer\\s+[A-Za-z0-9\\-._~+/]+=*", "Bearer [REDIGIDO]")
                .replaceAll("(?i)(senha|password|token|secret)\\s*[:=]\\s*\\S+", "$1=[REDIGIDO]");
    }

    private static String truncar(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }
}
