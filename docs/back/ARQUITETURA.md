# Arquitetura Atual do MedFlow (Módulos 1 a 4)

O **MedFlow** utiliza uma arquitetura cliente-servidor desacoplada com persistência relacional no PostgreSQL (Supabase), controle estrito de concorrência (Módulo 3) e segurança ponta a ponta com JWT, RBAC, anti-IDOR e auditoria sanitizada (Módulo 4).

## Diagrama de Acesso Remoto e Fronteiras de Confiança

```mermaid
flowchart LR
    U["Navegador do Usuário<br/>(Paciente / Médico / Clínica)"] -->|HTTPS| FH["Firebase Hosting<br/>SPA React 19 + Vite<br/>(Terceiros)"]
    U -->|HTTPS + Bearer JWT| RN["Render Web Service<br/>Spring Boot 4 + Java 21<br/>(CORS + JWT + RBAC + Posse)"]
    RN -->|JDBC + sslmode=require| DB[("Supabase PostgreSQL<br/>Tabelas, Locks e Auditoria<br/>(Terceiros)")]
```

Para o detalhamento completo das fronteiras de confiança, inventário de ativos e matriz de permissões, consulte [docs/MODULO_4.md](../MODULO_4.md).

## Camadas do Backend (`backend/src/main/java/com/medFlow/MedFlow`)

* `config/`: `SecurityConfig` (filtro stateless, entrada `401`/`403` auditada e regras por rota) e `CorsConfig` (allowlist explícita de origens).
* `security/`: `JwtTokenService` (assinatura `HS256` e revogação), `JwtAuthenticationFilter`, `AuthenticatedUser` e `AutorizacaoService` (validação de perfil e posse contra IDOR).
* `controller/`: endpoints REST (`AuthController`, `ConsultaController`, `AgendaController`, `ProntuarioController`, `MedicoController`, `UsuarioController`, `ClinicaController`, `EspecialidadeController`, `ConcorrenciaController`, `SegurancaController`, `StatusController`, `RootController`).
* `service/`: regras de negócio, transações (`@Transactional`), autenticação BCrypt sem backdoors e `AuditoriaSegurancaService` (logs sanitizados e detecção de força bruta / sequências suspeitas).
* `concorrencia/`: `AgendamentoLockManager`, `ThreadPoolConfig`, `ProcessamentoAssincronoService`, `ConcorrenciaMonitorService` e `SimuladorConcorrenciaService`.
* `repository/` e `model/`: entidades JPA e repositórios com bloqueios pessimistas (`PESSIMISTIC_WRITE`) e migrações Flyway (`V1` e `V2`).
* `exception/`: exceções de domínio (`AutenticacaoException`, `AcessoNegadoException`, `MuitasTentativasException`, `ConcorrenciaAgendamentoException`, `RegraNegocioException`, `RecursoNaoEncontradoException`) tratadas no `GlobalExceptionHandler`.
