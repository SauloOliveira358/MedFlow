# MedFlow · Cuidado que conecta

Frontend React conectado ao backend Spring Boot para autenticação JWT, autorização por perfil e posse, regras transacionais, processamento concorrente (Módulo 3) e segurança/auditoria (Módulo 4) com banco PostgreSQL / Supabase.

---

## 🔒 Módulo 4 — Segurança, Acesso Remoto e Resposta a Incidentes

O Módulo 4 consolida o MedFlow com controles de segurança aplicados diretamente no backend e integrados ao frontend:
* **Autenticação JWT Stateless (`HS256`) + BCrypt**: Tokens assinados com segredo de ambiente (`JWT_SECRET`), expiração configurável, revogação imediata no logout e remoção de qualquer senha fixa/backdoor.
* **Autorização na API (RBAC + Anti-IDOR)**: Validação no servidor de perfis (`paciente`, `medico`, `clinica`) e de posse de registros individuais (`AutorizacaoService`) — impedindo que um Paciente A acesse ou altere agendamentos do Paciente B.
* **Proteção de Dados e Segredos**: `UsuarioResponseDTO` e `@JsonIgnore` em `senhaHash`, `CorsConfig` com origens explícitas, `GlobalExceptionHandler` sem vazamento de SQL/stack trace e remoção de credenciais hardcoded de `application.properties`.
* **Auditoria Sanitizada e Detecção de Anomalias**: `AuditoriaSegurancaService` registra login negado, acessos 401/403, alterações críticas e erros sem gravar senhas ou tokens, com detecção automática de força bruta (`HTTP 429`) e painel em `/clinica/seguranca`.
* **Reuso Validado das Threads (Módulo 3)**: O simulador e o painel `/clinica/concorrencia` permanecem funcionais e protegidos exclusivamente para o perfil `clinica`.
* **Documentação Oficial do Módulo 4**: Consulte ativos, diagrama remoto com fronteiras de confiança, matriz de permissões, testes e plano de resposta a incidentes em [docs/MODULO_4.md](docs/MODULO_4.md).

---

## 🚀 Módulo 3 — Concorrência e Processamento Simultâneo

* **Proteção contra Race Condition (Double Booking)**: `ReentrantLock` granular na JVM + `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`) + índice único parcial no PostgreSQL (`idx_unico_medico_consulta_ativa`).
* **Thread Pool Gerenciado e Assincronismo**: `medflowConcurrencyExecutor` e `asyncTaskExecutor` (`@Async`) para comprovantes, notificações e auditoria.
* **Painel Técnico**: Interface em `/clinica/concorrencia` com métricas em tempo real, seletor de médico, console de logs e simulador de disputa de vagas.
* **Documentação Oficial do Módulo 3**: [docs/MODULO_3.md](docs/MODULO_3.md).

---

## Executar

### 1. Variáveis de Ambiente
Copie [.env.example](.env.example) para `.env` na raiz do projeto (nunca commite o `.env`) e preencha:
* `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (PostgreSQL / Supabase)
* `JWT_SECRET` (chave secreta forte com pelo menos 32 caracteres)

### 2. Backend (Spring Boot + Java 21)
```powershell
.\backend\mvnw.cmd -f backend\pom.xml spring-boot:run
```
Disponível em: `http://localhost:8085` | Swagger UI: `http://localhost:8085/swagger-ui.html`

### 3. Frontend (React 19 + Vite)
Requisitos: Node 22.12+ ou 24 e npm.

```powershell
Set-Location frontend\medflow-frontend
npm ci
npm start
```
Abra `http://localhost:4200` para entrar.

| Área | Rota | Experiência |
|---|---|---|
| Paciente | `/paciente` | Agendamento, consultas próprias, histórico, notificações e perfil |
| Médico / especialista | `/medico` | Agenda em dia/semana/mês, pacientes, prontuários, atendimentos e perfil |
| Clínica | `/clinica` | Agenda geral, agendamentos, equipe, prontuários, relatórios e configurações |
| Concorrência (Mód. 3) | `/clinica/concorrencia` | Dashboard de threads, métricas do pool, logs e simulador de carga |
| Segurança & Auditoria (Mód. 4) | `/clinica/seguranca` | Alertas suspeitos, trilha de auditoria sanitizada e suspensão/revogação de contas |

Veja o [guia de acessos](docs/front/ACESSO.md).

## Verificar

```powershell
# Backend (unitários, segurança Módulo 4 e simulador Módulo 3)
.\backend\mvnw.cmd -f backend\pom.xml -Dtest="AgendaAgendamentoTest,SecurityModulo4Test,SimuladorConcorrenciaTest" test

# Frontend
Set-Location frontend\medflow-frontend
npm test
npm run build
```

[Documentação Módulo 4](docs/MODULO_4.md) · [Documentação Módulo 3](docs/MODULO_3.md) · [Documentação da API](docs/back/API.md) · [Arquitetura](docs/back/ARQUITETURA.md) · [Changelog](CHANGELOG.md) · [Uso de IA](AI_USAGE.md)
