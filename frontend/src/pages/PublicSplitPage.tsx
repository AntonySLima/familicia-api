import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { Gamepad2, QrCode, ShoppingCart, CheckCircle2 } from 'lucide-react';
import { splitApi } from '../api/client';
import { ThemeToggleButton } from '../context/ThemeContext';
import type { PublicParticipantResponse, PublicSplitResponse } from '../types/api';
import { extractErrorMessage, formatCurrency } from '../utils/format';
import { PixPaymentModal } from '../components/PixPaymentModal';

export const PublicSplitPage: React.FC = () => {
  const { shareToken } = useParams<{ shareToken: string }>();
  const [split, setSplit] = useState<PublicSplitResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [selectedParticipant, setSelectedParticipant] = useState<PublicParticipantResponse | null>(null);

  useEffect(() => {
    if (!shareToken) return;
    setLoading(true);
    splitApi
      .getPublicSplit(shareToken)
      .then((data) => {
        setSplit(data);
      })
      .catch((err) => {
        setError(extractErrorMessage(err, 'Rateio não encontrado'));
      })
      .finally(() => {
        setLoading(false);
      });
  }, [shareToken]);

  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[#171a21] text-sm text-slate-400">
        Carregando dados do rateio...
      </div>
    );
  }

  if (error || !split) {
    return (
      <div className="flex min-h-screen flex-col items-center justify-center bg-[#171a21] p-4 text-center">
        <p className="text-base font-bold text-red-400">{error || 'Link inválido'}</p>
      </div>
    );
  }

  const paidCount = split.participants.filter((p) => p.status === 'PAID').length;

  return (
    <div className="min-h-screen bg-[#171a21] px-4 py-8">
      <div className="mx-auto max-w-lg">
        {/* Cabecalho */}
        <div className="mb-5 flex items-center justify-between gap-2 text-sm font-extrabold tracking-wider text-[#66c0f4]">
          <div className="flex items-center gap-2">
            <Gamepad2 className="h-5 w-5" />
            <span>FAMILICIA — COBRANÇA DA FAMÍLIA STEAM</span>
          </div>
          <ThemeToggleButton />
        </div>

        <div className="overflow-hidden rounded-2xl border border-slate-800 bg-[#1b2838] shadow-2xl">
          {split.gameCoverUrl && (
            <img
              src={split.gameCoverUrl}
              alt={split.gameTitle}
              className="h-44 w-full object-cover"
            />
          )}

          <div className="p-6">
            <div className="flex items-start justify-between gap-3">
              <div>
                <h1 className="text-xl font-extrabold text-white">{split.gameTitle}</h1>
                <p className="mt-0.5 text-xs text-slate-400">
                  Valor Total: <strong className="text-white">{formatCurrency(split.totalAmount)}</strong> •{' '}
                  {paidCount}/{split.participants.length} pagos
                </p>
              </div>
            </div>

            <p className="mt-5 mb-3 text-xs font-semibold uppercase tracking-wider text-slate-400">
              Clique no seu nome para abrir o QR Code Pix:
            </p>

            <div className="space-y-2.5">
              {split.participants.map((p) => {
                const isBuyer = split.buyer?.id === p.member.id;
                const isPaid = p.status === 'PAID';

                return (
                  <div
                    key={p.id}
                    className="flex items-center justify-between rounded-xl border border-slate-800 bg-[#171a21] p-3.5"
                  >
                    <div className="flex items-center gap-2.5">
                      <span className="text-sm font-bold text-white">{p.member.personaName}</span>
                      {isBuyer && (
                        <span className="inline-flex items-center gap-1 rounded bg-[#66c0f4]/15 px-2 py-0.5 text-[11px] font-bold text-[#66c0f4]">
                          <ShoppingCart className="h-3 w-3" />
                          Comprador
                        </span>
                      )}
                    </div>

                    <div className="flex items-center gap-3">
                      <span className="text-sm font-extrabold text-slate-200">
                        {formatCurrency(p.amountOwed)}
                      </span>

                      {!isBuyer && (
                        <>
                          {isPaid ? (
                            <span className="inline-flex items-center gap-1 rounded-lg bg-[#a4d007]/15 px-2.5 py-1 text-xs font-bold text-[#a4d007]">
                              <CheckCircle2 className="h-3.5 w-3.5" />
                              PAGO
                            </span>
                          ) : (
                            <button
                              type="button"
                              onClick={() => setSelectedParticipant(p)}
                              className="inline-flex items-center gap-1.5 rounded-xl bg-[#66c0f4] px-3 py-1.5 text-xs font-extrabold text-[#171a21] shadow transition hover:bg-[#66c0f4]/90"
                            >
                              <QrCode className="h-4 w-4" />
                              <span>Pagar Pix</span>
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
      </div>

      <PixPaymentModal
        split={split}
        participant={selectedParticipant}
        onClose={() => setSelectedParticipant(null)}
      />
    </div>
  );
};
