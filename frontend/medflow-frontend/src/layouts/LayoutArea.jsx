import { useCallback, useEffect, useState } from 'react';
import useDrawerFocus from '../hooks/useDrawerFocus';
import { Link, NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useDemo } from '../context/DemoContext';
import { useAcessibilidade } from '../context/AcessibilidadeContext';
import { Marca, Avatar } from '../components/common/InterfaceUI';
import { formatarNomeMedico } from '../utils/formatters';
import Icone from '../components/common/Icone';

const menus = {
  paciente: [
    ['', 'Início', 'dashboard'],
    ['agendar', 'Agendar consulta', 'search'],
    ['agendamentos', 'Meus agendamentos', 'calendar'],
    ['historico', 'Histórico', 'clock'],
    ['notificacoes', 'Notificações', 'bell'],
    ['perfil', 'Meu perfil', 'user'],
  ],
  medico: [
    ['', 'Dashboard', 'dashboard'],
    ['horarios', 'Liberar horários', 'clock'],
    ['agenda', 'Minha agenda', 'calendar'],
    ['agendados', 'Agendados & Presença', 'clipboard'],
    ['pacientes', 'Pacientes', 'users'],
    ['prontuarios', 'Prontuários', 'file'],
    ['notificacoes', 'Notificações', 'bell'],
    ['perfil', 'Meu perfil', 'user'],
  ],
  clinica: [
    ['', 'Dashboard', 'dashboard'],
    ['agenda', 'Agenda geral', 'calendar'],
    ['agendamentos', 'Agendamentos', 'clipboard'],
    ['pacientes', 'Pacientes', 'users'],
    ['profissionais', 'Profissionais', 'stethoscope'],
    ['prontuarios', 'Prontuários', 'file'],
    ['especialidades', 'Especialidades', 'sparkles'],
    ['relatorios', 'Relatórios', 'chart'],
    ['concorrencia', 'Concorrência (Mód. 3)', 'shield'],
    ['seguranca', 'Segurança & Auditoria', 'lock'],
    ['configuracoes', 'Configurações', 'settings'],
  ],
};

const titulos = {
  paciente: 'Área do paciente',
  medico: 'Área do especialista',
  clinica: 'Área da clínica',
};

export function BarraLateral({ area, open, onClose }) {
  const { data, patientId, doctorId } = useDemo();
  const person =
    area === 'paciente'
      ? data.patients.find((p) => p.id === patientId)
      : area === 'medico'
        ? data.doctors.find((d) => d.id === doctorId)
        : {
            name: data.clinic?.name || 'Equipe da clínica',
            photo: data.clinic?.photo || data.clinic?.logo,
          };
  return (
    <>
      <div className={`sidebar-scrim ${open ? 'visible' : ''}`} onClick={onClose} />
      <aside className={`sidebar ${open ? 'open' : ''}`}>
        <Marca />
        <div className="workspace-tag">
          <span className="icon-box sage">
            <Icone
              name={area === 'paciente' ? 'heart' : area === 'medico' ? 'stethoscope' : 'users'}
              size={19}
            />
          </span>
          <div>
            <strong>{titulos[area]}</strong>
            <small>{area === 'paciente' ? 'Seu espaço de cuidado' : data.clinic.name}</small>
          </div>
          <button className="icon-button close-menu" onClick={onClose} aria-label="Fechar menu">
            <Icone name="x" />
          </button>
        </div>
        <span className="nav-label">
          {area === 'paciente' ? 'MEU CUIDADO' : 'ESPAÇO DE TRABALHO'}
        </span>
        <nav aria-label={`Menu ${titulos[area]}`}>
          {menus[area].map(([path, label, icon]) => (
            <NavLink
              end={!path}
              key={path}
              to={`/${area}${path ? '/' + path : ''}`}
              onClick={onClose}
            >
              <Icone name={icon} size={19} />
              <span>{label}</span>
              <Icone name="right" size={14} />
            </NavLink>
          ))}
        </nav>
        <div className="sidebar-bottom">
          <div className="care-tip">
            <Icone name="flower" size={27} />
            <strong>Cuidado que conecta.</strong>
            <p>
              Mais leveza para sua rotina.
              <br />
              Mais tempo para você.
            </p>
          </div>
          <Link
            className="sidebar-profile"
            to={`/${area}/${area === 'clinica' ? 'configuracoes' : 'perfil'}`}
          >
            <Avatar person={person} />
            <span>
              <strong>{area === 'medico' ? formatarNomeMedico(person.name) : person.name}</strong>
              <small>
                {area === 'paciente'
                  ? 'Seu bem-estar importa'
                  : area === 'medico'
                    ? 'Sua agenda em foco'
                    : 'Gestão da clínica'}
              </small>
            </span>
            <Icone name="right" size={15} />
          </Link>
        </div>
      </aside>
    </>
  );
}
export const Sidebar = BarraLateral;

