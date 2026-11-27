const rawBase = (import.meta.env.VITE_API_URL ?? (import.meta.env.DEV ? '' : 'http://localhost:8085')).trim().replace(/\/$/, '');
const API_BASE = rawBase.endsWith('/api') ? rawBase.slice(0, -4) : rawBase;

const AUTH_TOKEN_KEY = 'medflow-auth-token-v1';

export function setAuthToken(token) {
  try {
    if (token) sessionStorage.setItem(AUTH_TOKEN_KEY, token);
    else sessionStorage.removeItem(AUTH_TOKEN_KEY);
  } catch {}
}

export function getAuthToken() {
  try {
    const direct = sessionStorage.getItem(AUTH_TOKEN_KEY);
    if (direct) return direct;
    const sessionId = sessionStorage.getItem('medflow-session-v1');
    const rawData = localStorage.getItem('medflow-react-v3');
    if (sessionId && rawData) {
      const parsed = JSON.parse(rawData);
      const acc = parsed?.accounts?.find((a) => a.id === sessionId);
      if (acc?.token) return acc.token;
    }
  } catch {}
  return null;
}

function authHeaders(extra = {}) {
  const token = getAuthToken();
  return {
    ...extra,
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
  };
}

async function handleResponse(response) {
  if (!response.ok) {
    let errorMsg = 'Ocorreu um erro na requisição.';
    try {
      const data = await response.json();
      errorMsg = data.message || data.error || (data.validationErrors ? Object.values(data.validationErrors).join(', ') : errorMsg);
    } catch {
      errorMsg = `Erro ${response.status}: ${response.statusText}`;
    }
    const err = new Error(errorMsg);
    err.status = response.status;
    throw err;
  }
  return response.json();
}

export async function apiLogin(email, senha) {
  const url = `${API_BASE}/api/auth/login`;
  const response = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: email.trim(), senha }),
  });
  return handleResponse(response);
}

export async function apiRegisterPatient(payload) {
  const url = `${API_BASE}/api/auth/registro/paciente`;
  const response = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  return handleResponse(response);
}

export async function apiRegisterDoctor(payload) {
  const url = `${API_BASE}/api/auth/registro/medico`;
  const response = await fetch(url, {
    method: 'POST',
    headers: authHeaders({ 'Content-Type': 'application/json' }),
    body: JSON.stringify(payload),
  });
  return handleResponse(response);
}

export async function apiLogout() {
  const url = `${API_BASE}/api/auth/logout`;
  const response = await fetch(url, {
    method: 'POST',
    headers: authHeaders({ 'Content-Type': 'application/json' }),
  });
  return handleResponse(response);
}

export async function apiMe() {
  const url = `${API_BASE}/api/auth/me`;
  const response = await fetch(url, { headers: authHeaders() });
  return handleResponse(response);
}

export async function apiUpdatePhoto(usuarioId, fotoBase64) {
  const url = `${API_BASE}/api/usuarios/${usuarioId}/foto`;
  const response = await fetch(url, {
    method: 'PUT',
    headers: authHeaders({ 'Content-Type': 'application/json' }),
    body: JSON.stringify({ fotoBase64 }),
  });
  return handleResponse(response);
}

export async function apiGetSpecialties() {
  const url = `${API_BASE}/api/especialidades`;
  const response = await fetch(url);
  return handleResponse(response);
}

export async function apiGetDoctors() {
  const url = `${API_BASE}/api/medicos`;
  const response = await fetch(url, { headers: authHeaders() });
  return handleResponse(response);
}

export function databaseId(value) {
  const id = String(value ?? '').replace(/^api-[dpc]-/, '');
  if (!/^[1-9][0-9]*$/.test(id)) throw new Error('Cadastro sem vínculo com o banco. Entre novamente com uma conta cadastrada.');
  return Number(id);
}

async function agendaRequest(path, method = 'GET', body) {
  return handleResponse(await fetch(`${API_BASE}/api${path}`, {
    method,
    headers: authHeaders({ 'Content-Type': 'application/json' }),
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
  }));
}

