import React, { useEffect, useRef, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import {
  Gamepad2,
  ChevronDown,
  Wallet,
  Moon,
  Sun,
  Shield,
  LogOut,
  Menu,
  X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';
import { getInitials } from '../utils/format';

interface NavbarProps {
  onOpenPixConfig: () => void;
}

interface NavItem {
  label: string;
  to: string;
  isActive: (pathname: string) => boolean;
}

const Avatar: React.FC<{
  url: string | null | undefined;
  name: string;
  size: 'sm' | 'md';
  showPending?: boolean;
}> = ({ url, name, size, showPending }) => {
  const dim = size === 'sm' ? 'h-7 w-7 text-[10px]' : 'h-10 w-10 text-xs';
  return (
    <span className="relative inline-flex shrink-0">
      {url ? (
        <img src={url} alt={name} className={`${dim} rounded-full object-cover`} />
      ) : (
        <span
          className={`${dim} inline-flex items-center justify-center rounded-full bg-zinc-200 font-semibold text-zinc-700 dark:bg-zinc-800 dark:text-zinc-200`}
        >
          {getInitials(name)}
        </span>
      )}
      {showPending && (
        <span
          className="absolute -right-0.5 -top-0.5 h-2.5 w-2.5 rounded-full bg-amber-400 ring-2 ring-white dark:ring-zinc-950"
          title="Chave Pix pendente"
        />
      )}
    </span>
  );
};

export const Navbar: React.FC<NavbarProps> = ({ onOpenPixConfig }) => {
  const { member, logout } = useAuth();
  const { theme, toggleTheme } = useTheme();
  const location = useLocation();

  const [menuOpen, setMenuOpen] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement | null>(null);

  // Fecha menus ao navegar
  useEffect(() => {
    setMenuOpen(false);
    setMobileOpen(false);
  }, [location.pathname]);

  // Fecha dropdown ao clicar fora ou apertar Esc
  useEffect(() => {
    if (!menuOpen && !mobileOpen) return;
    const handleClick = (e: MouseEvent) => {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
        setMenuOpen(false);
      }
    };
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setMenuOpen(false);
        setMobileOpen(false);
      }
    };
    document.addEventListener('mousedown', handleClick);
    document.addEventListener('keydown', handleKey);
    return () => {
      document.removeEventListener('mousedown', handleClick);
      document.removeEventListener('keydown', handleKey);
    };
  }, [menuOpen, mobileOpen]);

  if (!member) return null;

  const isAdmin = member.role === 'ADMIN';
  const isDark = theme === 'dark';
  const pixPending = !member.pixConfigured;

  const navItems: NavItem[] = [
    { label: 'Rateios', to: '/', isActive: (p) => p === '/' },
    { label: 'Resumo', to: '/resumo', isActive: (p) => p.startsWith('/resumo') },
    { label: 'Simulador', to: '/orcamento', isActive: (p) => p.startsWith('/orcamento') },
    {
      label: 'Família',
      to: `/familia/${member.familyId}`,
      isActive: (p) => p.startsWith('/familia'),
    },
  ];

  const menuItemClass =
    'flex w-full items-center gap-2.5 rounded-md px-2.5 py-2 text-sm text-zinc-700 transition hover:bg-zinc-100 dark:text-zinc-300 dark:hover:bg-zinc-800/70';

  return (
    <header className="sticky top-0 z-30 border-b border-zinc-200 bg-white/80 backdrop-blur-md dark:border-zinc-800/80 dark:bg-zinc-950/80">
      <div className="mx-auto flex h-14 max-w-7xl items-center justify-between gap-4 px-4">
        {/* Esquerda: hamburguer (mobile) + logo */}
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setMobileOpen((v) => !v)}
            className="inline-flex h-9 w-9 items-center justify-center rounded-md text-zinc-600 transition hover:bg-zinc-100 md:hidden dark:text-zinc-300 dark:hover:bg-zinc-800"
            aria-label={mobileOpen ? 'Fechar menu' : 'Abrir menu'}
            aria-expanded={mobileOpen}
          >
            {mobileOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>

          <Link
            to="/"
            className="flex items-center gap-2 text-[15px] font-semibold tracking-tight text-zinc-900 dark:text-zinc-50"
          >
            <span className="inline-flex h-7 w-7 items-center justify-center rounded-md bg-zinc-900 text-zinc-50 dark:bg-zinc-50 dark:text-zinc-900">
              <Gamepad2 className="h-4 w-4" />
            </span>
            <span>Familicia</span>
          </Link>
        </div>

        {/* Centro: abas (desktop) */}
        <nav className="hidden h-full items-center gap-1 md:flex">
          {navItems.map((item) => {
            const active = item.isActive(location.pathname);
            return (
              <Link
                key={item.to}
                to={item.to}
                className={`relative flex h-full items-center px-3 text-sm transition ${
                  active
                    ? 'font-medium text-zinc-900 dark:text-zinc-50'
                    : 'text-zinc-500 hover:text-zinc-900 dark:text-zinc-400 dark:hover:text-zinc-100'
                }`}
              >
                {item.label}
                <span
                  className={`absolute inset-x-3 bottom-0 h-0.5 rounded-full transition ${
                    active ? 'bg-zinc-900 dark:bg-zinc-50' : 'bg-transparent'
                  }`}
                />
              </Link>
            );
          })}
        </nav>

        {/* Direita: perfil + dropdown */}
        <div className="relative" ref={menuRef}>
          <button
            type="button"
            onClick={() => setMenuOpen((v) => !v)}
            className="flex items-center gap-2 rounded-full py-1 pl-1 pr-2 transition hover:bg-zinc-100 dark:hover:bg-zinc-800/70"
            aria-haspopup="menu"
            aria-expanded={menuOpen}
          >
            <Avatar url={member.avatarUrl} name={member.personaName} size="sm" showPending={pixPending} />
            <span className="hidden max-w-[140px] truncate text-sm font-medium text-zinc-800 sm:block dark:text-zinc-200">
              {member.personaName}
            </span>
            <ChevronDown
              className={`h-4 w-4 text-zinc-500 transition-transform dark:text-zinc-400 ${
                menuOpen ? 'rotate-180' : ''
              }`}
            />
          </button>

          {menuOpen && (
            <div
              role="menu"
              className="absolute right-0 mt-2 w-64 origin-top-right rounded-xl border border-zinc-200 bg-white p-1.5 shadow-xl dark:border-zinc-800 dark:bg-zinc-900"
            >
              {/* Cabecalho do perfil */}
              <div className="flex items-center gap-3 px-2.5 py-2.5">
                <Avatar url={member.avatarUrl} name={member.personaName} size="md" />
                <div className="min-w-0">
                  <div className="flex items-center gap-1.5">
                    <p className="truncate text-sm font-semibold text-zinc-900 dark:text-zinc-50">
                      {member.personaName}
                    </p>
                    {isAdmin && (
                      <span className="inline-flex items-center gap-0.5 rounded bg-zinc-900 px-1.5 py-0.5 text-[9px] font-bold uppercase tracking-wide text-zinc-50 dark:bg-zinc-50 dark:text-zinc-900">
                        Admin
                      </span>
                    )}
                  </div>
                  <p className="truncate text-xs text-zinc-500 dark:text-zinc-400">
                    {member.familyName}
                  </p>
                </div>
              </div>

              <div className="my-1 h-px bg-zinc-200 dark:bg-zinc-800" />

              <button
                type="button"
                role="menuitem"
                onClick={() => {
                  setMenuOpen(false);
                  onOpenPixConfig();
                }}
                className={menuItemClass}
              >
                <Wallet className="h-4 w-4" />
                <span className="flex-1 text-left">Meu Pix</span>
                <span
                  className={`text-[11px] font-medium ${
                    pixPending ? 'text-amber-500' : 'text-emerald-600 dark:text-emerald-400'
                  }`}
                >
                  {pixPending ? 'Pendente' : 'Configurado'}
                </span>
              </button>

              <button type="button" role="menuitem" onClick={toggleTheme} className={menuItemClass}>
                {isDark ? <Moon className="h-4 w-4" /> : <Sun className="h-4 w-4" />}
                <span className="flex-1 text-left">Tema escuro</span>
                <span
                  className={`relative inline-flex h-5 w-9 shrink-0 items-center rounded-full transition ${
                    isDark ? 'bg-zinc-50' : 'bg-zinc-300'
                  }`}
                >
                  <span
                    className={`inline-block h-4 w-4 rounded-full shadow transition-transform ${
                      isDark ? 'translate-x-[18px] bg-zinc-900' : 'translate-x-0.5 bg-white'
                    }`}
                  />
                </span>
              </button>

              {isAdmin && (
                <Link to="/admin" role="menuitem" className={menuItemClass}>
                  <Shield className="h-4 w-4" />
                  <span className="flex-1 text-left">Console Admin</span>
                </Link>
              )}

              <div className="my-1 h-px bg-zinc-200 dark:bg-zinc-800" />

              <button
                type="button"
                role="menuitem"
                onClick={logout}
                className="flex w-full items-center gap-2.5 rounded-md px-2.5 py-2 text-sm text-red-600 transition hover:bg-red-50 dark:text-red-400 dark:hover:bg-red-500/10"
              >
                <LogOut className="h-4 w-4" />
                <span>Sair</span>
              </button>
            </div>
          )}
        </div>
      </div>

      {/* Painel mobile */}
      {mobileOpen && (
        <nav className="border-t border-zinc-200 px-4 py-2 md:hidden dark:border-zinc-800">
          {navItems.map((item) => {
            const active = item.isActive(location.pathname);
            return (
              <Link
                key={item.to}
                to={item.to}
                className={`block rounded-md px-3 py-2.5 text-sm transition ${
                  active
                    ? 'bg-zinc-100 font-medium text-zinc-900 dark:bg-zinc-800 dark:text-zinc-50'
                    : 'text-zinc-600 hover:bg-zinc-100 dark:text-zinc-400 dark:hover:bg-zinc-800/70'
                }`}
              >
                {item.label}
              </Link>
            );
          })}
        </nav>
      )}
    </header>
  );
};
