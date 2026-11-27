package com.medFlow.MedFlow.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Serviço de geração, validação e revogação de tokens JWT (HS256) sem segredos hardcoded no repositório.
 */
@Slf4j
@Service
public class JwtTokenService {

    private static final String HMAC_ALG = "HmacSHA256";
    private static final String HEADER_B64 = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
    private static final Pattern STRING_CLAIM = Pattern.compile("\"([^\"]+)\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"");
    private static final Pattern NUMBER_CLAIM = Pattern.compile("\"([^\"]+)\"\\s*:\\s*(-?\\d+)");

    private final byte[] signingKey;
    private final long expirationSeconds;
    private final ConcurrentHashMap<String, Instant> revokedTokenIds = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Instant> userRevokedBefore = new ConcurrentHashMap<>();

    public JwtTokenService(
            @Value("${medflow.security.jwt-secret:}") String configuredSecret,
            @Value("${medflow.security.jwt-expiration-seconds:28800}") long expirationSeconds) {
        this.expirationSeconds = Math.max(300L, expirationSeconds);
        byte[] keyBytes = configuredSecret != null ? configuredSecret.trim().getBytes(StandardCharsets.UTF_8) : new byte[0];
        if (keyBytes.length < 32) {
            byte[] generated = new byte[32];
            new SecureRandom().nextBytes(generated);
            this.signingKey = generated;
            log.warn("[SEGURANCA] JWT_SECRET ausente ou curto (<32 bytes). Chave efêmera segura gerada em memória para esta instância.");
        } else {
            this.signingKey = keyBytes;
        }
    }

    public String generateToken(AuthenticatedUser user) {
        long now = Instant.now().getEpochSecond();
        long exp = now + expirationSeconds;
        String jti = (user.jti() != null && !user.jti().isBlank()) ? user.jti() : UUID.randomUUID().toString();

        StringBuilder json = new StringBuilder("{");
        appendStr(json, "sub", String.valueOf(user.usuarioId())).append(',');
        appendNum(json, "uid", user.usuarioId()).append(',');
        appendStr(json, "email", user.email()).append(',');
        appendStr(json, "perfil", user.perfil()).append(',');
        if (user.pacienteId() != null) appendNum(json, "pid", user.pacienteId()).append(',');
        if (user.medicoId() != null) appendNum(json, "mid", user.medicoId()).append(',');
        if (user.clinicaId() != null) appendNum(json, "cid", user.clinicaId()).append(',');
        appendNum(json, "iat", now).append(',');
        appendNum(json, "exp", exp).append(',');
        appendStr(json, "jti", jti);
        json.append('}');

        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(json.toString().getBytes(StandardCharsets.UTF_8));
        String signingInput = HEADER_B64 + "." + payloadB64;
        String signatureB64 = sign(signingInput);
        return signingInput + "." + signatureB64;
    }

    public Optional<AuthenticatedUser> parseAndValidate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            String headerJson = new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8);
            if (!headerJson.contains("\"HS256\"")) {
                return Optional.empty();
            }

            String signingInput = parts[0] + "." + parts[1];
            byte[] expectedSig = signBytes(signingInput);
            byte[] providedSig = Base64.getUrlDecoder().decode(parts[2]);
            if (!MessageDigest.isEqual(expectedSig, providedSig)) {
                return Optional.empty();
            }

            String payloadJson = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            Map<String, String> strClaims = new HashMap<>();
            Map<String, Long> numClaims = new HashMap<>();
            parseFlatClaims(payloadJson, strClaims, numClaims);

            Long uid = numClaims.get("uid");
            Long exp = numClaims.get("exp");
            Long iat = numClaims.get("iat");
            String email = strClaims.get("email");
            String perfil = strClaims.get("perfil");
            String jti = strClaims.get("jti");

            if (uid == null || exp == null || email == null || perfil == null || jti == null) {
                return Optional.empty();
            }

            Instant now = Instant.now();
            if (exp <= now.getEpochSecond()) {
                return Optional.empty();
            }

            limparExpirados(now);
            if (revokedTokenIds.containsKey(jti)) {
                return Optional.empty();
            }

            Instant revokedBefore = userRevokedBefore.get(uid);
            if (revokedBefore != null && iat != null && iat <= revokedBefore.getEpochSecond()) {
                return Optional.empty();
            }

            return Optional.of(new AuthenticatedUser(
                    uid,
                    email,
                    perfil,
                    numClaims.get("pid"),
                    numClaims.get("mid"),
                    numClaims.get("cid"),
                    jti
            ));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    public void revogarToken(String jti, Instant expiresAt) {
        if (jti != null && !jti.isBlank()) {
            revokedTokenIds.put(jti, expiresAt != null ? expiresAt : Instant.now().plusSeconds(expirationSeconds));
        }
    }

    public void revogarSessoesUsuario(Long usuarioId) {
        if (usuarioId != null) {
            userRevokedBefore.put(usuarioId, Instant.now());
        }
    }

    public void limparRevogacoes() {
        revokedTokenIds.clear();
        userRevokedBefore.clear();
    }

    private void limparExpirados(Instant now) {
        revokedTokenIds.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
    }

    private String sign(String input) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(signBytes(input));
    }

    private byte[] signBytes(String input) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(signingKey, HMAC_ALG));
            return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("Falha ao assinar/verificar token JWT.", e);
        }
    }

    private static StringBuilder appendStr(StringBuilder sb, String key, String value) {
        sb.append('"').append(escapeJson(key)).append("\":\"").append(escapeJson(value)).append('"');
        return sb;
    }

    private static StringBuilder appendNum(StringBuilder sb, String key, Long value) {
        sb.append('"').append(escapeJson(key)).append("\":").append(value);
        return sb;
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static void parseFlatClaims(String json, Map<String, String> strClaims, Map<String, Long> numClaims) {
        Matcher sm = STRING_CLAIM.matcher(json);
        while (sm.find()) {
            strClaims.put(sm.group(1), sm.group(2).replace("\\\"", "\"").replace("\\\\", "\\"));
        }
        Matcher nm = NUMBER_CLAIM.matcher(json);
        while (nm.find()) {
            try {
                numClaims.put(nm.group(1), Long.parseLong(nm.group(2)));
            } catch (NumberFormatException ignored) {
            }
        }
    }
}
