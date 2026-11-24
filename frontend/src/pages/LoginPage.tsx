import React, { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Gamepad2, Shield, Users, Terminal } from 'lucide-react';
import { authApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { ThemeToggleButton } from '../context/ThemeContext';
import { extractErrorMessage } from '../utils/format';

const REDIRECT_FAMILIA_KEY = 'familicia_redirect_familia';

export const LoginPage: React.FC = () => {
  const { member, loginWithToken } = useAuth();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const [error, setError] = useState<string | null>(null);
  const [devLoginEnabled, setDevLoginEnabled] = useState(false);
  const [devSteamId, setDevSteamId] = useState('');
  const [devPersonaName, setDevPersonaName] = useState('');
  const [devLoggingIn, setDevLoggingIn] = useState(false);

  useEffect(() => {
    authApi
      .getConfig()
      .then((cfg) => setDevLoginEnabled(Boolean(cfg.devLoginEnabled)))
      .catch(() => setDevLoginEnabled(false));
  }, []);

  const rawFamiliaParam = searchParams.get('familia');
  const savedFamiliaTarget = sessionStorage.getItem(REDIRECT_FAMILIA_KEY);
  const isFromFamilyLink = Boolean(rawFamiliaParam || savedFamiliaTarget);

  const resolveFamilyRedirectPath = (paramValue: string | null) => {
    if (!paramValue || paramValue === '1') {
      return '/familia';
    }
    return paramValue.startsWith('/familia') ? paramValue : `/familia/${paramValue}`;
  };

  // Guarda intencao de redirecionar para /familia/:id apos o callback da Steam
  useEffect(() => {
    if (rawFamiliaParam) {
      sessionStorage.setItem(
        REDIRECT_FAMILIA_KEY,
        resolveFamilyRedirectPath(rawFamiliaParam)
      );
    }
  }, [rawFamiliaParam]);

  // Caso retorne do callback da Steam com ?token=... ou ?error=...
  useEffect(() => {
    const token = searchParams.get('token');
    const joined = searchParams.get('joined');
    const callbackError = searchParams.get('error');
    if (callbackError) {
      setError(callbackError);
    }
    if (token) {
      const targetPath =
        sessionStorage.getItem(REDIRECT_FAMILIA_KEY) ||
        (rawFamiliaParam ? resolveFamilyRedirectPath(rawFamiliaParam) : null) ||
        (joined === 'true' ? '/familia' : '/');
      sessionStorage.removeItem(REDIRECT_FAMILIA_KEY);
      void loginWithToken(token).then(() => {
        navigate(targetPath, { replace: true });
      });
    }
  }, [searchParams, rawFamiliaParam, loginWithToken, navigate]);

  useEffect(() => {
    if (member) {
      const targetPath =
        sessionStorage.getItem(REDIRECT_FAMILIA_KEY) ||
        (rawFamiliaParam ? resolveFamilyRedirectPath(rawFamiliaParam) : null) ||
        '/';
      sessionStorage.removeItem(REDIRECT_FAMILIA_KEY);
      navigate(targetPath, { replace: true });
    }
  }, [member, navigate, rawFamiliaParam]);

  const handleDevLogin = async (steamId: string, personaName: string) => {
    if (devLoggingIn) return;
    setError(null);
    setDevLoggingIn(true);
    try {
      const { token } = await authApi.devLogin(steamId.trim(), personaName.trim());
      const targetPath =
        sessionStorage.getItem(REDIRECT_FAMILIA_KEY) ||
        (rawFamiliaParam ? resolveFamilyRedirectPath(rawFamiliaParam) : null) ||
        '/';
      sessionStorage.removeItem(REDIRECT_FAMILIA_KEY);
      await loginWithToken(token);
      navigate(targetPath, { replace: true });
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao realizar login no Modo Dev'));
    } finally {
      setDevLoggingIn(false);
    }
  };

  return (
    <div className="relative flex min-h-screen flex-col items-center justify-center bg-[#171a21] px-4 py-10">
      <div className="absolute top-4 right-4">
        <ThemeToggleButton />
      </div>
      <div className="w-full max-w-md space-y-6">
        {/* Card Principal de Login */}
        <div className="rounded-2xl border border-slate-800 bg-[#1b2838] p-7 shadow-2xl">
          <div className="mb-6 flex flex-col items-center text-center">
            <div className="mb-3 flex h-14 w-14 items-center justify-center rounded-2xl bg-[#2a475e] text-[#66c0f4] shadow-lg">
              <Gamepad2 className="h-8 w-8" />
            </div>
            <h1 className="text-2xl font-extrabold tracking-wide text-white">FAMILICIA</h1>
            <p className="mt-1 text-xs text-slate-400">
              Rateio colaborativo de jogos da Família Steam com cobrança via Pix BR Code
            </p>
          </div>

          {isFromFamilyLink && (
            <div className="mb-5 flex items-center gap-2.5 rounded-xl border border-[#a4d007]/40 bg-[#a4d007]/10 px-3.5 py-3 text-left text-xs text-[#a4d007]">
              <Users className="h-5 w-5 shrink-0" />
              <span>
                <strong>Link da Família Steam:</strong> entre com a sua conta Steam abaixo para acessar a família!
              </span>
            </div>
          )}

          <a
            href={authApi.getSteamLoginUrl()}
            className="flex w-full items-center justify-center gap-3 rounded-xl bg-[#66c0f4] px-5 py-3.5 text-sm font-extrabold text-[#171a21] shadow-lg transition hover:bg-[#66c0f4]/90"
          >
            <Gamepad2 className="h-5 w-5" />
            <span>ENTRAR COM A CONTA STEAM</span>
          </a>

          {error && (
            <div className="mt-4 rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-300">
              {error}
            </div>
          )}

          <div className="mt-4 flex items-center justify-center gap-1.5 text-[11px] text-slate-400">
            <Shield className="h-3.5 w-3.5 text-[#66c0f4]" />
            <span>Autenticação oficial via Steam OpenID</span>
          </div>
        </div>

        {/* Painel de Login em Modo Dev (exibido apenas quando FAMILICIA_DEV_LOGIN_ENABLED=true) */}
        {devLoginEnabled && (
          <div className="rounded-2xl border border-amber-500/40 bg-[#1b2838] p-5 shadow-2xl">
            <div className="mb-3 flex items-center gap-2 text-amber-300">
              <Terminal className="h-4 w-4" />
              <h2 className="text-xs font-extrabold uppercase tracking-wider">
                Modo Dev (Login sem Steam)
              </h2>
            </div>

            <p className="mb-3 text-[11px] text-slate-300">
              Acesso rápido para testes quando o login oficial da Steam estiver bloqueado:
            </p>

            <div className="mb-4 grid grid-cols-3 gap-2">
              {[
                { label: 'Admin', steamId: '76561198000000001', name: 'AdminSteam' },
                { label: 'Lucas', steamId: '76561198000000002', name: 'Lucas' },
                { label: 'Mariana', steamId: '76561198000000003', name: 'Mariana' },
              ].map((preset) => (
                <button
                  key={preset.steamId}
                  type="button"
                  disabled={devLoggingIn}
                  onClick={() => handleDevLogin(preset.steamId, preset.name)}
                  className="rounded-lg border border-slate-700 bg-[#171a21] px-2.5 py-2 text-xs font-bold text-slate-200 transition hover:border-[#66c0f4] hover:text-[#66c0f4] disabled:opacity-50"
                >
                  {preset.label}
                </button>
              ))}
            </div>

            <form
              onSubmit={(e) => {
                e.preventDefault();
                if (devSteamId.trim() && devPersonaName.trim()) {
                  void handleDevLogin(devSteamId, devPersonaName);
                }
              }}
              className="space-y-2 border-t border-slate-800 pt-3"
            >
              <input
                type="text"
                required
                value={devSteamId}
                onChange={(e) => setDevSteamId(e.target.value)}
                placeholder="Seu SteamID64 (ex: 76561198...)"
                className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
              />
              <div className="flex gap-2">
                <input
                  type="text"
                  required
                  value={devPersonaName}
                  onChange={(e) => setDevPersonaName(e.target.value)}
                  placeholder="Nome de exibição"
                  className="flex-1 rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
                />
                <button
                  type="submit"
                  disabled={devLoggingIn || !devSteamId.trim() || !devPersonaName.trim()}
                  className="rounded-lg bg-amber-400 px-3.5 py-2 text-xs font-extrabold text-[#171a21] transition hover:bg-amber-300 disabled:opacity-50"
                >
                  {devLoggingIn ? 'Entrando...' : 'Entrar'}
                </button>
              </div>
            </form>
          </div>
        )}
      </div>
    </div>
  );
};
