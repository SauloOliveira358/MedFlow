# Changelog

## 2026-11-27 — Módulo 4: Segurança, Acesso Remoto, Auditoria e Correção do Simulador de Threads

- **Autenticação JWT Real e Remoção de Backdoor**:
  - Implementação de `JwtTokenService` (HMAC-SHA256 stateless com `jti` único e suporte a revogação por token ou por usuário) e `JwtAuthenticationFilter`.
  - Remoção da validação de senha fixa/backdoor em `AuthService` e validação estrita com `BCryptPasswordEncoder`.
  - Adição de `POST /api/auth/logout` (revogação imediata de token) e `GET /api/auth/me`.
  - Integração automática do header `Authorization: Bearer <token>` em `frontend/medflow-frontend/src/services/api.js` e `DemoContext.jsx`.
- **Autorização na API (RBAC + Anti-IDOR)**:
  - `SecurityConfig` protege todas as rotas `/api/**` por perfil (`paciente`, `medico`, `clinica`/`admin`), retornando `401` e `403` JSON auditados.
  - `AutorizacaoService` valida posse de consultas, agendas, prontuários e contas de usuário no backend (bloqueando acesso de Paciente A a registros do Paciente B sem revelar dados).
  - Cadastro público em `BoasVindas.jsx` e `/api/auth/registro/paciente` restrito exclusivamente a pacientes; cadastro de médicos restrito à clínica.
- **Proteção de Dados, Segredos e CORS**:
  - Remoção de credenciais padrão hardcoded de `application.properties` (uso exclusivo de variáveis de ambiente `DB_*` e `JWT_SECRET`).
  - Criação de `UsuarioResponseDTO` e `@JsonIgnore` em `Usuario.senhaHash`; `MedicoController` passa a retornar `MedicoCatalogoDTO`; `StatusController` remove exposição de versão/exceções do banco.
  - `CorsConfig` restrito às origens explícitas configuradas e `GlobalExceptionHandler` com `traceId` em erros 500 sem exposição de stack/SQL.
- **Auditoria Sanitizada, Detecção de Anomalias e Resposta a Incidentes**:
  - `AuditoriaSegurancaService` com sanitização de segredos/tokens, detecção de força bruta (bloqueio `429` após 5 falhas em 15 min) e alertas de sequências `401`/`403`.
  - `SegurancaController` (`/api/seguranca/**`) e tela `PainelSeguranca.jsx` (`/clinica/seguranca`) para consultar auditoria, alertas, suspender/reativar contas e revogar sessões.
- **Correções no Simulador de Concorrência (Módulo 3)**:
  - Correção dos campos `tipo` e `motivo` invertidos em `SimuladorConcorrenciaService` (que causavam erro SQL `varchar(40)` em 100% das threads protegidas).
  - Preservação dos demais horários da agenda via `AgendaService.garantirHorarioDisponivel`, limpeza automática de simulação anterior no mesmo slot, separação de `operacoesFalhas`, registro de logs `RACE_CONDITION_DUPLICADO` no monitor e seletor de médico/ícone corrigido em `PainelConcorrencia.jsx`.
- **Testes e Documentação**:
  - Novos testes automatizados `SecurityModulo4Test` e `SimuladorConcorrenciaTest`.
  - Criação de `docs/MODULO_4.md` e atualização de `docs/back/API.md`, `docs/back/ARQUITETURA.md`, `README.md`, `CHANGELOG.md` e `AI_USAGE.md`.

## 2026-10-24 — Módulo 3: Concorrência e Processamento Simultâneo

- **Proteção contra Race Condition no Agendamento**:
  - Implementação de `AgendamentoLockManager` com travas reentrantes (`ReentrantLock`) na JVM indexadas por slot médico (`medicoId:data:horario`).
  - Bloqueio pessimista `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`) em `HorarioAgendaRepository` e `MedicoRepository`.
  - Índice único parcial físico no PostgreSQL (`idx_unico_medico_consulta_ativa`) garantindo integridade ACID como barreira final intransponível.
  - Exceção customizada `ConcorrenciaAgendamentoException` e tratamento em `GlobalExceptionHandler` retornando HTTP 409 Conflict estruturado.
