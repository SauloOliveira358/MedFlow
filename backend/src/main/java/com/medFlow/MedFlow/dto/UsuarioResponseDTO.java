package com.medFlow.MedFlow.dto;

import com.medFlow.MedFlow.model.Usuario;

import java.time.OffsetDateTime;

/**
 * DTO seguro de usuário: nunca expõe senhaHash nem credenciais internas.
 */
public record UsuarioResponseDTO(
        Long id,
        String email,
        String perfil,
        String fotoUrl,
        Boolean ativo,
        OffsetDateTime ultimoLoginEm,
        OffsetDateTime criadoEm
) {
    public static UsuarioResponseDTO from(Usuario usuario) {
        return new UsuarioResponseDTO(
                usuario.getId(),
                usuario.getEmail(),
                usuario.getPerfil(),
                usuario.getFotoUrl(),
                usuario.getAtivo(),
                usuario.getUltimoLoginEm(),
                usuario.getCriadoEm()
        );
    }
}
