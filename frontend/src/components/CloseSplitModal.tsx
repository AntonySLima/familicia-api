import React, { useEffect, useState } from 'react';
import { X, Lock, ShoppingCart, AlertTriangle, Zap, Clock } from 'lucide-react';
import { splitApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type { PaymentConfigResponse, SplitResponse } from '../types/api';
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
  const [paymentDeadlineMinutes, setPaymentDeadlineMinutes] = useState<number>(60);
  const [paymentConfig, setPaymentConfig] = useState<PaymentConfigResponse | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (split && member) {
      setBuyerId(member.id);
      setFinalTotalAmount(split.totalAmount.toFixed(2));
      setPaymentDeadlineMinutes(split.paymentDeadlineMinutes || 60);
      setError(null);
      splitApi.getPaymentConfig().then(setPaymentConfig).catch(() => setPaymentConfig(null));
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

  const payersCount = Math.max(0, count - 1);
  const asaasActive = Boolean(paymentConfig?.asaasEnabled && payersCount > 0);
  const estimatedTotalFees = asaasActive
    ? Math.round(
        (payersCount * (paymentConfig?.pixInFee ?? 0) + (paymentConfig?.pixOutFee ?? 0)) * 100
      ) / 100
    : 0;
  const baseFeeShare = count > 0 ? Math.round((estimatedTotalFees / count) * 100) / 100 : 0;
  const feeRemainder = Math.round((estimatedTotalFees - baseFeeShare * count) * 100) / 100;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await splitApi.closeSplit(split.id, {
        buyerId,
        finalTotalAmount: parsedTotal,
        paymentDeadlineMinutes: Math.min(10080, Math.max(5, paymentDeadlineMinutes || 60)),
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

          <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-slate-800 bg-[#171a21] px-3 py-2">
            <span className="flex items-center gap-1.5 text-xs font-semibold text-slate-300">
              <Clock className="h-3.5 w-3.5 text-[#66c0f4]" />
              <span>Prazo para pagamento</span>
            </span>
            <div className="flex items-center gap-1.5">
              {[30, 60, 120].map((preset) => (
                <button
                  key={preset}
                  type="button"
                  onClick={() => setPaymentDeadlineMinutes(preset)}
                  className={`rounded-full px-2 py-0.5 text-[10px] font-bold transition ${
                    paymentDeadlineMinutes === preset
                      ? 'bg-[#66c0f4] text-[#171a21]'
                      : 'border border-slate-700 bg-[#1b2838] text-slate-300'
                  }`}
                >
                  {preset === 60 ? '1h' : preset === 120 ? '2h' : `${preset}m`}
                </button>
              ))}
              <input
                type="number"
                min={5}
                max={10080}
                value={paymentDeadlineMinutes}
                onChange={(e) => setPaymentDeadlineMinutes(Number(e.target.value) || 60)}
                className="w-16 rounded border border-slate-700 bg-[#1b2838] px-2 py-0.5 text-right text-xs font-bold text-white focus:border-[#66c0f4] focus:outline-none"
              />
              <span className="text-[10px] text-slate-400">min</span>
            </div>
          </div>

          {/* Preview das cotas sinalizando apenas o comprador */}
          <div className="rounded-lg border border-slate-800 bg-[#171a21] p-3">
            <p className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-400">
              Resumo da Divisão ({count} participantes)
            </p>
            <div className="space-y-1.5">
              {split.participants.map((p, idx) => {
                const gameShare = idx === adjustmentIndex ? baseShare + remainder : baseShare;
                const feeShare = idx === adjustmentIndex ? baseFeeShare + feeRemainder : baseFeeShare;
                const totalShare = gameShare + feeShare;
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
                    <div className="text-right">
                      <span className="font-bold text-white">{formatCurrency(totalShare)}</span>
                      {feeShare > 0 && (
                        <span className="ml-1 text-[10px] text-slate-400">
                          (+{formatCurrency(feeShare)} taxa)
                        </span>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          {asaasActive && (
            <div className="flex items-start gap-2 rounded-lg border border-[#a4d007]/40 bg-[#a4d007]/10 p-3 text-[11px] text-slate-200">
              <Zap className="mt-0.5 h-4 w-4 shrink-0 text-[#a4d007]" />
              <span>
                <strong>Validação automática Asaas ativa:</strong> as cotas serão confirmadas na hora via Pix. A taxa estimada de{' '}
                <strong>{formatCurrency(estimatedTotalFees)}</strong> é diluída igualmente entre todos, e o valor líquido é repassado para{' '}
                <strong>{selectedBuyer?.personaName}</strong> quando todos pagarem.
              </span>
            </div>
          )}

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
