import React, { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  Users,
  Shield,
  Share2,
  Check,
  Sparkles,
  AlertTriangle,
  Gamepad2,
  ExternalLink,
  RefreshCw,
  Camera,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { getInitials } from '../utils/format';
import { FamilyAvatarModal } from '../components/FamilyAvatarModal';
import {
  formatLastSeen,
  isOnlineStatus,
  presenceDotClass,
  presenceTextClass,
  useFamilyPresence,
} from '../hooks/useFamilyPresence';

export const FamilyPage: React.FC = () => {
  const { member, allMembers, refreshMe } = useAuth();
  const { familyId } = useParams<{ familyId: string }>();
  const navigate = useNavigate();
  const [successMsg, setSuccessMsg] = useState<string | null>(null);
  const [copiedFamilyLink, setCopiedFamilyLink] = useState(false);
  const [familyAvatarModalOpen, setFamilyAvatarModalOpen] = useState(false);

  const isAdmin = member?.role === 'ADMIN';
  const activeCount = allMembers.filter((m) => m.active).length;
  const {
    presenceByMemberId,
    loading: presenceLoading,
    lastUpdatedAt,
    refresh: refreshPresence,
  } = useFamilyPresence();
  const playingCount = allMembers.filter((m) => presenceByMemberId[m.id]?.status === 'IN_GAME').length;
  const onlineCount = allMembers.filter((m) => isOnlineStatus(presenceByMemberId[m.id]?.status)).length;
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
        <div className="flex items-center gap-3.5">
          {member?.familyAvatarUrl && (
            <img
              src={member.familyAvatarUrl}
              alt={member.familyName}
              className="h-12 w-12 shrink-0 rounded-2xl border border-slate-700 object-cover shadow"
            />
          )}
          <div>
            <h1 className="flex flex-wrap items-center gap-2 text-xl font-extrabold text-white">
              {!member?.familyAvatarUrl && <Users className="h-6 w-6 text-[#66c0f4]" />}
              <span>Integrantes da {member?.familyName || 'Família Steam'} ({activeCount}/6 ativos)</span>
              {isAdmin && (
                <button
                  type="button"
                  onClick={() => setFamilyAvatarModalOpen(true)}
                  title="Alterar foto de perfil da família"
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-700 bg-[#1b2838] px-2 py-1 text-[11px] font-bold text-slate-300 transition hover:border-[#66c0f4] hover:text-[#66c0f4]"
                >
                  <Camera className="h-3 w-3" />
                  <span>Foto</span>
                </button>
              )}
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

        <div className="flex items-center gap-3 rounded-xl border border-slate-800 bg-[#1b2838] px-3 py-2 text-[11px]">
          <span className="flex items-center gap-1.5 font-semibold text-[#a4d007]">
            <span className={`h-2 w-2 rounded-full ${presenceDotClass('IN_GAME')}`} />
            {playingCount} jogando
          </span>
          <span className="flex items-center gap-1.5 font-semibold text-[#57cbde]">
            <span className={`h-2 w-2 rounded-full ${presenceDotClass('ONLINE')}`} />
            {onlineCount} online
          </span>
          <button
            type="button"
            onClick={() => void refreshPresence()}
            title={
              lastUpdatedAt
                ? `Atualizado às ${lastUpdatedAt.toLocaleTimeString('pt-BR')} (atualiza a cada 1 min)`
                : 'Atualizar status da Steam'
            }
            className="rounded-md p-1 text-slate-400 transition hover:bg-[#2a475e] hover:text-white"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${presenceLoading ? 'animate-spin' : ''}`} />
          </button>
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
          const presence = presenceByMemberId[m.id];
          const status = presence?.status;
          const inGame = status === 'IN_GAME';
          const online = isOnlineStatus(status);
          const lastSeen = status === 'OFFLINE' ? formatLastSeen(presence?.lastLogoffEpochSeconds) : null;
          return (
            <div
              key={m.id}
              className={`flex flex-col justify-between rounded-xl border p-4 shadow-lg transition ${
                m.active
                  ? inGame
                    ? 'border-[#a4d007]/50 bg-[#1b2838]'
                    : isSelf
                      ? 'border-[#66c0f4]/60 bg-[#1b2838]'
                      : 'border-slate-800 bg-[#1b2838]'
                  : 'border-slate-800/50 bg-[#1b2838]/40 opacity-60'
              }`}
            >
              <div className="flex items-start justify-between gap-3">
                <div className="flex items-center gap-3 min-w-0">
                  <div className="relative shrink-0">
                    {m.avatarUrl ? (
                      <img
                        src={m.avatarUrl}
                        alt={m.personaName}
                        className={`h-11 w-11 rounded-full object-cover ring-2 ${
                          inGame ? 'ring-[#a4d007]' : online ? 'ring-[#57cbde]' : 'ring-transparent'
                        }`}
                      />
                    ) : (
                      <div
                        className={`flex h-11 w-11 items-center justify-center rounded-full bg-[#2a475e] text-sm font-extrabold text-[#66c0f4] ring-2 ${
                          inGame ? 'ring-[#a4d007]' : online ? 'ring-[#57cbde]' : 'ring-transparent'
                        }`}
                      >
                        {getInitials(m.personaName)}
                      </div>
                    )}
                    {presence && (
                      <span
                        className={`absolute -bottom-0.5 -right-0.5 h-3.5 w-3.5 rounded-full border-2 border-[#1b2838] ${presenceDotClass(status)}`}
                      />
                    )}
                  </div>
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <h3
                        className={`truncate text-sm font-bold ${
                          inGame ? 'text-[#a4d007]' : online ? 'text-[#57cbde]' : 'text-white'
                        }`}
                      >
                        {m.personaName}
                      </h3>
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
                    <div className={`mt-0.5 flex items-center gap-1.5 text-[11px] ${presenceTextClass(status)}`}>
                      {presenceLoading && !presence ? (
                        <span className="text-slate-500">Consultando Steam...</span>
                      ) : presence ? (
                        <>
                          <span className={`h-1.5 w-1.5 rounded-full ${presenceDotClass(status)}`} />
                          <span className="font-semibold">
                            {inGame ? 'Jogando agora' : presence.statusLabel}
                          </span>
                          {lastSeen && <span className="text-slate-500">• {lastSeen}</span>}
                        </>
                      ) : null}
                    </div>
                  </div>
                </div>
              </div>

              {/* Detalhes do jogo em andamento */}
              {inGame && presence && (
                <div className="mt-3 overflow-hidden rounded-lg border border-[#a4d007]/30 bg-[#171a21]">
                  {presence.gameCoverUrl && (
                    <img
                      src={presence.gameCoverUrl}
                      alt={presence.gameName ?? 'Jogo'}
                      className="aspect-[460/215] w-full object-cover"
                      onError={(e) => {
                        (e.currentTarget as HTMLImageElement).style.display = 'none';
                      }}
                    />
                  )}
                  <div className="flex items-center justify-between gap-2 px-3 py-2">
                    <div className="flex min-w-0 items-center gap-2">
                      <Gamepad2 className="h-4 w-4 shrink-0 text-[#a4d007]" />
                      <span className="truncate text-xs font-bold text-[#a4d007]">
                        {presence.gameName}
                      </span>
                    </div>
                    {presence.gameStoreUrl && (
                      <a
                        href={presence.gameStoreUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="inline-flex shrink-0 items-center gap-1 text-[10px] font-semibold text-slate-400 transition hover:text-[#66c0f4]"
                      >
                        Ver na loja
                        <ExternalLink className="h-3 w-3" />
                      </a>
                    )}
                  </div>
                </div>
              )}

              {status === 'UNKNOWN' && (
                <p className="mt-3 text-[10px] text-slate-500">
                  Não foi possível obter o status deste perfil. Verifique se o perfil e os "Detalhes do jogo" estão públicos na Steam.
                </p>
              )}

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

      <FamilyAvatarModal
        open={familyAvatarModalOpen}
        currentAvatarUrl={member?.familyAvatarUrl ?? null}
        familyName={member?.familyName || 'Família Steam'}
        onClose={() => setFamilyAvatarModalOpen(false)}
        onSaved={async () => {
          await refreshMe();
          setSuccessMsg('Foto de perfil da família atualizada.');
        }}
      />
    </div>
  );
};