export function NavegacaoInferiorMobile({ area }) {
  const location = useLocation();
  const list =
    area === 'paciente'
      ? [
          ['', 'Início', 'dashboard'],
          ['agendar', 'Buscar', 'search'],
          ['agendamentos', 'Consultas', 'calendar'],
          ['notificacoes', 'Avisos', 'bell'],
          ['perfil', 'Perfil', 'user'],
        ]
      : area === 'medico'
        ? [
            ['', 'Início', 'dashboard'],
            ['agenda', 'Agenda', 'calendar'],
            ['agendados', 'Agendados', 'clipboard'],
            ['pacientes', 'Pacientes', 'users'],
          ]
        : [
            ['', 'Início', 'dashboard'],
            ['agenda', 'Agenda', 'calendar'],
            ['pacientes', 'Pacientes', 'users'],
            ['profissionais', 'Equipe', 'stethoscope'],
          ];
  return (
    <nav className="bottom-navigation" aria-label="Navegação mobile">
      {list.map(([path, label, icon]) => (
        <NavLink
          end={!path}
          key={path}
          to={`/${area}${path ? '/' + path : ''}`}
          className={({ isActive }) =>
            isActive || (area === 'paciente' && path === 'agendamentos' && location.pathname.includes('/historico'))
              ? 'active'
              : ''
          }
        >
          <Icone name={icon} size={21} />
          <span>{label}</span>
        </NavLink>
      ))}
    </nav>
  );
}
export const MobileBottomNavigation = NavegacaoInferiorMobile;

export function CabecalhoSuperior({ area, onMenu }) {
  const navigate = useNavigate();
  const { account, logout } = useDemo();
  const { effectiveTheme, toggleTheme, openModal } = useAcessibilidade();
  return (
    <header className="top-header">
      <div className="top-context">
        <button className="icon-button mobile-menu" onClick={onMenu} aria-label="Abrir menu">
          <Icone name="menu" />
        </button>
        <span className="header-area">{titulos[area]}</span>
        <span className="demo-pill">
          {area === 'clinica' ? 'Administrador' : area === 'medico' ? 'Especialista' : 'Paciente'}
        </span>
      </div>
      <div className="header-tools">
        <span className="signed-in-email">{account?.email || ''}</span>
        <button
          type="button"
          className="icon-button a11y-toggle-btn"
          onClick={openModal}
          aria-label="Abrir opções de acessibilidade e tema"
          title="Acessibilidade e Tema (Alt+A)"
        >
          <Icone name="accessibility" size={18} />
        </button>
        <button
          type="button"
          className="icon-button theme-toggle-btn"
          onClick={toggleTheme}
          aria-label={`Mudar para modo ${effectiveTheme === 'dark' ? 'claro' : 'escuro'}`}
          title={`Alternar modo ${effectiveTheme === 'dark' ? 'claro' : 'escuro'} (Alt+T)`}
        >
          <Icone name={effectiveTheme === 'dark' ? 'sun' : 'moon'} size={18} />
        </button>
        {area !== 'clinica' && (
          <Link
            className="icon-button notification-link"
            to={`/${area}/notificacoes`}
            aria-label="Ver notificações"
          >
            <Icone name="bell" />
          </Link>
        )}
        <button
          className="button secondary logout-button"
          onClick={() => {
            logout();
            navigate('/', { replace: true });
          }}
        >
          <Icone name="logout" size={16} />
          Sair
        </button>
      </div>
    </header>
  );
}
export const TopHeader = CabecalhoSuperior;

export default function LayoutArea({ area }) {
  const { toast, setToast, storageError } = useDemo();
  const location = useLocation();
  const [open, setOpen] = useState(false);
  const closeMenu = useCallback(() => setOpen(false), []);
  useDrawerFocus(open, closeMenu);
  useEffect(() => {
    setOpen(false);
    window.scrollTo(0, 0);
    document.title = `MedFlow · ${titulos[area]}`;
  }, [location.pathname, area]);
  return (
    <div className={`app-layout theme-${area}`}>
      <a className="skip-link" href="#main">
        Pular para conteúdo
      </a>
      <BarraLateral area={area} open={open} onClose={() => setOpen(false)} />
      <div className="workspace">
        <CabecalhoSuperior area={area} onMenu={() => setOpen(true)} />
        <main id="main" className="page-content">
          {storageError && (
            <p className="error-message" role="alert">
              {storageError}
            </p>
          )}
          <Outlet />
        </main>
        <footer className="app-footer">
          <span>
            medflow. <span>Cuidado que conecta.</span>
          </span>
          <small>Cuidado que conecta.</small>
        </footer>
      </div>
      <NavegacaoInferiorMobile area={area} />
      {toast && (
        <div className={`toast ${toast.type}`} role={toast.type === 'error' ? 'alert' : 'status'}>
          <Icone name={toast.type === 'error' ? 'help' : 'check'} />
          <span>{toast.message}</span>
          <button aria-label="Fechar notificação" onClick={() => setToast(null)}>
            <Icone name="x" size={18} />
          </button>
        </div>
      )}
    </div>
  );
}
export { LayoutArea as AreaLayout };
