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
  const [adminLoginEnabled, setAdminLoginEnabled] = useState(true);
  const [showAdminForm, setShowAdminForm] = useState(false);
  const [adminUsername, setAdminUsername] = useState('admin');
  const [adminPassword, setAdminPassword] = useState('');
  const [adminSteamId, setAdminSteamId] = useState('');
  const [adminLoggingIn, setAdminLoggingIn] = useState(false);

  useEffect(() => {
    authApi
      .getConfig()
      .then((cfg) => {
        if (typeof cfg.adminLoginEnabled === 'boolean') {
          setAdminLoginEnabled(cfg.adminLoginEnabled);
        }
      })
      .catch(() => {
        // mantem visivel em fallback caso /auth/config nao responda
      });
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

  const handleAdminLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    if (adminLoggingIn) return;
    setError(null);
    setAdminLoggingIn(true);
    try {
      const { token } = await authApi.adminLogin(
        adminUsername.trim(),
        adminPassword,
        adminSteamId
      );
      const targetPath =
        sessionStorage.getItem(REDIRECT_FAMILIA_KEY) ||
        (rawFamiliaParam ? resolveFamilyRedirectPath(rawFamiliaParam) : null) ||
        '/';
      sessionStorage.removeItem(REDIRECT_FAMILIA_KEY);
      await loginWithToken(token);
      navigate(targetPath, { replace: true });
    } catch (err) {
      setError(extractErrorMessage(err, 'Usuário ou senha de administrador inválidos'));
    } finally {
      setAdminLoggingIn(false);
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

        {/* Acesso Admin (protegido por usuario/senha) */}
        {adminLoginEnabled && (
          <div className="rounded-2xl border border-slate-800 bg-[#1b2838] p-4 shadow-xl">
            <button
              type="button"
              onClick={() => setShowAdminForm((v) => !v)}
              className="flex w-full items-center justify-center gap-2 text-xs font-bold text-slate-300 transition hover:text-[#66c0f4]"
            >
              <Terminal className="h-4 w-4 text-amber-400" />
              <span>{showAdminForm ? 'Ocultar Acesso Admin (sem Steam)' : 'Acesso Admin (sem Steam)'}</span>
            </button>

            {showAdminForm && (
              <form onSubmit={handleAdminLogin} className="mt-3 space-y-2.5 border-t border-slate-800 pt-3">
                <div className="grid grid-cols-2 gap-2">
                  <input
                    type="text"
                    required
                    value={adminUsername}
                    onChange={(e) => setAdminUsername(e.target.value)}
                    placeholder="Usuário"
                    className="rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
                  />
                  <input
                    type="password"
                    required
                    value={adminPassword}
                    onChange={(e) => setAdminPassword(e.target.value)}
                    placeholder="Senha"
                    className="rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
                  />
                </div>
                <input
                  type="text"
                  value={adminSteamId}
                  onChange={(e) => setAdminSteamId(e.target.value)}
                  placeholder="SteamID64 (opcional — em branco entra no Admin da família)"
                  className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
                />
                <button
                  type="submit"
                  disabled={adminLoggingIn || !adminUsername.trim() || !adminPassword}
                  className="w-full rounded-lg bg-amber-400 py-2 text-xs font-extrabold text-[#171a21] transition hover:bg-amber-300 disabled:opacity-50"
                >
                  {adminLoggingIn ? 'Entrando...' : 'Entrar como Admin'}
                </button>
              </form>
            )}
          </div>
        )}
      </div>
    </div>
  );
};
