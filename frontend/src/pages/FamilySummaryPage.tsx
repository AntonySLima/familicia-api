import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Wallet,
  QrCode,
  CheckCircle2,
  TrendingDown,
  Sparkles,
  ShoppingCart,
  Share2,
  Check,
  Trash2,
  RotateCcw,
  Gamepad2,
  BarChart3,
} from 'lucide-react';
import { splitApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type { ParticipantResponse, SplitResponse } from '../types/api';
import { extractErrorMessage, formatCurrency } from '../utils/format';

export const FamilySummaryPage: React.FC = () => {
  const { member, allMembers } = useAuth();
  const [splits, setSplits] = useState<SplitResponse[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [selectedMemberFilter, setSelectedMemberFilter] = useState<string>('ALL');
  const [actionError, setActionError] = useState<string | null>(null);
  const [copiedTokenId, setCopiedTokenId] = useState<string | null>(null);

  const loadSplits = useCallback(async () => {
    setLoading(true);
    try {
      const data = await splitApi.listSplits();
      setSplits(data);
    } catch (err) {
      setActionError(extractErrorMessage(err, 'Erro ao carregar dados do resumo'));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadSplits();
  }, [loadSplits, member?.id]);

  // Calculos das Metricas da Familia e Saldos Pessoais
  const stats = useMemo(() => {
    let toReceive = 0;
    let toReceiveCount = 0;
    let iOwe = 0;
    let iOweCount = 0;

    let familyTotalSpent = 0;
    let familyGamesPurchasedCount = 0;
    let familyTotalSaved = 0;

    let myTotalInvested = 0;
    let myTotalSaved = 0;
    let myGamesCount = 0;

    for (const s of splits) {
      if (s.status === 'AWAITING_PAYMENT') {
        if (member && s.buyer?.id === member.id) {
          for (const p of s.participants) {
            if (p.member.id !== member.id && p.status === 'PENDING') {
              toReceive += p.amountOwed;
              toReceiveCount++;
            }
          }
        } else if (member) {
          for (const p of s.participants) {
            if (p.member.id === member.id && p.status === 'PENDING') {
              iOwe += p.amountOwed;
              iOweCount++;
            }
          }
        }
      }

      // Considera jogos ja comprados/fechados (AWAITING_PAYMENT + COMPLETED) para estatisticas de gasto e economia
      if (s.status === 'AWAITING_PAYMENT' || s.status === 'COMPLETED') {
        const count = s.participants.length;
        familyTotalSpent += s.totalAmount;
        familyGamesPurchasedCount++;

        if (count > 1) {
          // Se cada participante tivesse comprado o jogo sozinho pelo preco cheio,
          // o grupo teria gasto (count * totalAmount). Comprando juntos na Familia Steam,
          // economizaram (count - 1) * totalAmount!
          familyTotalSaved += (count - 1) * s.totalAmount;
        }

        if (member) {
          const myParticipation = s.participants.find((p) => p.member.id === member.id);
          if (myParticipation) {
            myTotalInvested += myParticipation.amountOwed;
            myTotalSaved += Math.max(0, s.totalAmount - myParticipation.amountOwed);
            myGamesCount++;
          }
        }
      }
    }

    return {
      toReceive: Math.round(toReceive * 100) / 100,
      toReceiveCount,
      iOwe: Math.round(iOwe * 100) / 100,
      iOweCount,
      familyTotalSpent: Math.round(familyTotalSpent * 100) / 100,
      familyGamesPurchasedCount,
      familyTotalSaved: Math.round(familyTotalSaved * 100) / 100,
      myTotalInvested: Math.round(myTotalInvested * 100) / 100,
      myTotalSaved: Math.round(myTotalSaved * 100) / 100,
      myGamesCount,
    };
  }, [splits, member]);

  const completedSplits = useMemo(() => {
    return splits.filter((s) => {
      if (s.status !== 'COMPLETED') return false;
      if (selectedMemberFilter !== 'ALL') {
        return s.participants.some((p) => p.member.id === selectedMemberFilter);
      }
      return true;
    });
  }, [splits, selectedMemberFilter]);

  const handleTogglePaymentStatus = async (
    split: SplitResponse,
    participant: ParticipantResponse
  ) => {
    setActionError(null);
    const nextStatus = participant.status === 'PAID' ? 'PENDING' : 'PAID';
    try {
      await splitApi.updateParticipantStatus(split.id, participant.id, nextStatus);
      await loadSplits();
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

  const handleCopyPublicLink = async (split: SplitResponse) => {
    const url = `${window.location.origin}/cobranca/${split.shareToken}`;
    await navigator.clipboard.writeText(url);
    setCopiedTokenId(split.id);
    setTimeout(() => setCopiedTokenId(null), 2000);
  };

  const activeMembers = allMembers.filter((m) => m.active);

  return (
    <div className="mx-auto max-w-7xl px-4 py-6">
      {/* Cabecalho */}
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="flex items-center gap-2.5 text-xl font-extrabold text-white">
            <BarChart3 className="h-6 w-6 text-[#66c0f4]" />
            <span>Resumo da Família & Histórico</span>
          </h1>
          <p className="mt-1 text-xs text-slate-400">
            Acompanhe quanto a sua Família Steam já economizou comprando junto, seus saldos pessoais e a biblioteca de jogos concluídos.
          </p>
        </div>
      </div>

      {/* BLOCO 1: Destaque de Economia da Familia e Economia Individual */}
      <div className="mb-6 grid grid-cols-1 gap-4 md:grid-cols-2">
        <div className="relative overflow-hidden rounded-2xl border border-[#a4d007]/40 bg-gradient-to-br from-[#1b2838] via-[#233520] to-[#1b2838] p-5 shadow-xl">
          <div className="flex items-center justify-between">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#a4d007]/20 px-3 py-0.5 text-[11px] font-extrabold uppercase tracking-wider text-[#a4d007]">
              <Sparkles className="h-3.5 w-3.5" />
              Economia Total da Família
            </span>
            <TrendingDown className="h-5 w-5 text-[#a4d007]" />
          </div>
          <p className="mt-3 text-3xl font-black text-[#a4d007]">
            {formatCurrency(stats.familyTotalSaved)}
          </p>
          <p className="mt-1 text-xs text-slate-300">
            Valor total que os integrantes deixaram de gastar comprando juntos em{' '}
            <strong>{stats.familyGamesPurchasedCount}</strong>{' '}
            {stats.familyGamesPurchasedCount === 1 ? 'jogo rateado' : 'jogos rateados'} em vez de comprarem cópias individuais.
          </p>
        </div>

        <div className="relative overflow-hidden rounded-2xl border border-[#66c0f4]/40 bg-gradient-to-br from-[#1b2838] via-[#2a475e]/60 to-[#1b2838] p-5 shadow-xl">
          <div className="flex items-center justify-between">
            <span className="inline-flex items-center gap-1.5 rounded-full bg-[#66c0f4]/20 px-3 py-0.5 text-[11px] font-extrabold uppercase tracking-wider text-[#66c0f4]">
              <TrendingDown className="h-3.5 w-3.5" />
              Minha Economia Individual
            </span>
            <Gamepad2 className="h-5 w-5 text-[#66c0f4]" />
          </div>
          <p className="mt-3 text-3xl font-black text-[#66c0f4]">
            {formatCurrency(stats.myTotalSaved)}
          </p>
          <p className="mt-1 text-xs text-slate-300">
            Você participou de <strong>{stats.myGamesCount}</strong>{' '}
            {stats.myGamesCount === 1 ? 'compra' : 'compras'} (investindo{' '}
            <strong className="text-white">{formatCurrency(stats.myTotalInvested)}</strong> no total) e economizou esse valor em relação ao preço cheio dos jogos!
          </p>
        </div>
      </div>

      {/* BLOCO 2: Meus Saldos Pessoais + Total Gasto pela Familia */}
      <div className="mb-8 grid grid-cols-1 gap-4 sm:grid-cols-3">
        <div className="rounded-xl border border-slate-800 bg-[#1b2838] p-4 shadow-lg">
          <div className="flex items-center justify-between">
            <span className="text-xs font-bold uppercase tracking-wider text-slate-400">
              A Receber (Meus Rateios)
            </span>
            <Wallet className="h-4 w-4 text-[#a4d007]" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-[#a4d007]">
            {formatCurrency(stats.toReceive)}
          </p>
          <p className="mt-0.5 text-xs text-slate-400">
            {stats.toReceiveCount}{' '}
            {stats.toReceiveCount === 1 ? 'cota pendente' : 'cotas pendentes'}
          </p>
        </div>

        <div className="rounded-xl border border-slate-800 bg-[#1b2838] p-4 shadow-lg">
          <div className="flex items-center justify-between">
            <span className="text-xs font-bold uppercase tracking-wider text-slate-400">
              O Que Eu Devo (Pix)
            </span>
            <QrCode className="h-4 w-4 text-amber-400" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-amber-400">
            {formatCurrency(stats.iOwe)}
          </p>
          <div className="mt-0.5 flex items-center justify-between text-xs text-slate-400">
            <span>
              {stats.iOweCount}{' '}
              {stats.iOweCount === 1 ? 'pagamento pendente' : 'pagamentos pendentes'}
            </span>
            {stats.iOweCount > 0 && (
              <Link
                to="/?tab=AWAITING_PAYMENT"
                className="font-bold text-[#66c0f4] hover:underline"
              >
                Pagar agora →
              </Link>
            )}
          </div>
        </div>

        <div className="rounded-xl border border-slate-800 bg-[#1b2838] p-4 shadow-lg">
          <div className="flex items-center justify-between">
            <span className="text-xs font-bold uppercase tracking-wider text-slate-400">
              Total Gasto pela Família
            </span>
            <ShoppingCart className="h-4 w-4 text-[#66c0f4]" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-white">
            {formatCurrency(stats.familyTotalSpent)}
          </p>
          <p className="mt-0.5 text-xs text-slate-400">
            Soma de {stats.familyGamesPurchasedCount}{' '}
            {stats.familyGamesPurchasedCount === 1 ? 'jogo adquirido' : 'jogos adquiridos'} pela família
          </p>
        </div>
      </div>

      {/* BLOCO 3: Biblioteca / Historico de Jogos Concluidos */}
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3 border-b border-slate-800 pb-3">
        <div className="flex items-center gap-2">
          <CheckCircle2 className="h-5 w-5 text-[#a4d007]" />
          <h2 className="text-base font-extrabold text-white">
            Biblioteca de Jogos Concluídos ({completedSplits.length})
          </h2>
        </div>

        {/* Filtro por Membro */}
        <div className="flex flex-wrap items-center gap-1.5">
          <span className="mr-1 text-xs font-semibold uppercase tracking-wider text-slate-400">
            Membro:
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
          {activeMembers.map((m) => (
            <button
              key={m.id}
              type="button"
              onClick={() => setSelectedMemberFilter(m.id)}
              className={`flex items-center gap-1 rounded-full px-3 py-1 text-xs font-semibold transition ${
                selectedMemberFilter === m.id
                  ? 'bg-[#66c0f4] text-[#171a21]'
                  : 'border border-slate-700 bg-[#1b2838] text-slate-300 hover:border-slate-500'
              }`}
            >
              <span>{m.personaName}</span>
            </button>
          ))}
        </div>
      </div>

      {actionError && (
        <div className="mb-4 rounded-xl border border-red-500/40 bg-red-500/10 px-4 py-3 text-xs text-red-300">
          {actionError}
        </div>
      )}

      {loading ? (
        <div className="py-12 text-center text-sm text-slate-400">
          Carregando histórico da família...
        </div>
      ) : completedSplits.length === 0 ? (
        <div className="rounded-2xl border border-dashed border-slate-800 bg-[#1b2838]/40 py-12 text-center">
          <p className="text-sm font-semibold text-slate-300">
            Nenhum rateio concluído encontrado para este filtro.
          </p>
          <p className="mt-1 text-xs text-slate-400">
            Assim que todas as cotas de um jogo forem pagas, ele aparecerá aqui no histórico da família.
          </p>
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-5 md:grid-cols-2">
          {completedSplits.map((split) => {
            const participantCount = split.participants.length;
            const canManagePayments = split.createdBy.id === member?.id;
            const canDelete =
              member?.role === 'ADMIN' ||
              split.createdBy.id === member?.id ||
              split.buyer?.id === member?.id;

            return (
              <div
                key={split.id}
                className="flex flex-col overflow-hidden rounded-2xl border border-slate-800 bg-[#1b2838] shadow-xl"
              >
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
                    <button
                      type="button"
                      onClick={() => handleCopyPublicLink(split)}
                      className="flex items-center gap-1 rounded-lg bg-[#171a21]/90 px-2.5 py-1.5 text-[11px] font-bold text-[#66c0f4] backdrop-blur transition hover:bg-[#2a475e]"
                      title="Copiar link público do rateio"
                    >
                      {copiedTokenId === split.id ? (
                        <>
                          <Check className="h-3.5 w-3.5 text-[#a4d007]" />
                          <span className="text-[#a4d007]">Link Copiado!</span>
                        </>
                      ) : (
                        <>
                          <Share2 className="h-3.5 w-3.5" />
                          <span>Recibo</span>
                        </>
                      )}
                    </button>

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
                    <span className="rounded-lg bg-[#171a21]/90 px-2.5 py-1 text-xs font-extrabold text-[#a4d007]">
                      Total: {formatCurrency(split.totalAmount)}
                    </span>
                  </div>
                </div>

                <div className="flex flex-1 flex-col justify-between p-4">
                  <div className="mb-3 flex items-center justify-between text-xs text-slate-300">
                    <span className="inline-flex items-center gap-1 font-bold text-[#a4d007]">
                      <CheckCircle2 className="h-3.5 w-3.5" />
                      100% Quitado ({participantCount}/{participantCount} pagos)
                    </span>
                    {split.purchaseDate && (
                      <span className="text-[11px] text-slate-400">
                        Compra: {new Date(split.purchaseDate).toLocaleDateString('pt-BR')}
                      </span>
                    )}
                  </div>

                  <div className="space-y-2">
                    {split.participants.map((p) => {
                      const isBuyer = split.buyer?.id === p.member.id;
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
                                <span className="rounded bg-[#a4d007]/15 px-2 py-0.5 text-[10px] font-bold text-[#a4d007]">
                                  PAGO
                                </span>
                                {canManagePayments && (
                                  <button
                                    type="button"
                                    onClick={() => handleTogglePaymentStatus(split, p)}
                                    className="inline-flex items-center gap-1 rounded-lg border border-slate-700 px-2 py-1 text-[11px] font-bold text-slate-400 hover:text-white"
                                    title="Desfazer baixa (voltar para PENDENTE)"
                                  >
                                    <RotateCcw className="h-3 w-3" />
                                  </button>
                                )}
                              </>
                            )}
                          </div>
                        </div>
                      );
                    })}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
};
