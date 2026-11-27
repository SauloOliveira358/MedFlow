# Documentação da API REST — MedFlow

Base local: `http://localhost:8085` | Base produção: `https://medflow-bxid.onrender.com`  
Formato: JSON UTF-8 | Datas: `YYYY-MM-DD` | Horários: `HH:mm`  
Autenticação: `Authorization: Bearer <JWT>` (obtido em `POST /api/auth/login` ou `POST /api/auth/registro/paciente`).

---

## 1. Saúde e Catálogo Público

| Método e Caminho | Acesso | Descrição | Resposta |
|---|---|---|---|
| `GET /` | Público | Informações básicas da API | `200` |
| `GET /api/status` | Público | Saúde da API e conectividade com o banco (sem expor versão/stack) | `200` |
| `GET /api/especialidades` | Público | Lista especialidades médicas ativas | `200` |
| `GET /api/medicos/catalogo` | Público | Lista catálogo público de médicos (`MedicoCatalogoDTO`) | `200` |

## 2. Autenticação e Sessão (`/api/auth`)

| Método e Caminho | Acesso | Entrada | Resposta |
|---|---|---|---|
| `POST /api/auth/login` | Público | `{ email, senha }` | `200` (`LoginResponseDTO` com JWT), `401`, `429` (bloqueio após 5 falhas) |
| `POST /api/auth/registro/paciente` | Público | `RegistroPacienteDTO` | `201` (cria exclusivamente `paciente` + JWT), `400` |
| `POST /api/auth/registro/medico` | `clinica`, `admin` | `RegistroMedicoDTO` | `201`, `400`, `401`, `403` |
| `POST /api/auth/logout` | Autenticado | Header `Authorization` | `200` (revoga `jti` do token atual), `401` |
| `GET /api/auth/me` | Autenticado | Header `Authorization` | `200` (`UsuarioResponseDTO` sem `senhaHash`), `401` |

## 3. Consultas e Agendamentos (`/api/consultas`)

| Método e Caminho | Acesso e Escopo | Resposta |
|---|---|---|
| `GET /api/consultas/paciente/{pacienteId}` | `paciente` (apenas próprio ID) ou `clinica` | `200`, `401`, `403` |
| `GET /api/consultas/medico/{medicoId}` | `medico` (apenas próprio ID) ou `clinica` | `200`, `401`, `403` |
| `GET /api/consultas/{id}` | Dono da consulta (`paciente` ou `medico`) ou `clinica` | `200`, `401`, `403` (sem vazar dados), `404` (clínica) |
| `POST /api/consultas` | `paciente` (próprio `pacienteId`), `medico` (próprio `medicoId`) ou `clinica` | `201`, `400`, `401`, `403`, `409` (conflito de horário) |
| `PUT /api/consultas/{id}` | Dono da consulta ou `clinica` (reagendamento atômico) | `200`, `400`, `401`, `403`, `409` |
| `PATCH /api/consultas/{id}/status` | `medico` da consulta ou `clinica` (`paciente` sempre `403`) | `200`, `400`, `401`, `403` |
| `PATCH /api/consultas/{id}/cancelar` | Dono da consulta ou `clinica` | `200`, `400`, `401`, `403` |

## 4. Médicos e Agenda (`/api/medicos`)

| Método e Caminho | Acesso | Resposta |
|---|---|---|
| `GET /api/medicos`, `GET /api/medicos/{id}` | Autenticado | `200` (`MedicoCatalogoDTO`), `401`, `404` |
| `POST /api/medicos` | `clinica`, `admin` | `201`, `401`, `403` |
| `GET /api/medicos/{medicoId}/agenda?data=YYYY-MM-DD` | Autenticado | `200` (`AgendaResponseDTO`), `401` |
| `GET /api/medicos/{medicoId}/agenda/lote?datas=...` | Autenticado | `200`, `401` |
| `PUT /api/medicos/{medicoId}/agenda/{data}` | `medico` (apenas próprio ID) ou `clinica` | `200`, `400`, `401`, `403` |

## 5. Prontuários (`/api/prontuarios`)

