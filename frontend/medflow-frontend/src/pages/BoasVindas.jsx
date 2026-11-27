import { useEffect, useState } from 'react';
import { Link, Navigate, useLocation } from 'react-router-dom';
import { Brand, Field } from '../components/common/InterfaceUI';
import FormularioPaciente from '../components/common/FormularioPaciente';
import Icone from '../components/common/Icone';
import { useDemo } from '../context/DemoContext';
import { useAcessibilidade } from '../context/AcessibilidadeContext';

const Icon = Icone;

export default function BoasVindas({ register = false }) {
  const { account, login, registerPatient, storageError } = useDemo();
  const { effectiveTheme, toggleTheme, openModal } = useAcessibilidade();
  const location = useLocation();

  const [patientData, setPatientData] = useState({
    name: '',
    birth: '',
    phone: '',
    email: '',
    cpf: '',
  });

  const [loginEmail, setLoginEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');

  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [show, setShow] = useState(false);

  useEffect(() => {
    document.title = register ? 'MedFlow · Criar conta de Paciente' : 'MedFlow · Entrar';
  }, [register]);

  const destinationFor = (user) => {
    const from = location.state?.from;
    return typeof from === 'string' &&
      (from === `/${user.role}` || from.startsWith(`/${user.role}/`))
      ? from
      : register && user.role === 'paciente'
        ? '/paciente/agendar'
        : `/${user.role}`;
  };

  if (account) return <Navigate to={destinationFor(account)} replace />;

  const submit = async (e) => {
    e.preventDefault();
    setError('');

    if (register && password !== confirmPassword) {
      setError('As senhas precisam ser iguais.');
      return;
    }

    setBusy(true);
    try {
      if (register) {
        await registerPatient({
          ...patientData,
          password,
        });
      } else {
        await login(loginEmail, password);
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="auth-page">
      <header style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '15px' }}>
          <Brand />
          <span className="demo-pill">Plataforma Médica & Paciente</span>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
          <button
            type="button"
            className="icon-button a11y-toggle-btn"
            onClick={openModal}
            aria-label="Abrir opções de acessibilidade e tema"
            title="Acessibilidade e Tema (Alt+A)"
          >
            <Icon name="accessibility" size={18} />
          </button>
          <button
            type="button"
            className="icon-button theme-toggle-btn"
            onClick={toggleTheme}
            aria-label={`Mudar para modo ${effectiveTheme === 'dark' ? 'claro' : 'escuro'}`}
            title={`Alternar modo ${effectiveTheme === 'dark' ? 'claro' : 'escuro'} (Alt+T)`}
          >
            <Icon name={effectiveTheme === 'dark' ? 'sun' : 'moon'} size={18} />
          </button>
        </div>
      </header>

      <main className={`auth-layout ${register ? 'register-layout' : ''}`}>
        <section className="auth-story">
          <span className="eyebrow">CUIDADO QUE CONECTA</span>
          <h1>
            Seu cuidado começa
            <br />
            <em>onde você estiver.</em>
          </h1>
          <p>
            Uma plataforma completa conectando médicos e pacientes com agendamento flexível,
            gestão de horários inteligentes e controle presencial de consultas.
          </p>

          <div className="auth-benefits">
            {[
              [
                'stethoscope',
                'Para Médicos e Especialistas',
                'Libere seus dias e horários, replique sua agenda em 1 clique e controle presença (compareceu, não compareceu ou cancelar).',
              ],
              [
                'calendar',
                'Para Pacientes e Usuários',
                'Encontre seu especialista, veja os horários disponíveis em tempo real e agende sua consulta com praticidade.',
              ],
              [
                'shield',
                'Acesso Personalizado',
                'Ambiente dedicado e seguro para cada perfil com fluxo 100% integrado.',
              ],
            ].map(([icon, title, text]) => (
              <div key={title}>
                <span className="icon-box sage">
                  <Icon name={icon} />
                </span>
                <div>
                  <strong>{title}</strong>
                  <p>{text}</p>
                </div>
              </div>
            ))}
          </div>

        </section>

        <section className="auth-card">
          <span className="eyebrow">
            {register ? 'NOVO CADASTRO NO MEDFLOW' : 'BEM-VINDO AO MEDFLOW'}
          </span>

          <h2>
            {register ? 'Criar conta de Paciente' : 'Entre na sua conta'}
          </h2>

          <p>
            {register
              ? 'Cadastre-se para agendar suas consultas e cuidar da sua saúde.'
              : 'Acesse seu painel com seu e-mail e senha cadastrados.'}
          </p>

          <form onSubmit={submit}>
            {register ? (
              <FormularioPaciente value={patientData} onChange={setPatientData} />
            ) : (
              <Field
                label="E-mail"
                type="email"
                autoComplete="username"
                required
                value={loginEmail}
                onChange={(e) => setLoginEmail(e.target.value)}
                placeholder="seu@email.com"
              />
            )}

            <div className="password-field" style={{ marginTop: '12px' }}>
              <Field
                label="Senha"
                type={show ? 'text' : 'password'}
                autoComplete={register ? 'new-password' : 'current-password'}
                required
                minLength={register ? 8 : undefined}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder={register ? 'Mínimo 8 caracteres' : 'Digite sua senha'}
              />
              <button
                type="button"
                className="password-toggle"
                onClick={() => setShow(!show)}
                aria-label={show ? 'Ocultar senha' : 'Mostrar senha'}
              >
                {show ? 'Ocultar' : 'Mostrar'}
              </button>
            </div>

            {register && (
              <Field
                label="Confirmar senha"
                type={show ? 'text' : 'password'}
                autoComplete="new-password"
                required
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="Repita sua senha"
              />
            )}

            <div aria-live="polite">
              {error && (
                <p className="error-message" role="alert" style={{ marginTop: '10px' }}>
                  {error}
                </p>
              )}
              {storageError && (
                <p className="error-message" role="alert" style={{ marginTop: '10px' }}>
                  {storageError}
                </p>
              )}
            </div>

            <button
              className="button primary full-width"
              disabled={busy}
              style={{ marginTop: '15px' }}
            >
              {busy ? 'Aguarde...' : register ? 'Criar conta e continuar' : 'Entrar'}
              <Icon name="arrow" size={17} />
            </button>
          </form>

          <p className="auth-switch" style={{ marginTop: '16px' }}>
            {register ? (
              <>
                Já possui uma conta? <Link to="/">Entrar agora</Link>
              </>
            ) : (
              <>
                Ainda não tem conta?{' '}
                <Link to="/cadastro">Criar minha conta de paciente</Link>
              </>
            )}
          </p>

          <small className="auth-local-note" style={{ display: 'block', marginTop: '15px' }}>
            Seu cuidado, com simplicidade e segurança.
          </small>
        </section>
      </main>

      <footer>MedFlow · Cuidado mais próximo, em cada momento.</footer>
    </div>
  );
}
export { BoasVindas as Welcome };
