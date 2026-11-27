package com.medFlow.MedFlow.dto;

import java.time.OffsetDateTime;

/**
 * Alerta gerado automaticamente quando é detectada repetição de tentativas ou sequência suspeita.
 */
public record AlertaSegurancaDTO(
        String id,
        OffsetDateTime timestamp,
        String tipoAlerta,
        String severidade,
        String origem,
        int quantidadeEventos,
        String descricao
) {}