| Método e Caminho | Acesso | Resposta |
|---|---|---|
| `GET /api/prontuarios/medico/{medicoId}` | `medico` (próprio ID) ou `clinica` | `200`, `401`, `403` |
| `GET /api/prontuarios/{id}` | `medico` dono ou `clinica` (`paciente` recebe `403`) | `200`, `401`, `403` |
| `POST /api/prontuarios` | `medico` (próprio `medicoId`) ou `clinica` | `201`, `401`, `403` |
| `POST /api/prontuarios/{id}/anotacoes` | `medico` dono ou `clinica` | `201`, `401`, `403` |
| `POST /api/prontuarios/{id}/procedimentos` | `medico` dono ou `clinica` | `201`, `401`, `403` |

## 6. Usuários (`/api/usuarios`) e Clínicas (`/api/clinicas`)

| Método e Caminho | Acesso | Resposta |
|---|---|---|
| `GET /api/usuarios/{id}` | Próprio usuário ou `clinica` | `200` (`UsuarioResponseDTO` sem `senhaHash`), `401`, `403` |
| `PUT /api/usuarios/{id}/foto`, `POST /api/usuarios/{id}/foto/upload`, `GET /api/usuarios/{id}/foto` | Próprio usuário ou `clinica` | `200`, `401`, `403` |
| `GET /api/clinicas`, `GET /api/clinicas/{id}` | Autenticado | `200`, `401`, `404` |
| `POST /api/clinicas`, `DELETE /api/clinicas/{id}` | `clinica`, `admin` | `201`/`204`, `401`, `403` |

## 7. Concorrência — Módulo 3 (`/api/concorrencia`)

| Método e Caminho | Acesso | Resposta |
|---|---|---|
| `GET /api/concorrencia/metricas` | `clinica`, `admin` | `200` (`ConcorrenciaMetricasDTO`), `401`, `403` |
| `GET /api/concorrencia/logs` | `clinica`, `admin` | `200` (`List<ConcorrenciaLogDTO>`), `401`, `403` |
| `POST /api/concorrencia/simular` | `clinica`, `admin` | `200` (`SimulacaoResultadoDTO`), `400`, `401`, `403` |
| `POST /api/concorrencia/resetar-metricas` | `clinica`, `admin` | `200`, `401`, `403` |

## 8. Segurança, Auditoria e Resposta a Incidentes — Módulo 4 (`/api/seguranca`)

| Método e Caminho | Acesso | Resposta |
|---|---|---|
| `GET /api/seguranca/auditoria?acao=TODOS&limite=100` | `clinica`, `admin` | `200` (`List<AuditoriaEventoDTO>` sanitizado), `401`, `403` |
| `GET /api/seguranca/alertas` | `clinica`, `admin` | `200` (`List<AlertaSegurancaDTO>`), `401`, `403` |
| `GET /api/seguranca/usuarios` | `clinica`, `admin` | `200` (`List<UsuarioResponseDTO>` sem `senhaHash`), `401`, `403` |
| `PATCH /api/seguranca/usuarios/{id}/suspender` | `clinica`, `admin` | `200` (desativa conta e revoga sessões), `400`, `401`, `403` |
| `PATCH /api/seguranca/usuarios/{id}/reativar` | `clinica`, `admin` | `200`, `401`, `403` |
| `POST /api/seguranca/usuarios/{id}/revogar-sessoes` | `clinica`, `admin` | `200` (invalida todos os tokens anteriores da conta), `401`, `403` |

---

## Códigos de Erro Padronizados

* `400 Bad Request`: erro de validação de campos (`@Valid`) ou violação de regra de negócio (`RegraNegocioException`).
* `401 Unauthorized`: token ausente, expirado, inválido, revogado ou credenciais incorretas.
* `403 Forbidden`: usuário autenticado sem perfil permitido ou tentando acessar recurso de outra conta (anti-IDOR), sem revelar dados de terceiros.
* `404 Not Found`: recurso não encontrado (retornado apenas dentro do escopo autorizado).
* `409 Conflict`: conflito de concorrência no agendamento de horário (`ConcorrenciaAgendamentoException` / índice único).
* `429 Too Many Requests`: bloqueio temporário por múltiplas tentativas de login inválidas.
* `500 Internal Server Error`: mensagem genérica pública com `traceId` de rastreamento, sem stack trace ou detalhes SQL.
