# MedFlow — Documentação Técnica do Módulo 4: Segurança, Acesso Remoto e Resposta a Incidentes

> **Projeto Integrador · Programação Orientada a Objetos II + Desenvolvimento de Soluções Remotas**  
> **Sistema**: MedFlow — Gestão Clínica e Agendamentos  
> **Foco**: Identidade, Autenticação, Autorização na API, Proteção de Canal/Dados/Segredos, Auditoria Sanitizada e Resposta a Incidentes  
> **Reuso do Módulo 3**: Controle de concorrência (`ReentrantLock`, `PESSIMISTIC_WRITE`, índice único parcial, `ThreadPoolTaskExecutor` e `@Async`) reutilizado integralmente e protegido sob perfil administrativo (`clinica`).

---

## Etapa 1 — Identificação de Ativos e Pontos de Exposição (`POO II + U04 S01`)

### 1.1 Inventário de Ativos Protegidos

| Ativo (Dado, Função ou Conta) | Quem deve acessar | O que pode fazer | Dano possível se acessado ou alterado indevidamente |
|---|---|---|---|
| **Credenciais e contas (`usuarios`)** | Próprio usuário (login) e Clínica (suspensão/reativação) | Autenticar com e-mail/senha; clínica pode suspender/reativar | Sequestro de conta, escalonamento de privilégio, vazamento de hashes (`senhaHash`) |
| **Dados cadastrais de pacientes (`pacientes`)** | Próprio paciente e Clínica | Paciente consulta/atualiza próprios dados; Clínica administra | Exposição de dados pessoais (nome, CPF, telefone, data de nascimento) — violação à LGPD |
| **Consultas e agendamentos (`consultas`)** | Paciente dono da consulta, Médico responsável e Clínica | Paciente cria/consulta/reagenda/cancela apenas as suas; Médico altera status das suas; Clínica gerencia todas | Consulta de histórico alheio (IDOR), cancelamento ou remarcação maliciosa de consultas de outro paciente |
| **Prontuários, anotações e procedimentos (`prontuarios`)** | Médico dono do prontuário e Clínica | Ler e registrar anotações/procedimentos clínicos | Vazamento ou adulteração de histórico clínico confidencial |
| **Agenda do médico (`agendas_medicos`, `horarios_agenda`)** | Leitura pública de disponibilidade; escrita pelo Médico dono e Clínica | Médico abre/edita seus próprios horários | Sabotagem ou indisponibilização indevida da agenda de outro profissional |
| **Cadastro de médicos (`POST /api/auth/registro/medico`)** | Apenas Clínica (`clinica` / `admin`) | Criar acessos profissionais com CRM | Criação de contas médicas falsas por visitantes públicos |
| **Painel de Concorrência & Threads (`/api/concorrencia/**`)** | Apenas Clínica (`clinica` / `admin`) | Visualizar métricas/logs, disparar simulador e resetar contadores | Sobrecarga proposital do pool de threads (DoS) e poluição da agenda de demonstração |
| **Auditoria & Resposta a Incidentes (`/api/seguranca/**`)** | Apenas Clínica (`clinica` / `admin`) | Consultar eventos, alertas, usuários; suspender contas e revogar sessões | Ocultação de rastros de ataque ou bloqueio indevido de contas legítimas |
| **Segredos (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`)** | Infraestrutura (Render / `.env` local fora do Git) | Conectar ao banco e assinar tokens JWT | Acesso direto irrestrito ao PostgreSQL ou forjamento de tokens de qualquer perfil |

### 1.2 Pontos de Passagem Reais
1. **Dispositivo do usuário (Navegador)** → envia credenciais e `Authorization: Bearer <JWT>` via **HTTPS/TLS**.
2. **Rede de acesso (Internet / ISP / Wi-Fi)** → tráfego criptografado por TLS.
3. **Frontend estático (Firebase Hosting — `med-flow-4599a.web.app`)** → entrega a SPA React (`RequerConta.jsx` e `api.js`), sem armazenar segredos de servidor.
4. **Backend API (Render — `medflow-bxid.onrender.com`, Spring Boot 4 / Java 21)** → aplica `CorsConfig`, `JwtAuthenticationFilter`, `SecurityConfig`, `AutorizacaoService`, validações `@Valid`, regras transacionais/concorrência e `AuditoriaSegurancaService`.
5. **Banco de dados (Supabase PostgreSQL, `aws-0-us-east-2.pooler.supabase.com:5432`)** → conexão via JDBC com `sslmode=require` (TLS), pool HikariCP e restrições relacionais/únicas.

---

## Etapa 2 — Diagrama de Acesso Remoto e Fronteiras de Confiança (`U04 S02`)

```mermaid
flowchart LR
    subgraph Z1["Zona Não Confiável: Cliente / Internet"]
        U["Navegador do Usuário<br/>(Paciente / Médico / Clínica)"]
        NET["Rede de Acesso Pública<br/>(Internet / TLS 1.2+ / 1.3)"]
    end

    subgraph Z2["Hospedagem Frontend (Terceiros: Google Firebase Hosting)"]
        FH["Firebase Hosting<br/>HTTPS: med-flow-4599a.web.app<br/>(SPA React + RequerConta.jsx)"]
    end

    subgraph Z3["Fronteira de Confiança da API (Terceiros: Render + Código da Equipe)"]
        TLS["Proxy TLS HTTPS (Render)<br/>medflow-bxid.onrender.com"]
        CORS["CorsConfig<br/>(Origens permitidas explícitas)"]
        JWT["JwtAuthenticationFilter<br/>(Validação HS256 + Revogação + Ativo)"]
        RBAC["SecurityConfig + AutorizacaoService<br/>(Perfis + Posse / Anti-IDOR)"]
        APP["Controllers & Services<br/>(Auth, Consultas, Agenda, Prontuários,<br/>Concorrência Módulo 3, Auditoria)"]
    end

    subgraph Z4["Fronteira de Confiança de Dados (Terceiros: Supabase)"]
        PG[("PostgreSQL Supabase<br/>JDBC + sslmode=require<br/>BCrypt + Índices Únicos + eventos_auditoria")]
    end

    U -->|"HTTPS"| NET
    NET -->|"1. Carrega SPA"| FH
    NET -->|"2. REST JSON + Bearer JWT"| TLS
    TLS -->|"HTTP interno"| CORS --> JWT --> RBAC --> APP
    APP -->|"3. JDBC sobre TLS (sslmode=require)<br/>Credenciais via env vars"| PG
```

### Divisão de Responsabilidades (Equipe vs Terceiros)
* **Administrado pela equipe (código e configuração da aplicação):** regras de `SecurityConfig`, `JwtTokenService`, `AutorizacaoService`, `CorsConfig`, `AuditoriaSegurancaService`, `GlobalExceptionHandler`, controles de concorrência do Módulo 3, frontend React (`api.js`, `DemoContext`, `PainelSeguranca`), testes automatizados e variáveis configuradas no painel do serviço.
* **Administrado por terceiros (infraestrutura de nuvem observada, não controlada diretamente pela equipe):** certificados TLS, roteamento e firewall de borda do **Firebase Hosting**, do **Render** e do **Supabase** (incluindo rede física e isolamento do cluster PostgreSQL).

---

## Etapa 3 — Autenticação e Autorização na API (`U04 S03`)

* **Autenticação ("quem é o usuário?"):**
  * `POST /api/auth/login` valida o e-mail e a senha exclusivamente com `BCryptPasswordEncoder.matches(...)` (sem senhas mestras ou backdoors).
  * Emite um **JWT assinado com HMAC-SHA256** (`JwtTokenService`) contendo `uid`, `email`, `perfil`, `pid`/`mid`/`cid`, `iat`, `exp` e `jti` único.
  * Em toda requisição protegida, `JwtAuthenticationFilter` verifica assinatura, expiração, lista de revogação (`logout` / `revogar-sessoes`) e confirma no banco que `usuario.ativo == true`.
* **Autorização ("o que esse usuário pode fazer?"):**
  * Esconder botões no frontend (`RequerConta.jsx` e menus) é apenas UX; **toda permissão é validada no servidor** por `SecurityConfig` + `AutorizacaoService`.

### Lista de Perfis e Matriz de Permissões

| Endpoint / Operação | Público | `paciente` | `medico` | `clinica` / `admin` | Validação de Escopo / Posse |
|---|---|---|---|---|---|
| `GET /`, `GET /api/status`, `GET /api/especialidades`, `GET /api/medicos/catalogo` | ✅ | ✅ | ✅ | ✅ | Dados públicos de catálogo e status sanitizado |
| `POST /api/auth/login`, `POST /api/auth/registro/paciente` | ✅ | ✅ | ✅ | ✅ | Cadastro público cria exclusivamente perfil `paciente` |
| `POST /api/auth/logout`, `GET /api/auth/me` | ❌ (401) | ✅ | ✅ | ✅ | Apenas usuário autenticado; logout revoga o `jti` atual |
| `POST /api/auth/registro/medico` | ❌ (401) | ❌ (403) | ❌ (403) | ✅ (201) | Exclusivo da administração da clínica |
| `GET /api/consultas/paciente/{id}` | ❌ (401) | ✅ próprio ID | ❌ (403) | ✅ | Paciente só lê seu `pacienteId`; outro ID retorna `403` |
| `GET /api/consultas/medico/{id}` | ❌ (401) | ❌ (403) | ✅ próprio ID | ✅ | Médico só lê seu `medicoId`; outro ID retorna `403` |
| `GET /api/consultas/{id}`, `PUT /api/consultas/{id}`, `PATCH /api/consultas/{id}/cancelar` | ❌ (401) | ✅ se dono | ✅ se médico da consulta | ✅ | Verifica posse na entidade `Consulta` antes de responder |
| `POST /api/consultas` | ❌ (401) | ✅ próprio `pacienteId` | ✅ próprio `medicoId` | ✅ | Rejeita tentativa de agendar em nome de terceiros (`403`) |
| `PATCH /api/consultas/{id}/status` | ❌ (401) | ❌ (403) | ✅ se médico da consulta | ✅ | Paciente nunca altera status clínico |
| `PUT /api/medicos/{id}/agenda/{data}` | ❌ (401) | ❌ (403) | ✅ próprio `medicoId` | ✅ | Médico não altera agenda de colega |
| `GET/POST /api/prontuarios/**` | ❌ (401) | ❌ (403) | ✅ próprio prontuário | ✅ | Paciente não acessa/altera rota clínica de prontuários |
| `GET/PUT/POST /api/usuarios/{id}*` | ❌ (401) | ✅ próprio `usuarioId` | ✅ próprio `usuarioId` | ✅ | Retorna `UsuarioResponseDTO` sem `senhaHash` |
| `/api/concorrencia/**` (Módulo 3) | ❌ (401) | ❌ (403) | ❌ (403) | ✅ | Apenas administração da clínica executa simulações/métricas |
| `/api/seguranca/**` (Módulo 4) | ❌ (401) | ❌ (403) | ❌ (403) | ✅ | Auditoria, alertas, suspensão e revogação de sessões |

---

## Etapa 4 — Proteção de Canal, Dados e Segredos (`U04 S03`)

1. **Canal TLS / HTTPS:** Em produção, o frontend é servido por HTTPS no Firebase Hosting (`https://med-flow-4599a.web.app`), a API pelo Render (`https://medflow-bxid.onrender.com`) e a conexão JDBC ao Supabase usa `sslmode=require`.
2. **Senhas com Hash:** Todas as senhas são armazenadas com `BCryptPasswordEncoder` (`senha_hash`), jamais em texto puro.
3. **DTOs Seguros:** `UsuarioResponseDTO` e `MedicoCatalogoDTO` substituem retornos de entidades JPA cruas, e `Usuario.senhaHash` possui `@JsonIgnore`.
4. **CORS Restrito:** `CorsConfig` lê a allowlist configurada em `medflow.cors.allowed-origins` sem usar wildcard `*` com `allowCredentials(true)`.
5. **Erros Sem Vazamento:** `GlobalExceptionHandler` devolve código `traceId` em erros 500 sem expor mensagens SQL ou stack traces ao cliente; `StatusController` não expõe versão exata do banco nem exceções brutas.
6. **Segredos Fora do Código:** `application.properties` não contém mais URL, usuário ou senha padrão do Supabase — todas as credenciais e `JWT_SECRET` são injetadas por `.env` local (ignorado pelo `.gitignore`) ou pelas *Environment Variables* do Render (`render.yaml` com `sync: false`).
7. **Dados Fictícios:** Toda a base de seed (`V2__seed_initial_data.sql`) e os testes utilizam exclusivamente pessoas, CPFs e contas fictícias (`@medflow.example`).

---

## Etapa 5 — Resultados dos Testes de Segurança (Permitido vs Negado)

Os testes automatizados em `backend/src/test/java/com/medFlow/MedFlow/SecurityModulo4Test.java` e `SimuladorConcorrenciaTest.java` validam os casos abaixo:

| Cenário / Função | Caso Permitido (Esperado / Obtido) | Caso Negado (Esperado / Obtido) |
|---|---|---|
| **Acesso anônimo à API protegida** | `GET /api/especialidades` → `200 OK` | `GET /api/consultas/paciente/100`, `/api/prontuarios/701`, `/api/concorrencia/metricas`, `/api/seguranca/auditoria` sem token → **`401 Unauthorized`** (sem vazar dados) |
| **Autenticação e remoção de backdoor** | Login com senha BCrypt correta → `200 OK` + JWT válido | Tentativa com senha errada ou antiga senha fixa `"Senha123"` → **`401 Unauthorized`**; log `LOGIN_NEGADO` sem gravar a senha |
| **Cenário específico MedFlow (Paciente A vs Paciente B — IDOR)** | Paciente A consulta `GET /api/consultas/paciente/100` e `GET /api/consultas/501` → **`200 OK`** | Paciente A tentando `GET /api/consultas/paciente/200`, `GET /api/consultas/502`, `PATCH /api/consultas/502/cancelar`, `PUT /api/consultas/502` ou `POST /api/consultas` com `pacienteId=200` → **`403 Forbidden`** sem revelar dados de B |
| **Perfis sem permissão (RBAC)** | Médico 1 acessa `GET /api/prontuarios/701` e `/api/consultas/medico/1` → **`200 OK`**; Clínica acessa `/api/concorrencia/simular` → **`200 OK`** | Paciente acessando prontuário, registro de médico ou simulador → **`403 Forbidden`**; Médico alterando agenda de outro médico (`999`) ou acessando `/api/seguranca/auditoria` → **`403 Forbidden`** |
| **Entrada inválida** | Agendamento válido (`HH:mm` futuro) → `201 Created` | Agendamento com `horarioConsulta: "99:99"` → **`400 Bad Request`** |
| **Não exposição de `senhaHash`** | `GET /api/usuarios/10` pelo próprio usuário → **`200 OK`** | Corpo JSON conferido: não contém `senhaHash` nem `$2a$` |
| **Reuso das Threads com Segurança (Módulo 3)** | Clínica autenticada dispara `POST /api/concorrencia/simular` (`10 threads`, `modoProtegido=true`) → **`200 OK`** (`1` autorizada, `9` rejeitadas, `0` falhas técnicas) | Sem token → **`401`**; Paciente/Médico → **`403`** |
| **Logout e Suspensão de Conta** | Sessão ativa com JWT válido → **`200 OK`** | Após `POST /api/auth/logout` ou `PATCH /api/seguranca/usuarios/10/suspender`, o mesmo token passa a retornar **`401 Unauthorized`** imediatamente |

---

## Etapa 6 — Registro, Monitoramento e Detecção de Anomalias (`U04 S04`)

* **Onde fica:** `AuditoriaSegurancaService` grava eventos no banco (`eventos_auditoria`), no buffer consultável em `GET /api/seguranca/auditoria` (painel `/clinica/seguranca`) e nos logs estruturados SLF4J com prefixo `[SEGURANCA]`.
* **Campos registrados:** timestamp, `usuarioId`, `emailUsuario`, `perfil`, `acao`, `tipoRecurso`, `recursoId`, `statusHttp`, `ipOrigem`, `userAgent` e `detalhes` sanitizados.
* **Sanitização:** Expressões contendo `Bearer <token>`, `senha=...`, `password=...` ou `secret=...` são redigidas para `[REDIGIDO]`; senhas e JWTs nunca entram em logs.

### Exemplos de Registros Sanitizados
```text
[SEGURANCA] [2026-11-27T17:10:02-03:00] [acao=LOGIN_NEGADO] [usuario=paciente.a@medflow.example] [perfil=paciente] [recurso=Auth:10] [status=401] [ip=198.51.100.24] Senha inválida informada na autenticação.
[SEGURANCA] [2026-11-27T17:10:15-03:00] [acao=ACESSO_NEGADO_IDOR] [usuario=paciente.a@medflow.example] [perfil=paciente] [recurso=Consulta:502] [status=403] [ip=198.51.100.24] Tentativa de consultar ou alterar agendamento pertencente a outra conta.
[SEGURANCA] [2026-11-27T17:11:00-03:00] [acao=CONTA_SUSPENSA] [usuario=admin@medflow.example] [perfil=clinica] [recurso=Usuario:10] [status=200] [ip=198.51.100.10] Conta #10 (paciente.a@medflow.example) suspensa e sessões revogadas.
```

### Detecção Automática de Sequências Suspeitas
1. **Força bruta no login:** 5 falhas (`LOGIN_NEGADO`) na mesma chave `(email + IP)` em 15 minutos geram o alerta `SEQUENCIA_SUSPEITA_FORCA_BRUTA` (severidade `ALTA`) e bloqueiam novas tentativas por **5 minutos** (`HTTP 429 Too Many Requests`).
2. **Enumeração / tentativa repetida de IDOR:** 5 respostas `401`/`403` na mesma origem em 10 minutos geram o alerta `SEQUENCIA_SUSPEITA_ACESSO_INDEVIDO` (severidade `MEDIA`) visível em `/clinica/seguranca`.

---

## Etapa 7 — Procedimento de Resposta a Incidentes e Recuperação (`U04 S04`)

| Passo | Ação Operacional no MedFlow | Responsável |
|---|---|---|
| **1. Identificar** | Acessar `/clinica/seguranca` (ou `GET /api/seguranca/alertas` e `/auditoria`), filtrar por `LOGIN_NEGADO`, `ACESSO_NEGADO` ou `ERROS`, anotar horário, IP de origem, conta alvo e `recursoId`. | Administrador da Clínica / Equipe Dev |
| **2. Conter (Bloquear/Suspender)** | No painel `/clinica/seguranca`, clicar em **Suspender Conta** (`PATCH /api/seguranca/usuarios/{id}/suspender`) ou **Revogar Sessões** (`POST /api/seguranca/usuarios/{id}/revogar-sessoes`), invalidando imediatamente todos os JWTs da conta afetada. | Administrador da Clínica |
| **3. Revogar / Trocar Segredos** | Se houver suspeita de exposição de segredo de infraestrutura: rotacionar `JWT_SECRET` (invalida todos os tokens emitidos), alterar `DB_PASSWORD` no painel do Supabase e atualizar as variáveis no Render. | Responsável Técnico / Infra |
| **4. Preservar Registros** | Exportar/preservar os registros de `eventos_auditoria` no PostgreSQL e os logs do serviço no Render antes de qualquer reinício destrutivo. | Responsável Técnico |
| **5. Restaurar Serviço/Dados** | Corrigir a causa raiz, implantar atualização, validar saúde via `GET /api/status` (`bancoConectado: true`) e restaurar registros afetados via backup/snapshot do Supabase caso tenha havido alteração indevida. | Equipe Dev |
| **6. Confirmar Normalidade** | Reativar conta legítima após troca de senha (`PATCH /api/seguranca/usuarios/{id}/reativar`), executar bateria `SecurityModulo4Test` + `SimuladorConcorrenciaTest` e confirmar login + agendamento + simulação de threads funcionando. | Equipe Dev + Clínica |

**O que foi testado em laboratório (`SecurityModulo4Test`):**
* Bloqueio automático `429` após 5 tentativas inválidas + geração de alerta.
* Revogação imediata de sessão via `POST /api/auth/logout` e via `PATCH /api/seguranca/usuarios/{id}/suspender` (token anteriormente válido passou a retornar `401` na requisição seguinte).

---

## Roteiro para Apresentação (Página 3 do Enunciado)

1. **Sistema e ativos:** explicar o MedFlow (`paciente`, `medico`, `clinica`) e os ativos protegidos (dados de pacientes, consultas, prontuários, credenciais e painel de concorrência).
2. **Diagrama remoto:** mostrar o fluxo `Navegador → Firebase Hosting (HTTPS) → Render API (HTTPS + CORS + JWT + RBAC/Posse) → Supabase PostgreSQL (TLS)` e apontar as fronteiras de confiança.
3. **Autenticação e autorização:** mostrar `JwtTokenService`, `JwtAuthenticationFilter`, `SecurityConfig` e `AutorizacaoService`.
4. **Demonstração permitida vs negada:**
   * Autenticar como **Paciente A** e consultar a própria consulta (`200 OK`).
   * Tentar consultar/cancelar a consulta do **Paciente B** trocando o ID na API → mostrar **`403 Forbidden`** sem vazar dados de B.
   * Mostrar que **Médico** acessa seus prontuários/agenda (`200`), mas recebe `403` em funções da Clínica, e que a **Clínica** executa o painel de Threads (`/clinica/concorrencia`) normalmente (`1` autorizada, `9` bloqueadas, `0` falhas).
5. **Auditoria e resposta a incidentes:** abrir `/clinica/seguranca`, mostrar o registro sanitizado do bloqueio `ACESSO_NEGADO_IDOR`, explicar a suspensão/revogação de conta e a troca de segredos.
6. **Limitações e melhorias futuras:** revogação em memória (em múltiplas instâncias evoluir para Redis/tabela de tokens revogados); adicionar MFA opcional e exportação CSV/JSON dos logs de auditoria.