- **Thread Pool e ExecutorService Gerenciado**:
  - `ThreadPoolConfig` com `medflowConcurrencyExecutor` (Core 8, Max 32, Fila 100, KeepAlive 60s, Shutdown gracioso de 30s) e política de rejeição com alertas de sobrecarga.
  - Demonstração prática do par `Thread` e `Runnable` através de `AgendamentoSimuladoTask`.
- **Segunda Aplicação Assíncrona**:
  - `ProcessamentoAssincronoService` com pool dedicado `asyncTaskExecutor` (`@Async`):
  - Emissão desacoplada de comprovante de agendamento digital com protocolo criptográfico único.
  - Notificações assíncronas persistidas no banco para médico e paciente.
  - Trilha de telemetria e auditoria em background em `eventos_auditoria`.
- **Observabilidade e Logs Estruturados**:
  - `ConcorrenciaMonitorService` com contadores atômicos e histórico circular em memória (últimos 150 registros).
  - Logs padronizados: `[Horário] [Thread] [Operação] [Médico] [Slot] [Paciente] [Duração] -> [Resultado]`.
- **Dashboard e Painel Técnico Integrado**:
  - Criação da página `PainelConcorrencia.jsx` acessível em `/concorrencia` e no menu da clínica `/clinica/concorrencia`.
  - Métricas em tempo real (solicitações, autorizados, conflitos evitados, latência média, status do pool).
  - Simulador interativo permitindo demonstrar a falha de Race Condition (Sem Lock) vs a solução íntegra (Com Proteção) para bancas avaliadoras.
- **Documentação do Módulo 3**:
  - Criação do documento `docs/MODULO_3.md` com análise de TOCTOU, Diagrama de Sequência UML, Diagrama de Arquitetura e tabela comparativa antes x depois.

## 2026-09-27 — Login e cadastro por perfil

- Tela inicial de login e cadastro público de paciente com entrada no agendamento.
- Conta administrativa da clínica para criar acessos de médicos; sem cadastro público de profissionais.
- Rotas e operações vinculadas à conta atual, saída de sessão e remoção da troca livre de perfil.
- Contas locais persistidas, senhas de teste em hash e migração dos dados demonstrativos existentes.
- Documentação de acessos e testes de cadastro, login e permissões do frontend.

## 2026-09-27 — React e três experiências

- Substituição do Angular por React/JavaScript/JSX com Vite; remoção do TypeScript da aplicação.
- Áreas /paciente, /medico e /clinica com menus, navegação e identidades de uso próprias.
- Agendamento em etapas, confirmação, reagendamento, cancelamento e status compartilhados por Context API.
- Agenda em dia/semana/mês, filtros, perfis, notificações, pacientes, equipe e prontuários fictícios.
- Prontuário com abas, anotações, procedimentos e visualização de documentos locais.
- Relatórios com filtros e exportação; configurações da clínica refletidas nas três áreas.
- Mobile com menu inferior, drawer acessível e tabelas convertidas em cards.
- Mocks: 10 pacientes, 8 especialistas, 8 especialidades, 20 consultas e 10 prontuários.
- Testes React e navegador, varredura de 25 rotas em 6 larguras e capturas de tela.
- Documentação atualizada em docs/front; docs/back sinalizada como referência histórica sem implementação.
- Nenhuma implementação de backend, banco ou API real.

## 2026-09-26 — Frontend demonstrativo (módulos 1 e 2, escopo parcial)

- Identidade MedFlow, símbolo SVG, login, navegação e layout responsivo.
- Dashboard com indicadores calculados e atalhos.
- Cadastro e edição de pacientes, profissionais, especialidades e perfis demonstrativos.
- Agenda com filtros, disponibilidade diária e consultas de 30 minutos.
- Criação, remarcação, cancelamento confirmado e conclusão de consultas.
- Validações de vínculos, conflito de horário, expediente e dados de cadastro.
- Persistência local, histórico e mensagens de erro/sucesso.
- Testes automatizados de regras e renderização.
- Documentação separada em docs/front e docs/back; backend documentado apenas como proposta.
