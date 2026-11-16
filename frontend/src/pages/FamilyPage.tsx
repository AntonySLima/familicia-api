import React, { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  Users,
  Shield,
  Share2,
  Check,
  Sparkles,
  AlertTriangle,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { getInitials } from '../utils/format';

export const FamilyPage: React.FC = () => {
  const { member, allMembers } = useAuth();
  const { familyId } = useParams<{ familyId: string }>();
  const navigate = useNavigate();
  const [successMsg, setSuccessMsg] = useState<string | null>(null);
  const [copiedFamilyLink, setCopiedFamilyLink] = useState(false);

  const isAdmin = member?.role === 'ADMIN';
  const activeCount = allMembers.filter((m) => m.active).length;
  const isWrongFamily = Boolean(
    familyId && member?.familyId && familyId !== member.familyId
  );

  const handleShareFamily = async () => {
    const targetFamilyId = member?.familyId || familyId || '';
    const shareUrl = `${window.location.origin}/familia/${targetFamilyId}`;
    await navigator.clipboard.writeText(shareUrl);
    setCopiedFamilyLink(true);
    setSuccessMsg(
      `Link da família copiado (${shareUrl})! Envie para os membros da família fazerem login com a Steam deles.`
    );
    setTimeout(() => setCopiedFamilyLink(false), 3000);
  };

  if (isWrongFamily && member) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-12">
        <div className="rounded-2xl border border-amber-500/40 bg-[#1b2838] p-7 text-center shadow-2xl">
          <div className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-full bg-amber-500/15 text-amber-400">
            <AlertTriangle className="h-7 w-7" />
          </div>
          <h1 className="text-xl font-extrabold text-white">
            Você não faz parte desta Família Steam
          </h1>
          <p className="mt-2 text-xs text-slate-300">
            A conta Steam <strong>{member.personaName}</strong> ({member.steamId}) não está cadastrada na família de código{' '}
            <code className="rounded bg-[#171a21] px-1.5 py-0.5 font-mono text-amber-300">
              {familyId}
            </code>
            .
          </p>
          <p className="mt-2 text-xs text-slate-400">
            Peça para o administrador dessa família adicioná-lo pelo Console Admin, ou acesse a sua própria família abaixo:
          </p>
          <button
            type="button"
            onClick={() => navigate(`/familia/${member.familyId}`, { replace: true })}
            className="mt-5 inline-flex items-center gap-2 rounded-xl bg-[#66c0f4] px-5 py-2.5 text-xs font-extrabold text-[#171a21] transition hover:bg-[#66c0f4]/90"
          >
            <Users className="h-4 w-4" />
            <span>Ir para a Minha Família ({member.familyName})</span>
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-6xl px-4 py-6">
      {/* Banner de Confirmacao de Membro na Familia Steam + Botao de Compartilhar Familia */}
      {member && (
        <div className="mb-6 flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-[#66c0f4]/30 bg-gradient-to-r from-[#1b2838] via-[#2a475e]/60 to-[#1b2838] p-5 shadow-xl">
          <div className="flex items-center gap-4">
            {member.avatarUrl ? (
              <img
                src={member.avatarUrl}
                alt={member.personaName}
                className="h-14 w-14 rounded-full border-2 border-[#66c0f4] object-cover shadow"
              />
            ) : (
              <div className="flex h-14 w-14 items-center justify-center rounded-full border-2 border-[#66c0f4] bg-[#2a475e] text-lg font-extrabold text-[#66c0f4]">
                {getInitials(member.personaName)}
              </div>
            )}
            <div>
              <div className="flex flex-wrap items-center gap-2">
                <span className="inline-flex items-center gap-1 rounded-full bg-[#a4d007]/20 px-2.5 py-0.5 text-xs font-extrabold text-[#a4d007]">
                  <Sparkles className="h-3.5 w-3.5" />
                  Você está na {member.familyName}!
                </span>
                <span className="font-mono text-xs text-slate-400">
                  ID da Família: {member.familyId}
                </span>
              </div>
              <h2 className="mt-1 text-lg font-extrabold text-white">
                Olá, {member.personaName}!
              </h2>
              <p className="text-xs text-slate-300">
                Sua conta Steam faz parte oficialmente desta família ({activeCount} de 6 vagas ocupadas).
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            {isAdmin && (
              <Link
                to="/admin"
                className="inline-flex items-center gap-2 rounded-xl border border-[#66c0f4]/50 bg-[#171a21] px-4 py-2.5 text-xs font-extrabold text-[#66c0f4] shadow-lg transition hover:bg-[#2a475e]"
              >
                <Shield className="h-4 w-4" />
                <span>Abrir Console Admin</span>
              </Link>
            )}

            <button
              type="button"
              onClick={handleShareFamily}
              className={`inline-flex items-center gap-2 rounded-xl px-4 py-2.5 text-xs font-extrabold shadow-lg transition ${
                copiedFamilyLink
                  ? 'bg-[#a4d007] text-[#171a21]'
                  : 'bg-[#66c0f4] text-[#171a21] hover:bg-[#66c0f4]/90'
              }`}
            >
              {copiedFamilyLink ? (
                <>
                  <Check className="h-4 w-4" />
                  <span>Link da Família Copiado!</span>
                </>
              ) : (
                <>
                  <Share2 className="h-4 w-4" />
                  <span>Compartilhar Família</span>
                </>
              )}
            </button>
          </div>
        </div>
      )}

      <div className="mb-5 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="flex items-center gap-2 text-xl font-extrabold text-white">
            <Users className="h-6 w-6 text-[#66c0f4]" />
            <span>Integrantes da Família Steam ({activeCount}/6 ativos)</span>
          </h1>
          <p className="mt-1 text-xs text-slate-400">
            Veja abaixo todos os integrantes cadastrados nesta Família Steam.
            {isAdmin && (
              <>
                {' '}
                Para adicionar ou remover membros e simular orçamentos, acesse o{' '}
                <Link to="/admin" className="font-bold text-[#66c0f4] underline">
                  Console Admin
                </Link>
                .
              </>
            )}
          </p>
        </div>
      </div>

      {successMsg && (
        <div className="mb-5 rounded-xl border border-[#a4d007]/40 bg-[#a4d007]/10 px-4 py-3 text-xs text-[#a4d007]">
          {successMsg}
        </div>
      )}

      {/* Grid dos Membros Cadastrados (Visualização) */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {allMembers.map((m) => {
          const isSelf = m.id === member?.id;
          return (
            <div
              key={m.id}
              className={`flex flex-col justify-between rounded-xl border p-4 shadow-lg transition ${
                m.active
                  ? isSelf
                    ? 'border-[#66c0f4]/60 bg-[#1b2838]'
                    : 'border-slate-800 bg-[#1b2838]'
                  : 'border-slate-800/50 bg-[#1b2838]/40 opacity-60'
              }`}
            >
              <div className="flex items-start justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  {m.avatarUrl ? (
                    <img
                      src={m.avatarUrl}
                      alt={m.personaName}
                      className="h-11 w-11 shrink-0 rounded-full object-cover"
                    />
                  ) : (
                    <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-full bg-[#2a475e] text-sm font-extrabold text-[#66c0f4]">
                      {getInitials(m.personaName)}
                    </div>
                  )}
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <h3 className="truncate text-sm font-bold text-white">{m.personaName}</h3>
                      {m.role === 'ADMIN' && (
                        <span className="inline-flex items-center gap-0.5 rounded bg-[#66c0f4]/15 px-1.5 py-0.5 text-[10px] font-bold text-[#66c0f4]">
                          <Shield className="h-2.5 w-2.5" />
                          ADMIN
                        </span>
                      )}
                      {isSelf && (
                        <span className="rounded bg-[#a4d007]/20 px-1.5 py-0.5 text-[10px] font-bold text-[#a4d007]">
                          Você
                        </span>
                      )}
                    </div>
                  </div>
                </div>
              </div>

              <div className="mt-4 flex items-center justify-between border-t border-slate-800 pt-2.5 text-[11px]">
                <span className={m.pixConfigured ? 'text-[#a4d007]' : 'text-slate-400'}>
                  {m.pixConfigured ? '🔒 Pix cadastrado' : '⚠️ Sem chave Pix'}
                </span>
                <span className={m.active ? 'text-emerald-400 font-semibold' : 'text-red-400'}>
                  {m.active ? 'Na Família' : 'Inativo'}
                </span>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};
