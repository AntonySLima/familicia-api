import React, { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Gamepad2, Shield, Users } from 'lucide-react';
import { authApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { ThemeToggleButton } from '../context/ThemeContext';

const REDIRECT_FAMILIA_KEY = 'familicia_redirect_familia';

export const LoginPage: React.FC = () => {
  const { member, loginWithToken } = useAuth();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const [error, setError] = useState<string | null>(null);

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
      const joined = searchParams.get('joined');
      const targetPath =
        sessionStorage.getItem(REDIRECT_FAMILIA_KEY) ||
        (rawFamiliaParam ? resolveFamilyRedirectPath(rawFamiliaParam) : null) ||
        (joined === 'true' ? '/familia' : '/');
      sessionStorage.removeItem(REDIRECT_FAMILIA_KEY);
      navigate(targetPath, { replace: true });
    }
  }, [member, navigate, rawFamiliaParam, searchParams]);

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
      </div>
    </div>
  );
};
