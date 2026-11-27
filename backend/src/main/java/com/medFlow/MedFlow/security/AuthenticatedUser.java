package com.medFlow.MedFlow.security;

/**
 * Identidade autenticada extraída do JWT e validada pelo filtro de segurança.
 */
public record AuthenticatedUser(
        Long usuarioId,
        String email,
        String perfil,
        Long pacienteId,
        Long medicoId,
        Long clinicaId,
        String jti
) {
    public boolean isClinica() {
        return "clinica".equalsIgnoreCase(perfil) || "admin".equalsIgnoreCase(perfil);
    }

    public boolean isMedico() {
        return "medico".equalsIgnoreCase(perfil);
    }

    public boolean isPaciente() {
        return "paciente".equalsIgnoreCase(perfil);
    }

    public String getRoleAuthority() {
        if (perfil == null || perfil.isBlank()) {
            return "ROLE_ANONIMO";
        }
        return "ROLE_" + perfil.trim().toUpperCase();
    }
}
