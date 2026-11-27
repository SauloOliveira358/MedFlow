package com.medFlow.MedFlow.dto;

import java.time.OffsetDateTime;

/**
 * Evento de auditoria sanitizado para monitoramento e resposta a incidentes (Etapa 6 - Módulo 4).
 */
public record AuditoriaEventoDTO(
        String id,
        OffsetDateTime timestamp,
        Long usuarioId,
        String emailUsuario,
        String perfil,
        String acao,
        String tipoRecurso,
        Long recursoId,
        int statusHttp,
        String ipOrigem,
        String userAgent,
        String detalhes
) {}