export const apiDoctorCatalog = () => agendaRequest('/medicos/catalogo');
export const apiGetAgenda = (id, date) => agendaRequest(`/medicos/${databaseId(id)}/agenda?data=${encodeURIComponent(date)}`);
export const apiGetAgendaLote = (id, dates) => agendaRequest(`/medicos/${databaseId(id)}/agenda/lote?datas=${dates.map(encodeURIComponent).join(',')}`);
export const apiSaveAgenda = (id, date, slots) => agendaRequest(`/medicos/${databaseId(id)}/agenda/${encodeURIComponent(date)}`, 'PUT', { horarios: slots });
export const apiAppointments = (role, id) => agendaRequest(`/consultas/${role}/${databaseId(id)}`);
export const apiBook = (body) => agendaRequest('/consultas', 'POST', body);
export const apiCancel = (id) => agendaRequest(`/consultas/${databaseId(id)}/cancelar`, 'PATCH', { motivo: 'Cancelado pelo usuário' });
export const mapAppointment = (c) => ({ id: `api-c-${c.id}`, doctorId: `api-d-${c.medicoId}`, patientId: `api-p-${c.pacienteId}`, date: c.dataConsulta, time: c.horarioConsulta, status: c.status === 'Nao compareceu' ? 'Não compareceu' : c.status, reason: c.motivo || '', type: c.tipo, createdAt: c.criadoEm });

export const apiReschedule = (id, body) => agendaRequest(`/consultas/${databaseId(id)}`, 'PUT', body);
export const apiStatus = (id, status) => agendaRequest(`/consultas/${databaseId(id)}/status`, 'PATCH', { status: status === 'Não compareceu' ? 'Nao compareceu' : status });

/**
 * Endpoints de Prontuários (Histórico Clínico, Anotações, Procedimentos)
 */
export const apiProntuariosMedico = (doctorId) => agendaRequest(`/prontuarios/medico/${databaseId(doctorId)}`);
export const apiProntuarioDetalhes = (id) => agendaRequest(`/prontuarios/${databaseId(id)}`);
export const apiObterOuCriarProntuario = (body) => agendaRequest('/prontuarios', 'POST', body);
export const apiSalvarAnotacaoProntuario = (id, body) => agendaRequest(`/prontuarios/${databaseId(id)}/anotacoes`, 'POST', body);
export const apiSalvarProcedimentoProntuario = (id, body) => agendaRequest(`/prontuarios/${databaseId(id)}/procedimentos`, 'POST', body);

/**
 * Endpoints de Concorrência e Observabilidade (Módulo 3)
 */
export const apiGetConcorrenciaMetricas = () => agendaRequest('/concorrencia/metricas');
export const apiGetConcorrenciaLogs = () => agendaRequest('/concorrencia/logs');
export const apiSimularConcorrencia = (body) => agendaRequest('/concorrencia/simular', 'POST', body);
export const apiResetarConcorrencia = () => agendaRequest('/concorrencia/resetar-metricas', 'POST');

/**
 * Endpoints de Segurança, Auditoria e Resposta a Incidentes (Módulo 4)
 */
export const apiGetAuditoriaSeguranca = (acao = 'TODOS', limite = 100) =>
  agendaRequest(`/seguranca/auditoria?acao=${encodeURIComponent(acao)}&limite=${limite}`);
export const apiGetAlertasSeguranca = () => agendaRequest('/seguranca/alertas');
export const apiGetUsuariosSeguranca = () => agendaRequest('/seguranca/usuarios');
export const apiSuspenderUsuario = (id, motivo) =>
  agendaRequest(`/seguranca/usuarios/${id}/suspender`, 'PATCH', motivo ? { motivo } : {});
export const apiReativarUsuario = (id) => agendaRequest(`/seguranca/usuarios/${id}/reativar`, 'PATCH');
export const apiRevogarSessoesUsuario = (id) => agendaRequest(`/seguranca/usuarios/${id}/revogar-sessoes`, 'POST');
