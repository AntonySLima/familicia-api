import React, { useEffect, useState } from 'react';
import { X, Lock, ShoppingCart, AlertTriangle } from 'lucide-react';
import { splitApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type { SplitResponse } from '../types/api';
import { extractErrorMessage, formatCurrency } from '../utils/format';

interface CloseSplitModalProps {
  split: SplitResponse | null;
  onClose: () => void;
  onClosed: () => void;
  onOpenPixConfig: () => void;
}

export const CloseSplitModal: React.FC<CloseSplitModalProps> = ({
  split,
  onClose,
  onClosed,
  onOpenPixConfig,
}) => {
  const { member, allMembers } = useAuth();
  const [buyerId, setBuyerId] = useState<string>('');
  const [finalTotalAmount, setFinalTotalAmount] = useState<string>('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (split && member) {
      setBuyerId(member.id);
      setFinalTotalAmount(split.totalAmount.toFixed(2));
      setError(null);
    }
  }, [split, member]);

  if (!split) return null;

  const activeMembers = allMembers.filter((m) => m.active);
  const selectedBuyer = activeMembers.find((m) => m.id === buyerId);
  const parsedTotal = parseFloat(finalTotalAmount.replace(',', '.')) || split.totalAmount;

  // Calcula preview das cotas com a mesma regra do back-end (HALF_UP + ajuste de centavos no comprador)
  const count = split.participants.length;
  const baseShare = Math.round((parsedTotal / count) * 100) / 100;
  const remainder = Math.round((parsedTotal - baseShare * count) * 100) / 100;

  let adjustmentIndex = 0;
  split.participants.forEach((p, idx) => {
    if (p.member.id === buyerId) {
      adjustmentIndex = idx;
    }
  });

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await splitApi.closeSplit(split.id, {
        buyerId,
        finalTotalAmount: parsedTotal,
      });
      onClosed();
      onClose();
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao fechar rateio e gerar Pix'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
      <div className="w-full max-w-md rounded-xl border border-slate-700 bg-[#1b2838] p-6 shadow-2xl">
        <div className="mb-4 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-[#5c7e10] text-white">
              <Lock className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">Fechar Rateio & Gerar Pix</h2>
              <p className="text-xs text-slate-400">{split.gameTitle}</p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-800 hover:text-white"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-300">
              Quem vai comprar o jogo (Recebedor do Pix)?
            </label>
            <select
              value={buyerId}
              onChange={(e) => setBuyerId(e.target.value)}
              className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-sm text-white focus:border-[#66c0f4] focus:outline-none"
            >
              {activeMembers.map((m) => (
                <option key={m.id} value={m.id}>
                  {m.personaName} {m.pixConfigured ? '✅ (Pix cadastrado)' : '⚠️ (Sem Chave Pix)'}
                </option>
              ))}
            </select>
          </div>

          {selectedBuyer && !selectedBuyer.pixConfigured && (
            <div className="flex items-start gap-2.5 rounded-lg border border-amber-500/40 bg-amber-500/10 p-3 text-xs text-amber-200">
              <AlertTriangle className="h-4 w-4 shrink-0 text-amber-400 mt-0.5" />
              <div className="flex-1">
                <p className="font-semibold">
                  {selectedBuyer.personaName} ainda não cadastrou uma chave Pix.
                </p>
                {selectedBuyer.id === member?.id && (
                  <button
                    type="button"
                    onClick={() => {
                      onClose();
                      onOpenPixConfig();
                    }}
                    className="mt-1.5 inline-block rounded bg-amber-400 px-2.5 py-1 text-[11px] font-bold text-slate-900 hover:bg-amber-300"
                  >
                    Cadastrar Minha Chave Pix Agora
                  </button>
                )}
              </div>
            </div>
          )}

          <div>
            <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-300">
              Valor Final Pago na Compra (R$)
            </label>
            <input
              type="number"
              step="0.01"
              min="0.01"
              required
              value={finalTotalAmount}
              onChange={(e) => setFinalTotalAmount(e.target.value)}
              className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-sm font-bold text-[#a4d007] focus:border-[#66c0f4] focus:outline-none"
            />
          </div>

          {/* Preview das cotas sinalizando apenas o comprador */}
          <div className="rounded-lg border border-slate-800 bg-[#171a21] p-3">
            <p className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-400">
              Resumo da Divisão ({count} participantes)
            </p>
            <div className="space-y-1.5">
              {split.participants.map((p, idx) => {
                const share = idx === adjustmentIndex ? baseShare + remainder : baseShare;
                const isBuyer = p.member.id === buyerId;
                return (
                  <div key={p.id} className="flex items-center justify-between text-xs">
                    <div className="flex items-center gap-2">
                      <span className="font-medium text-slate-200">{p.member.personaName}</span>
                      {isBuyer && (
                        <span className="inline-flex items-center gap-1 rounded bg-[#66c0f4]/15 px-1.5 py-0.5 text-[10px] font-bold text-[#66c0f4]">
                          <ShoppingCart className="h-2.5 w-2.5" />
                          Comprador
                        </span>
                      )}
                    </div>
                    <span className="font-bold text-white">{formatCurrency(share)}</span>
                  </div>
                );
              })}
            </div>
          </div>

          {error && (
            <div className="rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-300">
              {error}
            </div>
          )}

          <div className="flex justify-end gap-2 pt-2">
            <button
              type="button"
              onClick={onClose}
              className="rounded-lg border border-slate-700 px-4 py-2 text-xs font-semibold text-slate-300 hover:bg-slate-800"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={submitting || !selectedBuyer?.pixConfigured}
              className="rounded-lg bg-[#a4d007] px-4 py-2 text-xs font-bold text-[#171a21] transition hover:bg-[#a4d007]/90 disabled:opacity-50"
            >
              {submitting ? 'Gerando Pix...' : 'Confirmar & Gerar Códigos Pix'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
