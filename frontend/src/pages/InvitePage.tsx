import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { Gamepad2, Ticket, Lock } from 'lucide-react';
import { authApi, inviteApi } from '../api/client';
import { ThemeToggleButton } from '../context/ThemeContext';
import type { PublicInviteInfoResponse } from '../types/api';
import { extractErrorMessage, getInitials } from '../utils/format';

export const InvitePage: React.FC = () => {
  const { token } = useParams<{ token: string }>();

  const [info, setInfo] = useState<PublicInviteInfoResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;
    setLoading(true);
    inviteApi
      .getPublicInviteInfo(token)
      .then((data) => setInfo(data))
      .catch((err) => setError(extractErrorMessage(err, 'Convite inválido ou expirado')))
      .finally(() => setLoading(false));
  }, [token]);

  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[#171a21] text-sm text-slate-400">
        Verificando convite da Família Steam...
      </div>
    );
  }

  return (
    <div className="relative flex min-h-screen flex-col items-center justify-center bg-[#171a21] px-4 py-10">
      <div className="absolute top-4 right-4">
        <ThemeToggleButton />
      </div>
      <div className="w-full max-w-md space-y-6">
        <div className="rounded-2xl border border-slate-800 bg-[#1b2838] p-7 shadow-2xl text-center">
          <div className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-2xl bg-[#2a475e] text-[#66c0f4] shadow-lg">
            <Ticket className="h-8 w-8" />
          </div>

          <h1 className="text-xl font-extrabold text-white">Convite para a Família Steam</h1>

          {error || !info ? (
            <div className="mt-4 space-y-4">
              <div className="rounded-xl border border-red-500/40 bg-red-500/10 p-4 text-xs text-red-300">
                {error || 'Link de convite não encontrado.'}
              </div>
              <Link
                to="/login"
                className="inline-block rounded-xl bg-[#2a475e] px-4 py-2 text-xs font-bold text-white"
              >
                Ir para o Login
              </Link>
            </div>
          ) : info.used ? (
            <div className="mt-5 space-y-4">
              <div className="flex flex-col items-center rounded-xl border border-amber-500/30 bg-amber-500/10 p-4 text-amber-200">
                <Lock className="mb-2 h-6 w-6 text-amber-400" />
                <p className="text-xs font-bold">Este link de convite único já foi utilizado!</p>
                {info.usedByName && (
                  <p className="mt-1 text-[11px] text-amber-300/90">
                    Cadastrado por: <strong>{info.usedByName}</strong>
                  </p>
                )}
              </div>
              <Link
                to="/login"
                className="inline-block rounded-xl bg-[#66c0f4] px-5 py-2.5 text-xs font-extrabold text-[#171a21]"
              >
                Já sou da Família — Fazer Login
              </Link>
            </div>
          ) : (
            <div className="mt-4 space-y-5">
              <div className="flex flex-col items-center rounded-xl border border-slate-800 bg-[#171a21] p-4">
                {info.inviterAvatarUrl ? (
                  <img
                    src={info.inviterAvatarUrl}
                    alt={info.inviterName}
                    className="mb-2 h-12 w-12 rounded-full object-cover"
                  />
                ) : (
                  <div className="mb-2 flex h-12 w-12 items-center justify-center rounded-full bg-[#2a475e] text-sm font-bold text-[#66c0f4]">
                    {getInitials(info.inviterName)}
                  </div>
                )}
                <p className="text-xs text-slate-300">
                  <strong className="text-white">{info.inviterName}</strong> convidou você para entrar na Família Steam no Familicia!
                </p>
                <span className="mt-2 rounded-full bg-[#2a475e] px-3 py-0.5 text-[11px] font-bold text-[#66c0f4]">
                  Vagas ocupadas: {info.activeFamilyMembers}/{info.maxFamilyMembers}
                </span>
              </div>

              <a
                href={authApi.getSteamLoginUrl(info.token)}
                className="flex w-full items-center justify-center gap-2.5 rounded-xl bg-[#a4d007] px-5 py-3.5 text-sm font-extrabold text-[#171a21] shadow-lg transition hover:bg-[#a4d007]/90"
              >
                <Gamepad2 className="h-5 w-5" />
                <span>ACEITAR & ENTRAR COM A STEAM</span>
              </a>

              <p className="text-[11px] text-slate-400">
                ⚡ Este convite é de <strong>uso único</strong>. Ao entrar com sua conta Steam, você será adicionado automaticamente à família e este link será desativado.
              </p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
