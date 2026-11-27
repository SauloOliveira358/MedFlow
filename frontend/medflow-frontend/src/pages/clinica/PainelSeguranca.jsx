import { useState, useEffect, useCallback } from 'react';
import Icone from '../../components/common/Icone';
import { useDemo } from '../../context/DemoContext';
import {
  apiGetAuditoriaSeguranca,
  apiGetAlertasSeguranca,
  apiGetUsuariosSeguranca,
  apiSuspenderUsuario,
  apiReativarUsuario,
  apiRevogarSessoesUsuario,
} from '../../services/api';

export default function PainelSeguranca() {
  const { account, notify } = useDemo();
  const [eventos, setEventos] = useState([]);
  const [alertas, setAlertas] = useState([]);
  const [usuarios, setUsuarios] = useState([]);
  const [filtro, setFiltro] = useState('TODOS');
  const [carregando, setCarregando] = useState(true);
  const [erro, setErro] = useState('');

  const carregar = useCallback(async () => {
    try {
      setErro('');
      const [ev, al, us] = await Promise.all([
        apiGetAuditoriaSeguranca(filtro, 120),
        apiGetAlertasSeguranca(),
        apiGetUsuariosSeguranca(),
      ]);
      setEventos(Array.isArray(ev) ? ev : []);
      setAlertas(Array.isArray(al) ? al : []);
      setUsuarios(Array.isArray(us) ? us : []);
    } catch (err) {
      setErro(err.message || 'Não foi possível carregar os registros de segurança.');
    } finally {
      setCarregando(false);
    }
  }, [filtro]);

  useEffect(() => {
    carregar();
    const timer = setInterval(carregar, 6000);
    return () => clearInterval(timer);
  }, [carregar]);

  const acaoUsuario = async (fn, mensagemOk) => {
    try {
      await fn();
      notify(mensagemOk);
      await carregar();
    } catch (err) {
      setErro(err.message);
      notify(err.message, 'error');
    }
  };

  const totalLoginsNegados = eventos.filter((e) => e.acao?.includes('LOGIN_NEGADO')).length;
  const totalAcessosNegados = eventos.filter((e) => e.statusHttp === 401 || e.statusHttp === 403).length;

  return (
    <div style={{ padding: '24px', maxWidth: '1280px', margin: '0 auto' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '24px', flexWrap: 'wrap', gap: '16px' }}>
        <div>
          <span style={{ fontSize: '12px', fontWeight: '700', textTransform: 'uppercase', letterSpacing: '1px', color: 'var(--sage-dark, #0d9488)' }}>
            MÓDULO 4 · SEGURANÇA, AUDITORIA E RESPOSTA A INCIDENTES
          </span>
          <h1 style={{ fontSize: '28px', fontWeight: '800', margin: '4px 0', color: 'var(--ink, #134e4a)' }}>
            Central de Segurança & Auditoria
          </h1>
          <p style={{ color: 'var(--muted, #4b5563)', margin: 0 }}>
            Monitoramento de acessos, detecção de sequências suspeitas e contenção imediata de contas comprometidas.
          </p>
        </div>
        <button type="button" onClick={carregar} className="button ghost" style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
          <Icone name="clock" size={16} />
          Atualizar
        </button>
      </div>

      {erro && (
        <p className="error-message" role="alert" style={{ marginBottom: '16px' }}>
          {erro}
        </p>
      )}

      {/* Cards de resumo */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '16px', marginBottom: '24px' }}>
        <div className="panel" style={{ padding: '18px', borderRadius: '12px', background: 'var(--surface-card, #fff)', border: '1px solid var(--border-card, #e5e7eb)' }}>
          <small style={{ color: 'var(--muted, #6b7280)', fontWeight: '600', textTransform: 'uppercase' }}>Eventos Sanitizados</small>
          <div style={{ fontSize: '30px', fontWeight: '800', color: 'var(--ink, #111827)', margin: '6px 0' }}>{eventos.length}</div>
          <span style={{ fontSize: '12px', color: '#059669' }}>Sem senhas ou tokens nos logs</span>
        </div>

        <div className="panel" style={{ padding: '18px', borderRadius: '12px', background: 'var(--surface-card, #fff)', border: '1px solid var(--border-card, #e5e7eb)' }}>
          <small style={{ color: 'var(--muted, #6b7280)', fontWeight: '600', textTransform: 'uppercase' }}>Logins Negados</small>
          <div style={{ fontSize: '30px', fontWeight: '800', color: '#d97706', margin: '6px 0' }}>{totalLoginsNegados}</div>
          <span style={{ fontSize: '12px', color: '#d97706' }}>Tentativas inválidas auditadas</span>
        </div>

        <div className="panel" style={{ padding: '18px', borderRadius: '12px', background: 'var(--surface-card, #fff)', border: '1px solid var(--border-card, #e5e7eb)' }}>
          <small style={{ color: 'var(--muted, #6b7280)', fontWeight: '600', textTransform: 'uppercase' }}>Bloqueios 401 / 403</small>
          <div style={{ fontSize: '30px', fontWeight: '800', color: '#dc2626', margin: '6px 0' }}>{totalAcessosNegados}</div>
          <span style={{ fontSize: '12px', color: '#dc2626' }}>Acessos negados pela API</span>
        </div>

        <div className="panel" style={{ padding: '18px', borderRadius: '12px', background: 'var(--surface-card, #fff)', border: '1px solid var(--border-card, #e5e7eb)' }}>
          <small style={{ color: 'var(--muted, #6b7280)', fontWeight: '600', textTransform: 'uppercase' }}>Alertas Suspeitos</small>
          <div style={{ fontSize: '30px', fontWeight: '800', color: alertas.length > 0 ? '#dc2626' : '#059669', margin: '6px 0' }}>{alertas.length}</div>
          <span style={{ fontSize: '12px', color: alertas.length > 0 ? '#dc2626' : '#059669' }}>
            {alertas.length > 0 ? 'Sequência suspeita detectada' : 'Nenhuma anomalia ativa'}
          </span>
        </div>
      </div>

      {/* Alertas de Sequências Suspeitas */}
      <div className="panel" style={{ padding: '20px', borderRadius: '14px', background: 'var(--surface-card, #fff)', border: '1px solid var(--border-card, #e5e7eb)', marginBottom: '24px' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '12px' }}>
          <Icone name="alert" size={20} />
          <h2 style={{ fontSize: '18px', fontWeight: '800', margin: 0 }}>Alertas de Repetição & Sequências Suspeitas (Etapa 6)</h2>
        </div>
        {alertas.length === 0 ? (
          <p style={{ margin: 0, color: 'var(--muted, #6b7280)', fontSize: '14px' }}>
            Nenhuma sequência suspeita detectada até o momento (limiar: 5 falhas de login ou 5 acessos 401/403 repetidos).
          </p>
        ) : (
          <div style={{ display: 'grid', gap: '10px' }}>
            {alertas.map((a) => (
              <div key={a.id} style={{ padding: '12px 14px', borderRadius: '10px', border: '1px solid #fca5a5', background: 'var(--surface-subtle, #fef2f2)' }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', gap: '8px', flexWrap: 'wrap' }}>
                  <strong style={{ color: '#b91c1c' }}>[{a.severidade}] {a.tipoAlerta}</strong>
                  <small style={{ color: 'var(--muted, #6b7280)' }}>{new Date(a.timestamp).toLocaleString()}</small>
                </div>
                <p style={{ margin: '6px 0 0', fontSize: '13px', color: 'var(--ink, #1f2937)' }}>
                  Origem: <code>{a.origem}</code> · Eventos: <b>{a.quantidadeEventos}</b> — {a.descricao}
                </p>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* Resposta a Incidentes: Contas & Revogação */}
      <div className="panel" style={{ padding: '20px', borderRadius: '14px', background: 'var(--surface-card, #fff)', border: '1px solid var(--border-card, #e5e7eb)', marginBottom: '24px' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', marginBottom: '12px' }}>
          <Icone name="lock" size={20} />
          <h2 style={{ fontSize: '18px', fontWeight: '800', margin: 0 }}>Resposta a Incidentes — Contas & Sessões (Etapa 7)</h2>
        </div>
        <div style={{ overflowX: 'auto' }}>
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: '13px' }}>
            <thead>
              <tr style={{ textAlign: 'left', borderBottom: '1px solid var(--border-card, #e5e7eb)' }}>
                <th style={{ padding: '10px 8px' }}>ID</th>
                <th style={{ padding: '10px 8px' }}>E-mail</th>
                <th style={{ padding: '10px 8px' }}>Perfil</th>
                <th style={{ padding: '10px 8px' }}>Status</th>
                <th style={{ padding: '10px 8px' }}>Ações de Contenção</th>
              </tr>
            </thead>
            <tbody>
              {usuarios.map((u) => {
                const isPropria = `user-${u.id}` === account?.id;
                return (
                  <tr key={u.id} style={{ borderBottom: '1px solid var(--border-card, #f3f4f6)' }}>
                    <td style={{ padding: '10px 8px' }}>#{u.id}</td>
                    <td style={{ padding: '10px 8px' }}>{u.email}</td>
                    <td style={{ padding: '10px 8px', textTransform: 'uppercase', fontWeight: '600' }}>{u.perfil}</td>
                    <td style={{ padding: '10px 8px' }}>
                      <span style={{ fontWeight: '700', color: u.ativo ? '#059669' : '#dc2626' }}>
                        {u.ativo ? 'Ativa' : 'Suspensa'}
                      </span>
                    </td>
                    <td style={{ padding: '10px 8px', display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                      <button
                        type="button"
                        className="button ghost"
                        onClick={() => acaoUsuario(() => apiRevogarSessoesUsuario(u.id), `Sessões de ${u.email} revogadas.`)}
                        style={{ padding: '6px 10px', fontSize: '12px' }}
                      >
                        Revogar Sessões
                      </button>
                      {u.ativo ? (
                        <button
                          type="button"
                          className="button ghost"
                          disabled={isPropria}
                          onClick={() => acaoUsuario(() => apiSuspenderUsuario(u.id, 'Suspensão via painel de segurança'), `Conta ${u.email} suspensa.`)}
                          style={{ padding: '6px 10px', fontSize: '12px', color: isPropria ? '#9ca3af' : '#dc2626' }}
                        >
                          Suspender Conta
                        </button>
                      ) : (
                        <button
                          type="button"
                          className="button ghost"
                          onClick={() => acaoUsuario(() => apiReativarUsuario(u.id), `Conta ${u.email} reativada.`)}
                          style={{ padding: '6px 10px', fontSize: '12px', color: '#059669' }}
                        >
                          Reativar Conta
                        </button>
                      )}
                    </td>
                  </tr>
                );
              })}
              {!carregando && usuarios.length === 0 && (
                <tr>
                  <td colSpan={5} style={{ padding: '16px', textAlign: 'center', color: 'var(--muted, #6b7280)' }}>
                    Nenhum usuário carregado.
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Console de Logs Sanitizados */}
      <div className="panel" style={{ padding: '20px', borderRadius: '14px', background: 'var(--surface-card, #fff)', border: '1px solid var(--border-card, #e5e7eb)' }}>
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '14px', flexWrap: 'wrap', gap: '10px' }}>
          <div>
            <h3 style={{ fontSize: '18px', fontWeight: '800', margin: 0 }}>Trilha de Auditoria Sanitizada</h3>
            <small style={{ color: 'var(--muted, #6b7280)' }}>
              Registra quem fez o quê, quando, de qual IP e com qual código HTTP (sem senhas ou tokens).
            </small>
          </div>
          <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
            {['TODOS', 'LOGIN_NEGADO', 'ACESSO_NEGADO', 'ALTERACOES', 'ERROS'].map((f) => (
              <button
                type="button"
                key={f}
                onClick={() => setFiltro(f)}
                style={{
                  padding: '6px 12px',
                  fontSize: '12px',
                  borderRadius: '6px',
                  fontWeight: '600',
                  border: filtro === f ? '2px solid #0d9488' : '1px solid var(--border-card, #d1d5db)',
                  background: filtro === f ? '#f0fdfa' : 'var(--surface-card, #fff)',
                  color: filtro === f ? '#0f766e' : 'var(--muted, #4b5563)',
                  cursor: 'pointer',
                }}
              >
                {f}
              </button>
            ))}
          </div>
        </div>

        <div style={{ background: '#111827', color: '#e5e7eb', padding: '16px', borderRadius: '10px', fontFamily: 'Consolas, monospace', fontSize: '12px', maxHeight: '360px', overflowY: 'auto' }}>
          {eventos.length === 0 ? (
            <div style={{ color: '#9ca3af', textAlign: 'center', padding: '20px' }}>
              Nenhum evento registrado para este filtro.
            </div>
          ) : (
            eventos.map((ev) => {
              const cor = ev.statusHttp >= 400 ? '#f87171' : '#4ade80';
              return (
                <div key={ev.id} style={{ padding: '6px 0', borderBottom: '1px solid #1f2937', display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
                  <span style={{ color: '#9ca3af' }}>[{new Date(ev.timestamp).toLocaleTimeString()}]</span>
                  <span style={{ color: cor, fontWeight: '700' }}>[{ev.acao}]</span>
                  <span style={{ color: '#38bdf8' }}>HTTP {ev.statusHttp}</span>
                  <span style={{ color: '#e2e8f0' }}>{ev.emailUsuario || 'anonimo'} ({ev.perfil || '-'})</span>
                  <span style={{ color: '#a78bfa' }}>{ev.tipoRecurso}{ev.recursoId ? `#${ev.recursoId}` : ''}</span>
                  <span style={{ color: '#cbd5e1' }}>IP: {ev.ipOrigem}</span>
                  {ev.detalhes && <span style={{ color: '#94a3b8' }}>- {ev.detalhes}</span>}
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
}
