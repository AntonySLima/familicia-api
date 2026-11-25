import React, { useEffect, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { X, Copy, Check, QrCode, ShoppingCart, Zap, RefreshCw, CheckCircle2, Clock } from 'lucide-react';
import { splitApi } from '../api/client';
import type {
  ParticipantResponse,
  PublicParticipantResponse,
  PublicSplitResponse,
  SplitResponse,
} from '../types/api';
import { formatCountdown, formatCurrency } from '../utils/format';

interface PixPaymentModalProps {
  split: SplitResponse | PublicSplitResponse | null;
  participant: ParticipantResponse | PublicParticipantResponse | null;
  onClose: () => void;
  onSplitUpdated?: (updatedSplit: SplitResponse) => void;
  allowSync?: boolean;
}

export const PixPaymentModal: React.FC<PixPaymentModalProps> = ({
  split,
  participant,
  onClose,
  onSplitUpdated,
  allowSync = false,
}) => {
  const [copied, setCopied] = useState(false);
  const [checking, setChecking] = useState(false);
  const [paidConfirmed, setPaidConfirmed] = useState(false);
  const [nowMs, setNowMs] = useState(() => Date.now());

  const isAsaasPending = Boolean(
    split?.asaasManaged &&
      participant &&
      'asaasQrCodeId' in participant &&
      participant.asaasQrCodeId &&
      participant.status === 'PENDING'
  );

  useEffect(() => {
    setPaidConfirmed(participant?.status === 'PAID');
  }, [participant?.id, participant?.status]);

  useEffect(() => {
    if (!split?.paymentDeadlineAt || paidConfirmed) return;
    setNowMs(Date.now());
    const timer = setInterval(() => setNowMs(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [split?.paymentDeadlineAt, paidConfirmed]);

  useEffect(() => {
    if (!split || !participant || !allowSync || !isAsaasPending) {
      return;
    }

    const timer = setInterval(async () => {
      try {
        const updated = await splitApi.syncParticipantPayment(split.id, participant.id);
        const updatedPart = updated.participants.find((p) => p.id === participant.id);
        if (updatedPart?.status === 'PAID') {
          setPaidConfirmed(true);
          onSplitUpdated?.(updated);
        }
      } catch {
        // ignora erro silencioso de polling
      }
    }, 5000);

    return () => clearInterval(timer);
  }, [split?.id, participant?.id, allowSync, isAsaasPending, onSplitUpdated]);

  if (!split || !participant || !participant.pixPayload) return null;

  const handleCopy = async () => {
    if (!participant.pixPayload) return;
    await navigator.clipboard.writeText(participant.pixPayload);
    setCopied(true);
    setTimeout(() => setCopied(false), 2500);
  };

  const handleCheckNow = async () => {
    if (!allowSync || checking) return;
    setChecking(true);
    try {
      const updated = await splitApi.syncParticipantPayment(split.id, participant.id);
      onSplitUpdated?.(updated);
      const updatedPart = updated.participants.find((p) => p.id === participant.id);
      if (updatedPart?.status === 'PAID') {
        setPaidConfirmed(true);
      }
    } finally {
      setChecking(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 p-4 backdrop-blur-sm">
      <div className="w-full max-w-md rounded-xl border border-slate-700 bg-[#1b2838] p-6 shadow-2xl">
        <div className="mb-4 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-[#2a475e] text-[#66c0f4]">
              <QrCode className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">Pagamento via Pix</h2>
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

        <div className="flex flex-col items-center rounded-xl border border-slate-800 bg-[#171a21] p-5">
          <div className="mb-3 flex flex-wrap items-center justify-center gap-2 text-xs text-slate-300">
            <span>
              Cota de: <strong className="text-white">{participant.member.personaName}</strong>
            </span>
            {split.buyer && (
              <span className="inline-flex items-center gap-1 rounded bg-[#66c0f4]/15 px-2 py-0.5 text-[11px] font-semibold text-[#66c0f4]">
                <ShoppingCart className="h-3 w-3" />
                Para: {split.buyer.personaName}
              </span>
            )}
          </div>

          <p className="text-2xl font-extrabold text-[#a4d007]">
            {formatCurrency(participant.amountOwed)}
          </p>
          {participant.pixFeeShare !== null && participant.pixFeeShare > 0 && (
            <p className="mb-3 mt-0.5 text-[11px] text-slate-400">
              Inclui {formatCurrency(participant.pixFeeShare)} de taxa Pix diluída
            </p>
          )}
          {!(participant.pixFeeShare !== null && participant.pixFeeShare > 0) && (
            <div className="mb-4" />
          )}

          {paidConfirmed ? (
            <div className="flex flex-col items-center gap-2 rounded-xl border border-[#a4d007]/40 bg-[#a4d007]/10 px-6 py-6 text-center">
              <CheckCircle2 className="h-10 w-10 text-[#a4d007]" />
              <p className="text-sm font-extrabold text-[#a4d007]">Pagamento Confirmado!</p>
              <p className="text-xs text-slate-300">
                Sua cota já foi marcada como PAGA automaticamente.
              </p>
            </div>
          ) : (
            <div className="rounded-xl bg-white p-3.5 shadow-lg">
              <QRCodeSVG value={participant.pixPayload} size={200} level="M" />
            </div>
          )}

          {participant.txId && (
            <p className="mt-2.5 text-[11px] font-mono text-slate-400">
              TxID: {participant.txId}
            </p>
          )}
        </div>

        {split.paymentDeadlineAt && !paidConfirmed && (() => {
          const countdown = formatCountdown(split.paymentDeadlineAt, nowMs);
          return (
            <div
              className={`mt-3 flex items-center justify-between gap-2 rounded-lg border px-3 py-2 text-[11px] ${
                countdown.expired
                  ? 'border-red-500/40 bg-red-500/10 text-red-300'
                  : 'border-amber-500/40 bg-amber-500/10 text-amber-200'
              }`}
            >
              <span className="flex items-center gap-1.5">
                <Clock className="h-3.5 w-3.5 shrink-0" />
                <span>
                  {countdown.expired
                    ? 'Prazo encerrado — o rateio será cancelado com estorno.'
                    : 'Tempo restante para pagar todas as cotas:'}
                </span>
              </span>
              <span className="font-mono text-xs font-extrabold">{countdown.label}</span>
            </div>
          );
        })()}

        {split.asaasManaged && !paidConfirmed && (
          <div className="mt-3 flex items-center justify-between gap-2 rounded-lg border border-[#a4d007]/40 bg-[#a4d007]/10 px-3 py-2 text-[11px] text-slate-200">
            <span className="flex items-center gap-1.5">
              <Zap className="h-3.5 w-3.5 shrink-0 text-[#a4d007]" />
              <span>Confirmação automática na hora após o pagamento.</span>
            </span>
            {allowSync && (
              <button
                type="button"
                disabled={checking}
                onClick={handleCheckNow}
                className="inline-flex shrink-0 items-center gap-1 rounded-md bg-[#a4d007] px-2 py-1 text-[10px] font-extrabold text-[#171a21] hover:bg-[#a4d007]/90 disabled:opacity-50"
              >
                <RefreshCw className={`h-3 w-3 ${checking ? 'animate-spin' : ''}`} />
                <span>Verificar</span>
              </button>
            )}
          </div>
        )}

        {!paidConfirmed && (
          <div className="mt-4 space-y-2">
            <label className="block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              Código Pix Copia e Cola
            </label>
            <textarea
              readOnly
              rows={2}
              value={participant.pixPayload}
              className="w-full resize-none rounded-lg border border-slate-700 bg-[#171a21] p-2.5 font-mono text-[11px] text-slate-300 focus:outline-none"
            />

            <button
              type="button"
              onClick={handleCopy}
              className={`flex w-full items-center justify-center gap-2 rounded-lg py-2.5 text-xs font-bold transition ${
                copied
                  ? 'bg-[#a4d007] text-[#171a21]'
                  : 'bg-[#66c0f4] text-[#171a21] hover:bg-[#66c0f4]/90'
              }`}
            >
              {copied ? (
                <>
                  <Check className="h-4 w-4" />
                  <span>Código Pix Copiado!</span>
                </>
              ) : (
                <>
                  <Copy className="h-4 w-4" />
                  <span>Copiar Pix Copia e Cola</span>
                </>
              )}
            </button>
          </div>
        )}
      </div>
    </div>
  );
};
