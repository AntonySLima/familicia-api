import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Shield,
  Users,
  Power,
  Trash2,
  Search,
  RefreshCw,
  CheckCircle2,
  Check,
  Share2,
  ArrowLeft,
  Pencil,
  Camera,
} from 'lucide-react';
import { memberApi, steamApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type { SteamFriendResponse } from '../types/api';
import { extractErrorMessage, getInitials } from '../utils/format';
import { FamilyAvatarModal } from '../components/FamilyAvatarModal';

const DEMO_STEAM_IDS = new Set([
  '76561198000000001',
  '76561198000000002',
  '76561198000000003',
]);

export const AdminConsolePage: React.FC = () => {
  const { member, allMembers, refreshMembers, refreshMe } = useAuth();

  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  // --- Estado: Nome e Foto da Familia ---
  const [familyNameInput, setFamilyNameInput] = useState(member?.familyName ?? '');
  const [savingFamilyName, setSavingFamilyName] = useState(false);
  const [familyAvatarModalOpen, setFamilyAvatarModalOpen] = useState(false);

  useEffect(() => {
    setFamilyNameInput(member?.familyName ?? '');
  }, [member?.familyName]);

  // --- Estado: Gestao de Membros ---
  const [copiedFamilyLink, setCopiedFamilyLink] = useState(false);

  const [friends, setFriends] = useState<SteamFriendResponse[]>([]);
  const [friendSearch, setFriendSearch] = useState('');
  const [loadingFriends, setLoadingFriends] = useState(false);
  const [friendsLoaded, setFriendsLoaded] = useState(false);

  const activeMembers = useMemo(
    () => allMembers.filter((m) => m.active),
    [allMembers]
  );

  const isAdmin = member?.role === 'ADMIN';
  const activeCount = activeMembers.length;

  const handleLoadSteamFriends = useCallback(async (silentError = false) => {
    setLoadingFriends(true);
    if (!silentError) {
      setError(null);
    }
    try {
      const list = await steamApi.getFriends();
      setFriends(list);
      setFriendsLoaded(true);
    } catch (err) {
      if (!silentError) {
        setError(extractErrorMessage(err, 'Erro ao buscar lista de amigos na Steam'));
      }
    } finally {
      setLoadingFriends(false);
    }
  }, []);

  useEffect(() => {
    if (!isAdmin || !member?.steamId || friendsLoaded || loadingFriends) {
      return;
    }
    if (!DEMO_STEAM_IDS.has(member.steamId)) {
      void handleLoadSteamFriends(true);
    }
  }, [isAdmin, member?.steamId, friendsLoaded, loadingFriends, handleLoadSteamFriends]);

  const filteredFriends = useMemo(() => {
    const q = friendSearch.trim().toLowerCase();
    if (!q) return friends;
    return friends.filter(
      (f) =>
        f.personaName.toLowerCase().includes(q) || f.steamId.toLowerCase().includes(q)
    );
  }, [friends, friendSearch]);

  // Se nao for ADMIN, bloqueia o acesso ao Console Admin
  if (!isAdmin) {
    return (
      <div className="mx-auto max-w-xl px-4 py-14">
        <div className="rounded-2xl border border-red-500/40 bg-[#1b2838] p-7 text-center shadow-2xl">
          <div className="mx-auto mb-4 flex h-14 w-14 items-center justify-center rounded-full bg-red-500/15 text-red-400">
            <Shield className="h-7 w-7" />
          </div>
          <h1 className="text-xl font-extrabold text-white">
            Acesso Restrito ao Administrador
          </h1>
          <p className="mt-2 text-xs text-slate-300">
            Apenas o administrador da Família Steam pode acessar o Console de Administração.
          </p>
          <Link
            to="/"
            className="mt-5 inline-flex items-center gap-2 rounded-xl bg-[#66c0f4] px-5 py-2.5 text-xs font-extrabold text-[#171a21] transition hover:bg-[#66c0f4]/90"
          >
            <ArrowLeft className="h-4 w-4" />
            <span>Voltar para o Dashboard</span>
          </Link>
        </div>
      </div>
    );
  }

  // --- Handlers: Nome da Familia ---
  const trimmedFamilyName = familyNameInput.trim().replace(/\s+/g, ' ');
  const familyNameChanged = trimmedFamilyName !== (member?.familyName ?? '');
  const familyNameValid = trimmedFamilyName.length >= 3 && trimmedFamilyName.length <= 60;

  const handleSaveFamilyName = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!familyNameChanged || !familyNameValid) return;
    setError(null);
    setSuccessMsg(null);
    setSavingFamilyName(true);
    try {
      await memberApi.updateFamilyName(trimmedFamilyName);
      await refreshMe();
      setSuccessMsg(`Nome da família alterado para "${trimmedFamilyName}".`);
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao alterar o nome da família'));
    } finally {
      setSavingFamilyName(false);
    }
  };

  // --- Handlers: Gestao de Membros ---
  const handleShareFamily = async () => {
    const shareUrl = `${window.location.origin}/familia/${member?.familyId || ''}`;
    await navigator.clipboard.writeText(shareUrl);
    setCopiedFamilyLink(true);
    setSuccessMsg(`Link da família copiado (${shareUrl})!`);
    setTimeout(() => setCopiedFamilyLink(false), 3000);
  };

  const handleToggleMember = async (id: string) => {
    setError(null);
    setSuccessMsg(null);
    try {
      await memberApi.toggleMember(id);
      await refreshMembers();
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao alterar status do membro'));
    }
  };

  const handleDeleteMember = async (id: string, name: string) => {
    setError(null);
    setSuccessMsg(null);
    try {
      await memberApi.deleteMember(id);
      await refreshMembers();
      setFriends((prev) =>
        prev.map((f) =>
          allMembers.find((m) => m.id === id)?.steamId === f.steamId
            ? { ...f, alreadyInFamily: false }
            : f
        )
      );
      setSuccessMsg(`Membro "${name}" removido da família.`);
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao excluir membro da família'));
    }
  };

  const handleImportFriend = async (friend: SteamFriendResponse) => {
    setError(null);
    setSuccessMsg(null);
    try {
      await memberApi.addMember(
        friend.steamId,
        friend.personaName,
        friend.avatarUrl || undefined
      );
      await refreshMembers();
      setFriends((prev) =>
        prev.map((f) =>
          f.steamId === friend.steamId ? { ...f, alreadyInFamily: true } : f
        )
      );
      setSuccessMsg(`${friend.personaName} foi adicionado(a) à Família Steam!`);
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  return (
    <div className="mx-auto max-w-6xl px-4 py-6">
      {/* Cabecalho do Console Admin */}
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-[#66c0f4]/40 bg-gradient-to-r from-[#1b2838] via-[#2a475e]/70 to-[#1b2838] p-5 shadow-xl">
        <div className="flex items-center gap-3.5">
          {member?.familyAvatarUrl ? (
            <img
              src={member.familyAvatarUrl}
              alt={member.familyName}
              className="h-12 w-12 rounded-2xl border border-slate-700 object-cover shadow-lg"
            />
          ) : (
            <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-[#66c0f4] text-[#171a21] shadow-lg">
              <Shield className="h-6 w-6" />
            </div>
          )}
          <div>
            <div className="flex items-center gap-2">
              <span className="rounded-full bg-[#66c0f4]/20 px-2.5 py-0.5 text-[10px] font-extrabold uppercase tracking-wider text-[#66c0f4]">
                Acesso Exclusivo do Administrador
              </span>
              <span className="font-mono text-xs text-slate-400">
                {member?.familyName}
              </span>
            </div>
            <h1 className="mt-0.5 text-xl font-extrabold text-white">
              Console de Administração da Família
            </h1>
            <p className="text-xs text-slate-300">
              Gerencie os integrantes ativos da sua Família Steam e importe amigos diretamente da sua conta.
            </p>
          </div>
        </div>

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
              <span>Copiar Link da Família</span>
            </>
          )}
        </button>
      </div>

      {error && (
        <div className="mb-5 rounded-xl border border-red-500/40 bg-red-500/10 px-4 py-3 text-xs text-red-300">
          {error}
        </div>
      )}

      {successMsg && (
        <div className="mb-5 rounded-xl border border-[#a4d007]/40 bg-[#a4d007]/10 px-4 py-3 text-xs text-[#a4d007]">
          {successMsg}
        </div>
      )}

      <div className="space-y-6">
        {/* 0. Nome e Foto da Familia */}
        <div className="rounded-2xl border border-slate-800 bg-[#1b2838] p-5 shadow-xl">
          <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
            <div>
              <h2 className="flex items-center gap-2 text-base font-extrabold text-white">
                <Pencil className="h-5 w-5 text-[#66c0f4]" />
                <span>Nome e Foto da Família</span>
              </h2>
              <p className="text-xs text-slate-400">
                Esse nome e foto aparecem para todos os membros na página de rateios, na página da família e no resumo.
              </p>
            </div>

            <button
              type="button"
              onClick={() => setFamilyAvatarModalOpen(true)}
              className="inline-flex items-center gap-2 rounded-xl border border-slate-700 bg-[#171a21] px-3.5 py-2 text-xs font-bold text-slate-200 transition hover:border-[#66c0f4] hover:text-[#66c0f4]"
            >
              <Camera className="h-4 w-4" />
              <span>Alterar foto da família</span>
            </button>
          </div>

          <form onSubmit={handleSaveFamilyName} className="flex flex-col gap-2 sm:flex-row sm:items-start">
            <div className="flex-1">
              <input
                type="text"
                value={familyNameInput}
                onChange={(e) => setFamilyNameInput(e.target.value)}
                maxLength={60}
                placeholder="Ex: Família dos Gamers"
                className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-sm text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
              />
              <div className="mt-1 flex justify-between text-[11px] text-slate-500">
                <span>
                  {trimmedFamilyName.length > 0 && !familyNameValid
                    ? 'Use entre 3 e 60 caracteres.'
                    : ' '}
                </span>
                <span>{trimmedFamilyName.length}/60</span>
              </div>
            </div>
            <div className="flex gap-2">
              {familyNameChanged && (
                <button
                  type="button"
                  onClick={() => setFamilyNameInput(member?.familyName ?? '')}
                  disabled={savingFamilyName}
                  className="rounded-lg border border-slate-700 px-4 py-2 text-xs font-bold text-slate-300 transition hover:bg-[#171a21] disabled:opacity-50"
                >
                  Cancelar
                </button>
              )}
              <button
                type="submit"
                disabled={!familyNameChanged || !familyNameValid || savingFamilyName}
                className="rounded-lg bg-[#66c0f4] px-4 py-2 text-xs font-extrabold text-[#171a21] transition hover:bg-[#66c0f4]/90 disabled:opacity-40"
              >
                {savingFamilyName ? 'Salvando...' : 'Salvar nome'}
              </button>
            </div>
          </form>
        </div>
        {/* 1. Integrantes Atuais com Botoes de Ativar/Desativar e Remover */}
        <div className="rounded-2xl border border-slate-800 bg-[#1b2838] p-5 shadow-xl">
          <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="flex items-center gap-2 text-base font-extrabold text-white">
                <Users className="h-5 w-5 text-[#66c0f4]" />
                <span>Membros Cadastrados ({activeCount}/6 ativos)</span>
              </h2>
              <p className="text-xs text-slate-400">
                Ative, desative ou remova integrantes da sua Família Steam.
              </p>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {allMembers.map((m) => {
              const isSelf = m.id === member?.id;
              return (
                <div
                  key={m.id}
                  className={`flex flex-col justify-between rounded-xl border p-4 shadow transition ${
                    m.active
                      ? isSelf
                        ? 'border-[#66c0f4]/60 bg-[#171a21]'
                        : 'border-slate-800 bg-[#171a21]'
                      : 'border-slate-800/50 bg-[#171a21]/40 opacity-60'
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
                          <h3 className="truncate text-sm font-bold text-white">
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
                      </div>
                    </div>

                    {!isSelf && (
                      <div className="flex items-center gap-1">
                        <button
                          type="button"
                          onClick={() => handleToggleMember(m.id)}
                          className={`rounded-lg p-1.5 text-xs transition ${
                            m.active
                              ? 'text-slate-400 hover:bg-amber-500/15 hover:text-amber-300'
                              : 'text-emerald-400 hover:bg-emerald-500/15'
                          }`}
                          title={m.active ? 'Desativar membro' : 'Reativar membro'}
                        >
                          <Power className="h-4 w-4" />
                        </button>

                        <button
                          type="button"
                          onClick={() => handleDeleteMember(m.id, m.personaName)}
                          className="rounded-lg p-1.5 text-slate-400 transition hover:bg-red-500/15 hover:text-red-400"
                          title="Excluir membro da família"
                        >
                          <Trash2 className="h-4 w-4" />
                        </button>
                      </div>
                    )}
                  </div>

                  <div className="mt-4 flex items-center justify-between border-t border-slate-800 pt-2.5 text-[11px]">
                    <span className={m.pixConfigured ? 'text-[#a4d007]' : 'text-slate-400'}>
                      {m.pixConfigured ? '🔒 Pix cadastrado' : '⚠️ Sem chave Pix'}
                    </span>
                    <span
                      className={
                        m.active ? 'font-semibold text-emerald-400' : 'text-red-400'
                      }
                    >
                      {m.active ? 'Na Família' : 'Inativo'}
                    </span>
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        {/* 2. Lista de Amigos da Steam */}
        <div className="rounded-2xl border border-slate-800 bg-[#1b2838] p-5 shadow-xl">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <Users className="h-5 w-5 text-[#66c0f4]" />
              <div>
                <h2 className="text-sm font-bold text-white">
                  Importar dos Meus Amigos da Steam {friendsLoaded ? `(${friends.length})` : ''}
                </h2>
                <p className="text-[11px] text-slate-400">
                  Sua lista de amigos pública é importada automaticamente da sua conta Steam logada.
                </p>
              </div>
            </div>

            <button
              type="button"
              onClick={() => handleLoadSteamFriends(false)}
              disabled={loadingFriends}
              className="inline-flex items-center gap-1 rounded-lg bg-[#66c0f4]/15 px-3 py-1.5 text-xs font-bold text-[#66c0f4] transition hover:bg-[#66c0f4] hover:text-[#171a21] disabled:opacity-50"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loadingFriends ? 'animate-spin' : ''}`} />
              <span>{loadingFriends ? 'Importando...' : 'Atualizar Lista'}</span>
            </button>
          </div>

          {friendsLoaded && (
            <div className="relative mb-4">
              <Search className="pointer-events-none absolute left-3 top-2.5 h-3.5 w-3.5 text-slate-400" />
              <input
                type="text"
                value={friendSearch}
                onChange={(e) => setFriendSearch(e.target.value)}
                placeholder={`Pesquisar entre seus ${friends.length} amigos pelo nome ou SteamID...`}
                className="w-full rounded-lg border border-slate-700 bg-[#171a21] py-2 pl-8 pr-3 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
              />
            </div>
          )}

          {loadingFriends ? (
            <div className="flex flex-col items-center justify-center gap-2 rounded-xl border border-dashed border-slate-800 bg-[#171a21]/50 py-10 text-xs text-slate-300">
              <RefreshCw className="h-5 w-5 animate-spin text-[#66c0f4]" />
              <span>Importando sua lista de amigos da Steam...</span>
            </div>
          ) : !friendsLoaded ? (
            <div className="rounded-xl border border-dashed border-slate-800 bg-[#171a21]/50 px-4 py-8 text-center text-xs text-slate-400">
              Clique em <strong>Atualizar Lista</strong> para importar seus amigos públicos da Steam.
            </div>
          ) : filteredFriends.length === 0 ? (
            <p className="py-6 text-center text-xs text-slate-400">
              Nenhum amigo encontrado para este filtro.
            </p>
          ) : (
            <div className="grid max-h-96 grid-cols-1 gap-2.5 overflow-y-auto pr-1 sm:grid-cols-2 lg:grid-cols-3">
              {filteredFriends.map((f) => (
                <div
                  key={f.steamId}
                  className="flex items-center justify-between rounded-xl border border-slate-800 bg-[#171a21] px-3 py-2.5 text-xs transition hover:border-slate-700"
                >
                  <div className="flex items-center gap-2.5 min-w-0">
                    {f.avatarUrl ? (
                      <img
                        src={f.avatarUrl}
                        alt={f.personaName}
                        className="h-9 w-9 shrink-0 rounded-full object-cover"
                      />
                    ) : (
                      <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-[#2a475e] text-[10px] font-bold text-[#66c0f4]">
                        {getInitials(f.personaName)}
                      </div>
                    )}
                    <div className="min-w-0">
                      <p className="truncate font-bold text-white">{f.personaName}</p>
                    </div>
                  </div>

                  {f.alreadyInFamily ? (
                    <span className="inline-flex shrink-0 items-center gap-1 rounded bg-[#a4d007]/15 px-2.5 py-1 text-[11px] font-bold text-[#a4d007]">
                      <CheckCircle2 className="h-3.5 w-3.5" />
                      Na Família
                    </span>
                  ) : (
                    <button
                      type="button"
                      disabled={activeCount >= 6}
                      onClick={() => handleImportFriend(f)}
                      className="shrink-0 rounded-lg bg-[#66c0f4] px-3 py-1.5 text-[11px] font-extrabold text-[#171a21] hover:bg-[#66c0f4]/90 disabled:opacity-40"
                    >
                      + Adicionar ({activeCount}/6)
                    </button>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>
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
