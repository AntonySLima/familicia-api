import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  Flame,
  Plus,
  Hand,
  LogOut as LeaveIcon,
  Lock,
  QrCode,
  Share2,
  Check,
  Trash2,
  ShoppingCart,
  TrendingDown,
  RotateCcw,
  Sparkles,
  AlertTriangle,
  Gamepad2,
  ThumbsUp,
  ThumbsDown,
  MessageCircle,
  Camera,
  Zap,
  Clock,
} from 'lucide-react';
import { splitApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type { ParticipantResponse, SplitResponse, VoteType } from '../types/api';
import {
  extractErrorMessage,
  formatCountdown,
  formatCurrency,
  formatDeadlineDuration,
  getInitials,
} from '../utils/format';
import { SuggestGameModal } from '../components/SuggestGameModal';
import { CloseSplitModal } from '../components/CloseSplitModal';
import { PixPaymentModal } from '../components/PixPaymentModal';
import { SuggestionCommentsModal } from '../components/SuggestionCommentsModal';
import { FamilyAvatarModal } from '../components/FamilyAvatarModal';
import { isOnlineStatus, presenceDotClass, useFamilyPresence } from '../hooks/useFamilyPresence';

interface DashboardPageProps {
  onOpenPixConfig: () => void;
}

type ActiveSplitTab = 'OPEN' | 'AWAITING_PAYMENT';

export const DashboardPage: React.FC<DashboardPageProps> = ({ onOpenPixConfig }) => {
  const { member, allMembers, refreshMe } = useAuth();
  const { presenceByMemberId } = useFamilyPresence();
  const [searchParams, setSearchParams] = useSearchParams();
  const [splits, setSplits] = useState<SplitResponse[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [activeTab, setActiveTab] = useState<ActiveSplitTab>(() =>
    searchParams.get('tab') === 'AWAITING_PAYMENT' ? 'AWAITING_PAYMENT' : 'OPEN'
  );
  const [selectedMemberFilter, setSelectedMemberFilter] = useState<string>('ALL');
  const [actionError, setActionError] = useState<string | null>(null);
  const [copiedTokenId, setCopiedTokenId] = useState<string | null>(null);

  const [suggestModalOpen, setSuggestModalOpen] = useState(false);
  const [familyAvatarModalOpen, setFamilyAvatarModalOpen] = useState(false);
  const [splitToClose, setSplitToClose] = useState<SplitResponse | null>(null);
  const [commentsSplitId, setCommentsSplitId] = useState<string | null>(null);
  const [votingSplitId, setVotingSplitId] = useState<string | null>(null);
  const [cancelledBanner, setCancelledBanner] = useState<string | null>(null);
  const [nowMs, setNowMs] = useState<number>(() => Date.now());
  const checkedExpiredIdsRef = useRef<Set<string>>(new Set());
  const [pixModalData, setPixModalData] = useState<{
    split: SplitResponse;
    participant: ParticipantResponse;
  } | null>(null);
  const [confirmedBanner, setConfirmedBanner] = useState<{
    personaName: string;
    amount: number;
    gameTitle: string;
  } | null>(null);

  useEffect(() => {
    if (searchParams.get('tab') === 'AWAITING_PAYMENT') {
      setActiveTab('AWAITING_PAYMENT');
      setSearchParams({}, { replace: true });
    }
  }, [searchParams, setSearchParams]);

  const loadSplits = useCallback(async () => {
    setLoading(true);
    try {
      const data = await splitApi.listSplits();
      setSplits(data);
    } catch (err) {
      setActionError(extractErrorMessage(err, 'Erro ao carregar rateios'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadSplits();
  }, [loadSplits, member?.id]);

  const hasActiveDeadlines = useMemo(
    () => splits.some((s) => s.status === 'AWAITING_PAYMENT' && Boolean(s.paymentDeadlineAt)),
    [splits]
  );

  useEffect(() => {
    if (!hasActiveDeadlines) return;
    setNowMs(Date.now());
    const timer = setInterval(() => setNowMs(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [hasActiveDeadlines]);

  useEffect(() => {
    for (const s of splits) {
      if (s.status !== 'AWAITING_PAYMENT' || !s.paymentDeadlineAt) continue;
      const deadlineMs = new Date(s.paymentDeadlineAt).getTime();
      if (!Number.isNaN(deadlineMs) && nowMs >= deadlineMs && !checkedExpiredIdsRef.current.has(s.id)) {
        checkedExpiredIdsRef.current.add(s.id);
        void splitApi
          .checkExpiration(s.id)
          .then((updated) => {
            setSplits((prev) => prev.map((item) => (item.id === updated.id ? updated : item)));
            if (updated.status === 'CANCELLED') {
              setCancelledBanner(
                `O prazo de "${updated.gameTitle}" expirou. As cotas pagas foram estornadas automaticamente.`
              );
              setTimeout(() => setCancelledBanner(null), 6000);
            }
          })
          .catch(() => {
            checkedExpiredIdsRef.current.delete(s.id);
          });
      }
    }
  }, [splits, nowMs]);

  // Verifica se o usuario logado possui alguma cota Pix PENDENTE em rateios AWAITING_PAYMENT
  const pendingDebtInfo = useMemo(() => {
    if (!member) return { count: 0, totalAmount: 0 };
    let count = 0;
    let totalAmount = 0;
    for (const s of splits) {
      if (s.status === 'AWAITING_PAYMENT') {
        for (const p of s.participants) {
          if (p.member.id === member.id && p.status === 'PENDING') {
            count++;
            totalAmount += p.amountOwed;
          }
        }
      }
    }
    return {
      count,
      totalAmount: Math.round(totalAmount * 100) / 100,
    };
  }, [splits, member]);

  const hasPendingPayment = pendingDebtInfo.count > 0;

  const filteredSplits = useMemo(() => {
    return splits.filter((s) => {
      if (s.status !== activeTab) return false;
      if (selectedMemberFilter !== 'ALL') {
        return s.participants.some((p) => p.member.id === selectedMemberFilter);
      }
      return true;
    });
  }, [splits, activeTab, selectedMemberFilter]);

  const countsByStatus = useMemo(() => {
    const filterByMember = (s: SplitResponse) =>
      selectedMemberFilter === 'ALL' ||
      s.participants.some((p) => p.member.id === selectedMemberFilter);

    return {
      OPEN: splits.filter((s) => s.status === 'OPEN' && filterByMember(s)).length,
      AWAITING_PAYMENT: splits.filter((s) => s.status === 'AWAITING_PAYMENT' && filterByMember(s))
        .length,
    };
  }, [splits, selectedMemberFilter]);

  const handleJoin = async (splitId: string) => {
    setActionError(null);
    try {
      await splitApi.joinSplit(splitId);
      await loadSplits();
    } catch (err) {
      setActionError(extractErrorMessage(err));
    }
  };

  const handleLeave = async (splitId: string) => {
    setActionError(null);
    try {
      await splitApi.leaveSplit(splitId);
      await loadSplits();
    } catch (err) {
      setActionError(extractErrorMessage(err));
    }
  };

  const handleTogglePaymentStatus = async (
    split: SplitResponse,
    participant: ParticipantResponse
  ) => {
    setActionError(null);
    const nextStatus = participant.status === 'PAID' ? 'PENDING' : 'PAID';
    try {
      await splitApi.updateParticipantStatus(split.id, participant.id, nextStatus);
      await loadSplits();
      if (nextStatus === 'PAID') {
        setConfirmedBanner({
          personaName: participant.member.personaName,
          amount: participant.amountOwed,
          gameTitle: split.gameTitle,
        });
        setTimeout(() => setConfirmedBanner(null), 2600);
      }
    } catch (err) {
      setActionError(extractErrorMessage(err));
    }
  };

  const handleDeleteSplit = async (splitId: string) => {
    setActionError(null);
    try {
      await splitApi.deleteSplit(splitId);
      await loadSplits();
    } catch (err) {
      setActionError(extractErrorMessage(err));
    }
  };

  const handleSplitUpdated = useCallback((updated: SplitResponse) => {
    setSplits((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
  }, []);

  const handleRetryPayout = async (splitId: string) => {
    setActionError(null);
    try {
      const updated = await splitApi.retryPayout(splitId);
      handleSplitUpdated(updated);
    } catch (err) {
      setActionError(extractErrorMessage(err));
    }
  };

  const handleSplitCancelledNotice = useCallback((cancelled: SplitResponse) => {
    setCancelledBanner(
      `A sugestão "${cancelled.gameTitle}" foi removida pela maioria dos votos da família.`
    );
    setTimeout(() => setCancelledBanner(null), 4500);
  }, []);

  const handleQuickVote = async (split: SplitResponse, voteType: VoteType) => {
    if (votingSplitId) return;
    setActionError(null);
    setVotingSplitId(split.id);
    try {
      const updated =
        split.voteSummary?.myVote === voteType
          ? await splitApi.removeVote(split.id)
          : await splitApi.voteSplit(split.id, voteType);
      handleSplitUpdated(updated);
      if (updated.status === 'CANCELLED') {
        handleSplitCancelledNotice(updated);
      }
    } catch (err) {
      setActionError(extractErrorMessage(err));
    } finally {
      setVotingSplitId(null);
    }
  };

  const commentsSplit = useMemo(
    () => splits.find((s) => s.id === commentsSplitId) || null,
    [splits, commentsSplitId]
  );

  const handleCopyPublicLink = async (split: SplitResponse) => {
    const url = `${window.location.origin}/cobranca/${split.shareToken}`;
    await navigator.clipboard.writeText(url);
    setCopiedTokenId(split.id);
    setTimeout(() => setCopiedTokenId(null), 2000);
  };

  const activeMembers = allMembers.filter((m) => m.active);

  return (
    <div className="mx-auto max-w-7xl px-4 py-6">
      {/* Topo Enxuto: Foto + Nome da Familia + Botao Sugerir Jogo */}
      <div className="mb-5 flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-slate-800 bg-[#1b2838] p-5 shadow-lg">
        <div className="flex items-center gap-4">
          {member?.role === 'ADMIN' ? (
            <button
              type="button"
              onClick={() => setFamilyAvatarModalOpen(true)}
              title="Alterar foto de perfil da família"
              className="group relative shrink-0 focus:outline-none"
            >
              {member.familyAvatarUrl ? (
                <img
                  src={member.familyAvatarUrl}
                  alt={member.familyName}
                  className="h-14 w-14 rounded-2xl border border-slate-700 object-cover shadow transition group-hover:opacity-85"
                />
              ) : (
                <div className="flex h-14 w-14 items-center justify-center rounded-2xl border border-slate-700 bg-[#171a21] text-[#66c0f4] shadow transition group-hover:border-[#66c0f4]">
                  <Gamepad2 className="h-7 w-7" />
                </div>
              )}
              <span className="absolute -bottom-1 -right-1 flex h-6 w-6 items-center justify-center rounded-full border border-slate-700 bg-[#171a21] text-slate-200 shadow transition group-hover:bg-[#66c0f4] group-hover:text-[#171a21]">
                <Camera className="h-3 w-3" />
              </span>
            </button>
          ) : member?.familyAvatarUrl ? (
            <img
              src={member.familyAvatarUrl}
              alt={member.familyName}
              className="h-14 w-14 shrink-0 rounded-2xl border border-slate-700 object-cover shadow"
            />
          ) : (
            <div className="flex h-14 w-14 shrink-0 items-center justify-center rounded-2xl border border-slate-700 bg-[#171a21] text-[#66c0f4] shadow">
              <Gamepad2 className="h-7 w-7" />
            </div>
          )}

          <div>
            <p className="text-[11px] font-bold uppercase tracking-wider text-slate-400">
              Jogos & Rateios
            </p>
            <h1 className="text-xl font-extrabold text-white">
              {member?.familyName || 'Família Steam'}
            </h1>
            <p className="mt-0.5 text-xs text-slate-400">
              Sugira jogos da Steam para a família, entre nos rateios abertos e acompanhe as cobranças Pix em andamento.
            </p>
          </div>
        </div>

        <button
          type="button"
          disabled={hasPendingPayment}
          onClick={() => setSuggestModalOpen(true)}
          title={
            hasPendingPayment
              ? 'Quite seus pagamentos Pix pendentes para poder sugerir novos jogos'
              : 'Sugerir um novo jogo para rateio'
          }
          className={`flex items-center gap-2 rounded-xl px-5 py-3 text-xs font-extrabold shadow-md transition ${
            hasPendingPayment
              ? 'cursor-not-allowed border border-amber-500/40 bg-slate-800 text-slate-400 opacity-70'
              : 'bg-[#66c0f4] text-[#171a21] hover:bg-[#66c0f4]/90'
          }`}
        >
          {hasPendingPayment ? (
            <>
              <Lock className="h-4 w-4 text-amber-400" />
              <span>Sugerir Jogo (Pix Pendente)</span>
            </>
          ) : (
            <>
              <Plus className="h-4 w-4" />
              <span>Sugerir Jogo</span>
            </>
          )}
        </button>
      </div>

      {/* Alerta de Inadimplencia / Pagamento Pix Pendente */}
      {hasPendingPayment && (
        <div className="mb-5 flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-amber-500/50 bg-amber-500/10 px-5 py-4 text-xs text-amber-200 shadow-lg">
          <div className="flex items-start gap-3">
            <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-400" />
            <div>
              <p className="font-extrabold text-amber-300">
                Você possui {pendingDebtInfo.count}{' '}
                {pendingDebtInfo.count === 1 ? 'pagamento Pix pendente' : 'pagamentos Pix pendentes'}{' '}
                ({formatCurrency(pendingDebtInfo.totalAmount)})
              </p>
              <p className="mt-0.5 text-amber-200/90">
                Enquanto houver cota pendente em seu nome, você não pode sugerir novos jogos nem entrar em novos rateios.
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={() => {
              setActiveTab('AWAITING_PAYMENT');
              setSelectedMemberFilter(member?.id || 'ALL');
            }}
            className="inline-flex items-center gap-1.5 rounded-xl bg-amber-400 px-4 py-2 text-xs font-extrabold text-[#171a21] shadow transition hover:bg-amber-300"
          >
            <QrCode className="h-4 w-4" />
            <span>Ver Minhas Cobranças Pix</span>
          </button>
        </div>
      )}

      {/* Filtro por Membro da Familia */}
      <div className="mb-5 flex flex-wrap items-center gap-2">
        <span className="mr-1 text-xs font-semibold uppercase tracking-wider text-slate-400">
          Filtrar por membro:
        </span>
        <button
          type="button"
          onClick={() => setSelectedMemberFilter('ALL')}
          className={`rounded-full px-3 py-1 text-xs font-semibold transition ${
            selectedMemberFilter === 'ALL'
              ? 'bg-[#66c0f4] text-[#171a21]'
              : 'border border-slate-700 bg-[#1b2838] text-slate-300 hover:border-slate-500'
          }`}
        >
          Todos
        </button>
        {activeMembers.map((m) => {
          const presence = presenceByMemberId[m.id];
          const isSelected = selectedMemberFilter === m.id;
          const inGame = presence?.status === 'IN_GAME';
          const online = isOnlineStatus(presence?.status);
          return (
            <button
              key={m.id}
              type="button"
              onClick={() => setSelectedMemberFilter(m.id)}
              title={
                inGame
                  ? `${m.personaName} está jogando ${presence?.gameName ?? ''}`
                  : presence
                    ? `${m.personaName} • ${presence.statusLabel}`
                    : m.personaName
              }
              className={`flex items-center gap-1.5 px-3 text-xs font-semibold transition ${
                inGame ? 'rounded-xl py-1' : 'rounded-full py-1'
              } ${
                isSelected
                  ? 'bg-[#66c0f4] text-[#171a21]'
                  : inGame
                    ? 'border border-[#a4d007]/50 bg-[#1b2838] text-[#a4d007] hover:border-[#a4d007]'
                    : 'border border-slate-700 bg-[#1b2838] text-slate-300 hover:border-slate-500'
              }`}
            >
              {(inGame || online) && (
                <span
                  className={`h-2 w-2 shrink-0 rounded-full ${presenceDotClass(presence?.status)} ${
                    inGame ? 'animate-pulse' : ''
                  }`}
                />
              )}
              <span className="flex min-w-0 flex-col items-start text-left leading-tight">
                <span className="flex items-center gap-1">
                  <span>{m.personaName}</span>
                  {m.id === member?.id && <span className="text-[10px] opacity-75">(Você)</span>}
                </span>
                {inGame && presence?.gameName && (
                  <span
                    className={`max-w-[160px] truncate text-[10px] font-medium ${
                      isSelected ? 'text-[#171a21]/75' : 'text-[#a4d007]/80'
                    }`}
                  >
                    {presence.gameName}
                  </span>
                )}
              </span>
            </button>
          );
        })}
      </div>

      {/* Abas Ativas: Sugestoes Abertas e Cobrancas Pix */}
      <div className="mb-6 flex flex-wrap gap-2 border-b border-slate-800 pb-3">
        <button
          type="button"
          onClick={() => setActiveTab('OPEN')}
          className={`flex items-center gap-2 rounded-lg px-4 py-2 text-xs font-bold transition ${
            activeTab === 'OPEN'
              ? 'bg-[#2a475e] text-[#66c0f4] shadow'
              : 'text-slate-400 hover:bg-[#1b2838] hover:text-white'
          }`}
        >
          <Flame className="h-4 w-4 text-orange-400" />
          <span>Sugestões Abertas ({countsByStatus.OPEN})</span>
        </button>

        <button
          type="button"
          onClick={() => setActiveTab('AWAITING_PAYMENT')}
          className={`flex items-center gap-2 rounded-lg px-4 py-2 text-xs font-bold transition ${
            activeTab === 'AWAITING_PAYMENT'
              ? 'bg-[#2a475e] text-[#66c0f4] shadow'
              : 'text-slate-400 hover:bg-[#1b2838] hover:text-white'
          }`}
        >
          <QrCode className="h-4 w-4 text-amber-400" />
          <span>Cobranças Pix ({countsByStatus.AWAITING_PAYMENT})</span>
        </button>
      </div>

      {actionError && (
        <div className="mb-4 rounded-xl border border-red-500/40 bg-red-500/10 px-4 py-3 text-xs text-red-300">
          {actionError}
        </div>
      )}

      {cancelledBanner && (
        <div className="mb-4 rounded-xl border border-amber-500/40 bg-amber-500/10 px-4 py-3 text-xs font-semibold text-amber-300">
          {cancelledBanner}
        </div>
      )}

      {/* Listagem de Cards */}
      {loading ? (
        <div className="py-16 text-center text-sm text-slate-400">Carregando rateios...</div>
      ) : filteredSplits.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-800 bg-[#1b2838]/40 py-14 text-center">
          <p className="text-sm font-semibold text-slate-300">
            Nenhum jogo encontrado nesta aba.
          </p>
          {activeTab === 'OPEN' && !hasPendingPayment && (
            <button
              type="button"
              onClick={() => setSuggestModalOpen(true)}
              className="mt-3 inline-flex items-center gap-1.5 rounded-lg bg-[#66c0f4] px-4 py-2 text-xs font-bold text-[#171a21]"
            >
              <Plus className="h-4 w-4" />
              <span>Sugerir o Primeiro Jogo</span>
            </button>
          )}
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
          {filteredSplits.map((split) => {
            const participantCount = split.participants.length;
            const iAmInSplit = split.participants.some((p) => p.member.id === member?.id);
            const currentShare =
              participantCount > 0 ? split.totalAmount / participantCount : split.totalAmount;
            const nextShareIfOneMoreJoins =
              participantCount < 6 ? split.totalAmount / (participantCount + 1) : null;

            const canManagePayments = split.createdBy.id === member?.id;
            const canDelete =
              member?.role === 'ADMIN' ||
              split.createdBy.id === member?.id ||
              split.buyer?.id === member?.id;

            const paidCount = split.participants.filter((p) => p.status === 'PAID').length;
            const progressPercent =
              participantCount > 0 ? Math.round((paidCount / participantCount) * 100) : 0;

            return (
              <div
                key={split.id}
                className="flex flex-col overflow-hidden rounded-2xl border border-slate-800 bg-[#1b2838] shadow-xl"
              >
                {/* Capa Oficial do Jogo */}
                <div className="relative h-36 w-full bg-[#171a21]">
                  {split.gameCoverUrl ? (
                    <img
                      src={split.gameCoverUrl}
                      alt={split.gameTitle}
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <div className="flex h-full w-full items-center justify-center bg-gradient-to-r from-[#171a21] to-[#2a475e] text-lg font-extrabold text-slate-500">
                      {split.gameTitle}
                    </div>
                  )}
                  <div className="absolute inset-0 bg-gradient-to-t from-[#1b2838] via-[#1b2838]/30 to-transparent" />

                  <div className="absolute top-3 right-3 flex items-center gap-1.5">
                    {split.status !== 'OPEN' && (
                      <button
                        type="button"
                        onClick={() => handleCopyPublicLink(split)}
                        className="flex items-center gap-1 rounded-lg bg-[#171a21]/90 px-2.5 py-1.5 text-[11px] font-bold text-[#66c0f4] backdrop-blur transition hover:bg-[#2a475e]"
                        title="Copiar link público para WhatsApp/Discord"
                      >
                        {copiedTokenId === split.id ? (
                          <>
                            <Check className="h-3.5 w-3.5 text-[#a4d007]" />
                            <span className="text-[#a4d007]">Link Copiado!</span>
                          </>
                        ) : (
                          <>
                            <Share2 className="h-3.5 w-3.5" />
                            <span>Link Pix</span>
                          </>
                        )}
                      </button>
                    )}

                    {canDelete && (
                      <button
                        type="button"
                        onClick={() => handleDeleteSplit(split.id)}
                        className="rounded-lg bg-[#171a21]/90 p-1.5 text-slate-400 backdrop-blur hover:text-red-400"
                        title="Remover rateio"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>

                  <div className="absolute bottom-2 left-4 right-4 flex items-end justify-between">
                    <div>
                      <h3 className="text-base font-extrabold text-white drop-shadow">
                        {split.gameTitle}
                      </h3>
                      <p className="text-[11px] text-slate-300">
                        Sugerido por <strong>{split.createdBy.personaName}</strong>
                      </p>
                    </div>
                    <span className="rounded-lg bg-[#171a21]/90 px-2.5 py-1 text-xs font-extrabold text-white">
                      Total: {formatCurrency(split.totalAmount)}
                    </span>
                  </div>
                </div>

                {/* Conteudo do Card conforme a Etapa */}
                <div className="flex flex-1 flex-col justify-between p-4">
                  {split.status === 'OPEN' ? (
                    <>
                      {/* Etapa 1: Sugestao Aberta */}
                      <div>
                        {split.description && (
                          <div className="mb-3 rounded-xl border border-slate-800 bg-[#171a21] px-3 py-2.5">
                            <p className="mb-1 text-[10px] font-bold uppercase tracking-wider text-slate-400">
                              Mensagem de {split.createdBy.personaName}
                            </p>
                            <p className="whitespace-pre-wrap break-words text-xs leading-relaxed text-slate-200">
                              {split.description}
                            </p>
                          </div>
                        )}

                        <p className="mb-2 text-xs font-semibold text-slate-300">
                          Quem já entrou ({participantCount}/6):
                        </p>
                        <div className="mb-4 flex flex-wrap gap-1.5">
                          {split.participants.map((p) => (
                            <span
                              key={p.id}
                              className="inline-flex items-center gap-1.5 rounded-full border border-slate-700 bg-[#171a21] px-2.5 py-1 text-xs font-medium text-slate-200"
                            >
                              <span className="flex h-4 w-4 items-center justify-center rounded-full bg-[#2a475e] text-[9px] font-bold text-[#66c0f4]">
                                {getInitials(p.member.personaName)}
                              </span>
                              {p.member.personaName}
                            </span>
                          ))}
                        </div>

                        {/* Box de Valor Atual + Simulacao de +1 Membro */}
                        <div className="rounded-xl border border-slate-800 bg-[#171a21] p-3">
                          <div className="flex items-center justify-between">
                            <span className="text-xs text-slate-300">
                              Agora ({participantCount}{' '}
                              {participantCount === 1 ? 'pessoa' : 'pessoas'}):
                            </span>
                            <span className="text-sm font-extrabold text-white">
                              {formatCurrency(currentShare)} /cada
                            </span>
                          </div>

                          {nextShareIfOneMoreJoins !== null && (
                            <div className="mt-1.5 flex items-center justify-between border-t border-slate-800/80 pt-1.5 text-xs text-[#66c0f4]">
                              <span className="flex items-center gap-1 font-medium">
                                <TrendingDown className="h-3.5 w-3.5" />
                                Se +1 membro entrar ({participantCount + 1} pessoas):
                              </span>
                              <span className="font-extrabold">
                                {formatCurrency(nextShareIfOneMoreJoins)} /cada!
                              </span>
                            </div>
                          )}

                          <div className="mt-1.5 flex items-center justify-between border-t border-slate-800/80 pt-1.5 text-[11px] text-slate-400">
                            <span className="flex items-center gap-1">
                              <Clock className="h-3 w-3 text-[#66c0f4]" />
                              Prazo após fechar:
                            </span>
                            <span className="font-bold text-slate-200">
                              {formatDeadlineDuration(split.paymentDeadlineMinutes)}
                            </span>
                          </div>
                        </div>

                        {/* Barra compacta de Votos e Comentarios */}
                        {(() => {
                          const isCreator = split.createdBy.id === member?.id;
                          const voteSummary = split.voteSummary;
                          const approveCount = voteSummary?.approveCount ?? 0;
                          const rejectCount = voteSummary?.rejectCount ?? 0;
                          const requiredToCancel = voteSummary?.rejectionsRequiredToCancel ?? 0;
                          const commentCount = voteSummary?.commentCount ?? 0;
                          const myVote = voteSummary?.myVote ?? null;
                          const isVotingThis = votingSplitId === split.id;

                          return (
                            <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-800 bg-[#171a21] px-3 py-2">
                              <div className="flex items-center gap-1.5">
                                <button
                                  type="button"
                                  disabled={isCreator || isVotingThis}
                                  onClick={() => handleQuickVote(split, 'APPROVE')}
                                  title={
                                    isCreator
                                      ? 'Quem sugeriu o jogo não pode votar, apenas comentar'
                                      : myVote === 'APPROVE'
                                        ? 'Remover voto de aprovação'
                                        : 'Aprovar sugestão'
                                  }
                                  className={`inline-flex items-center gap-1 rounded-lg border px-2.5 py-1 text-[11px] font-bold transition ${
                                    myVote === 'APPROVE'
                                      ? 'border-[#a4d007]/60 bg-[#a4d007]/15 text-[#a4d007]'
                                      : 'border-slate-700 bg-[#1b2838] text-slate-300 hover:border-[#a4d007]/50 hover:text-[#a4d007]'
                                  } disabled:cursor-not-allowed disabled:opacity-60`}
                                >
                                  <ThumbsUp className="h-3.5 w-3.5" />
                                  <span>{approveCount}</span>
                                </button>

                                <button
                                  type="button"
                                  disabled={isCreator || isVotingThis}
                                  onClick={() => handleQuickVote(split, 'REJECT')}
                                  title={
                                    isCreator
                                      ? 'Quem sugeriu o jogo não pode votar, apenas comentar'
                                      : myVote === 'REJECT'
                                        ? 'Remover voto para remover'
                                        : requiredToCancel > 0
                                          ? `Votar para remover (${rejectCount}/${requiredToCancel} votos necessários)`
                                          : 'Votar para remover sugestão'
                                  }
                                  className={`inline-flex items-center gap-1 rounded-lg border px-2.5 py-1 text-[11px] font-bold transition ${
                                    myVote === 'REJECT'
                                      ? 'border-red-500/60 bg-red-500/15 text-red-400'
                                      : 'border-slate-700 bg-[#1b2838] text-slate-300 hover:border-red-500/50 hover:text-red-400'
                                  } disabled:cursor-not-allowed disabled:opacity-60`}
                                >
                                  <ThumbsDown className="h-3.5 w-3.5" />
                                  <span>
                                    {rejectCount}
                                    {requiredToCancel > 0 ? `/${requiredToCancel}` : ''}
                                  </span>
                                </button>
                              </div>

                              <button
                                type="button"
                                onClick={() => setCommentsSplitId(split.id)}
                                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-700 bg-[#1b2838] px-2.5 py-1 text-[11px] font-bold text-slate-300 transition hover:border-[#66c0f4] hover:text-[#66c0f4]"
                              >
                                <MessageCircle className="h-3.5 w-3.5" />
                                <span>
                                  Comentários{commentCount > 0 ? ` (${commentCount})` : ''}
                                </span>
                              </button>
                            </div>
                          );
                        })()}
                      </div>

                      <div className="mt-4 flex flex-wrap items-center gap-2">
                        {!iAmInSplit ? (
                          <button
                            type="button"
                            disabled={hasPendingPayment}
                            onClick={() => handleJoin(split.id)}
                            title={
                              hasPendingPayment
                                ? 'Quite seus pagamentos Pix pendentes para entrar em novos rateios'
                                : 'Entrar neste rateio'
                            }
                            className={`flex flex-1 items-center justify-center gap-1.5 rounded-xl px-3 py-2 text-xs font-extrabold transition ${
                              hasPendingPayment
                                ? 'cursor-not-allowed border border-amber-500/40 bg-slate-800 text-slate-400 opacity-70'
                                : 'bg-[#66c0f4] text-[#171a21] hover:bg-[#66c0f4]/90'
                            }`}
                          >
                            {hasPendingPayment ? (
                              <>
                                <Lock className="h-3.5 w-3.5 text-amber-400" />
                                <span>Bloqueado (Pix Pendente)</span>
                              </>
                            ) : (
                              <>
                                <Hand className="h-4 w-4" />
                                <span>Tô Dentro! (Entrar)</span>
                              </>
                            )}
                          </button>
                        ) : (
                          <button
                            type="button"
                            onClick={() => handleLeave(split.id)}
                            disabled={participantCount <= 1}
                            className="flex items-center justify-center gap-1.5 rounded-xl border border-slate-700 bg-[#171a21] px-3 py-2 text-xs font-semibold text-slate-300 transition hover:border-red-400 hover:text-red-300 disabled:opacity-40"
                            title={
                              participantCount <= 1
                                ? 'Único participante da sugestão'
                                : 'Sair da sugestão'
                            }
                          >
                            <LeaveIcon className="h-3.5 w-3.5" />
                            <span>Sair</span>
                          </button>
                        )}

                        {split.createdBy.id === member?.id ? (
                          <button
                            type="button"
                            onClick={() => setSplitToClose(split)}
                            className="flex flex-1 items-center justify-center gap-1.5 rounded-xl bg-[#a4d007] px-3 py-2 text-xs font-extrabold text-[#171a21] transition hover:bg-[#a4d007]/90"
                          >
                            <Lock className="h-3.5 w-3.5" />
                            <span>Fechar & Gerar Pix</span>
                          </button>
                        ) : (
                          <div className="flex flex-1 items-center justify-center gap-1.5 rounded-xl border border-slate-800 bg-[#171a21]/80 px-3 py-2 text-[11px] font-medium text-slate-400">
                            <Lock className="h-3.5 w-3.5 text-slate-500" />
                            <span>Aguardando {split.createdBy.personaName} fechar</span>
                          </div>
                        )}
                      </div>
                    </>
                  ) : (
                    <>
                      {/* Etapa 2: Cobrancas Pix */}
                      <div>
                        <div className="mb-2 flex items-center justify-between text-xs text-slate-300">
                          <span className="flex items-center gap-1.5">
                            <span>
                              Progresso: <strong>{paidCount}/{participantCount}</strong> pagos
                            </span>
                            {split.asaasManaged && (
                              <span className="inline-flex items-center gap-1 rounded bg-[#a4d007]/15 px-1.5 py-0.5 text-[10px] font-bold text-[#a4d007]">
                                <Zap className="h-2.5 w-2.5" />
                                Asaas
                              </span>
                            )}
                          </span>
                          <span className="font-bold text-[#a4d007]">
                            {formatCurrency(split.totalPaid)} /{' '}
                            {formatCurrency(split.totalAmount + (split.pixFeeTotal ?? 0))}
                          </span>
                        </div>
                        <div className="mb-4 h-2 w-full overflow-hidden rounded-full bg-[#171a21]">
                          <div
                            className="h-full bg-[#a4d007] transition-all"
                            style={{ width: `${progressPercent}%` }}
                          />
                        </div>

                        {split.paymentDeadlineAt && (() => {
                          const countdown = formatCountdown(split.paymentDeadlineAt, nowMs);
                          const isUrgent = !countdown.expired && countdown.remainingMs < 10 * 60 * 1000;
                          return (
                            <div
                              className={`mb-3 flex items-center justify-between gap-2 rounded-xl border px-3 py-2 text-[11px] ${
                                countdown.expired || isUrgent
                                  ? 'border-red-500/40 bg-red-500/10 text-red-300'
                                  : 'border-amber-500/40 bg-amber-500/10 text-amber-200'
                              }`}
                            >
                              <span className="flex items-center gap-1.5 font-semibold">
                                <Clock className="h-3.5 w-3.5 shrink-0" />
                                <span>
                                  {countdown.expired
                                    ? 'Prazo encerrado — processando estorno...'
                                    : 'Prazo restante para quitar:'}
                                </span>
                              </span>
                              <span className="font-mono text-xs font-extrabold">{countdown.label}</span>
                            </div>
                          );
                        })()}

                        <div className="space-y-2">
                          {split.participants.map((p) => {
                            const isBuyer = split.buyer?.id === p.member.id;
                            const isPaid = p.status === 'PAID';

                            return (
                              <div
                                key={p.id}
                                className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-slate-800 bg-[#171a21] px-3 py-2 text-xs"
                              >
                                <div className="flex items-center gap-2">
                                  <span className="font-semibold text-white">
                                    {p.member.personaName}
                                  </span>
                                  {isBuyer && (
                                    <span className="inline-flex items-center gap-1 rounded bg-[#66c0f4]/15 px-2 py-0.5 text-[10px] font-bold text-[#66c0f4]">
                                      <ShoppingCart className="h-3 w-3" />
                                      Comprador
                                    </span>
                                  )}
                                </div>

                                <div className="flex items-center gap-2">
                                  <span className="font-bold text-slate-200">
                                    {formatCurrency(p.amountOwed)}
                                  </span>

                                  {!isBuyer && (
                                    <>
                                      {isPaid ? (
                                        <span className="rounded bg-[#a4d007]/15 px-2 py-0.5 text-[10px] font-bold text-[#a4d007]">
                                          PAGO
                                        </span>
                                      ) : (
                                        <span className="rounded bg-amber-500/15 px-2 py-0.5 text-[10px] font-bold text-amber-300">
                                          PENDENTE
                                        </span>
                                      )}

                                      {!isPaid && p.pixPayload && (
                                        <button
                                          type="button"
                                          onClick={() =>
                                            setPixModalData({ split, participant: p })
                                          }
                                          className="inline-flex items-center gap-1 rounded-lg bg-[#66c0f4] px-2 py-1 text-[11px] font-bold text-[#171a21] hover:bg-[#66c0f4]/90"
                                        >
                                          <QrCode className="h-3 w-3" />
                                          <span>QR Pix</span>
                                        </button>
                                      )}

                                      {canManagePayments && (
                                        <button
                                          type="button"
                                          onClick={() =>
                                            handleTogglePaymentStatus(split, p)
                                          }
                                          className={`inline-flex items-center gap-1 rounded-lg px-2 py-1 text-[11px] font-bold transition ${
                                            isPaid
                                              ? 'border border-slate-700 text-slate-400 hover:text-white'
                                              : 'bg-[#a4d007] text-[#171a21] hover:bg-[#a4d007]/90'
                                          }`}
                                          title={
                                            isPaid
                                              ? 'Desfazer baixa (voltar para PENDENTE)'
                                              : 'Confirmar recebimento do Pix'
                                          }
                                        >
                                          {isPaid ? (
                                            <RotateCcw className="h-3 w-3" />
                                          ) : (
                                            <>
                                              <Check className="h-3 w-3" />
                                              <span>Baixa</span>
                                            </>
                                          )}
                                        </button>
                                      )}
                                    </>
                                  )}
                                </div>
                              </div>
                            );
                          })}
                        </div>

                        {(split.voteSummary?.commentCount ?? 0) > 0 && (
                          <div className="mt-3 flex justify-end">
                            <button
                              type="button"
                              onClick={() => setCommentsSplitId(split.id)}
                              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-700 bg-[#171a21] px-2.5 py-1 text-[11px] font-bold text-slate-300 transition hover:border-[#66c0f4] hover:text-[#66c0f4]"
                            >
                              <MessageCircle className="h-3.5 w-3.5" />
                              <span>Ver comentários ({split.voteSummary.commentCount})</span>
                            </button>
                          </div>
                        )}

                        {split.asaasManaged && split.payoutStatus !== 'NOT_APPLICABLE' && (
                          <div className="mt-3 rounded-lg border border-slate-800 bg-[#171a21] px-3 py-2 text-[11px]">
                            {split.payoutStatus === 'PENDING' && (
                              <span className="text-slate-300">
                                ⚡ Repasse consolidado de{' '}
                                <strong className="text-white">
                                  {formatCurrency(split.payoutAmount)}
                                </strong>{' '}
                                será enviado automaticamente para{' '}
                                <strong>{split.buyer?.personaName}</strong> quando todos pagarem.
                              </span>
                            )}
                            {split.payoutStatus === 'COMPLETED' && (
                              <span className="font-semibold text-[#a4d007]">
                                ✓ Repasse consolidado de {formatCurrency(split.payoutAmount)} enviado para{' '}
                                {split.buyer?.personaName}.
                              </span>
                            )}
                            {split.payoutStatus === 'FAILED' && (
                              <div className="flex flex-wrap items-center justify-between gap-2 text-red-400">
                                <span>
                                  Falha no repasse: {split.payoutErrorMessage || 'erro no Asaas'}
                                </span>
                                <button
                                  type="button"
                                  onClick={() => handleRetryPayout(split.id)}
                                  className="rounded bg-red-500/20 px-2 py-1 text-[10px] font-bold text-red-300 hover:bg-red-500/30"
                                >
                                  Reenviar repasse
                                </button>
                              </div>
                            )}
                          </div>
                        )}
                      </div>
                    </>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}

      {/* Modais */}
      <SuggestGameModal
        open={suggestModalOpen && !hasPendingPayment}
        onClose={() => setSuggestModalOpen(false)}
        onCreated={loadSplits}
      />

      <CloseSplitModal
        split={splitToClose}
        onClose={() => setSplitToClose(null)}
        onClosed={() => {
          setActiveTab('AWAITING_PAYMENT');
          void loadSplits();
        }}
        onOpenPixConfig={onOpenPixConfig}
      />

      <PixPaymentModal
        split={pixModalData?.split || null}
        participant={pixModalData?.participant || null}
        onClose={() => setPixModalData(null)}
        allowSync
        onSplitUpdated={(updated) => {
          handleSplitUpdated(updated);
          setPixModalData((prev) => {
            if (!prev) return null;
            const nextPart = updated.participants.find((p) => p.id === prev.participant.id);
            return nextPart ? { split: updated, participant: nextPart } : null;
          });
        }}
      />

      <SuggestionCommentsModal
        split={commentsSplit}
        onClose={() => setCommentsSplitId(null)}
        onSplitUpdated={handleSplitUpdated}
        onSplitCancelled={handleSplitCancelledNotice}
      />

      <FamilyAvatarModal
        open={familyAvatarModalOpen}
        currentAvatarUrl={member?.familyAvatarUrl ?? null}
        familyName={member?.familyName || 'Família Steam'}
        onClose={() => setFamilyAvatarModalOpen(false)}
        onSaved={refreshMe}
      />

      {/* Animacao flutuante de Pagamento Confirmado ao dar Baixa */}
      {confirmedBanner && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4 backdrop-blur-sm">
          <div className="relative flex w-full max-w-sm flex-col items-center overflow-hidden rounded-2xl border border-[#a4d007]/50 bg-gradient-to-b from-[#1b2838] to-[#1e2d1b] p-6 text-center shadow-2xl">
            <Sparkles className="absolute top-4 left-6 h-5 w-5 animate-bounce text-[#a4d007]/80" />
            <Sparkles className="absolute top-5 right-6 h-4 w-4 animate-ping text-[#66c0f4]/70" />
            <div className="relative mb-4 flex items-center justify-center">
              <span className="absolute h-20 w-20 animate-ping rounded-full bg-[#a4d007]/25" />
              <div className="relative flex h-14 w-14 items-center justify-center rounded-full bg-[#a4d007] text-[#171a21] shadow-lg shadow-[#a4d007]/40">
                <Check className="h-8 w-8 stroke-[3]" />
              </div>
            </div>
            <span className="rounded-full bg-[#a4d007]/20 px-3 py-0.5 text-[10px] font-extrabold uppercase tracking-wider text-[#a4d007]">
              ✨ Pagamento Confirmado!
            </span>
            <h3 className="mt-2 text-lg font-extrabold text-white">
              Baixa de {confirmedBanner.personaName} realizada!
            </h3>
            <p className="mt-1 text-xs text-slate-300">
              Cota de <strong className="text-[#a4d007]">{formatCurrency(confirmedBanner.amount)}</strong> em{' '}
              <strong>{confirmedBanner.gameTitle}</strong> marcada como PAGO.
            </p>
            <button
              type="button"
              onClick={() => setConfirmedBanner(null)}
              className="mt-4 w-full rounded-xl bg-[#a4d007] py-2 text-xs font-extrabold text-[#171a21] hover:bg-[#a4d007]/90"
            >
              Fechar
            </button>
          </div>
        </div>
      )}
    </div>
  );
};
