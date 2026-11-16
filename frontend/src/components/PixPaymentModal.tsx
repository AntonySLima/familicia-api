import React, { useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { X, Copy, Check, QrCode, ShoppingCart } from 'lucide-react';
import type { ParticipantResponse, SplitResponse } from '../types/api';
import { formatCurrency } from '../utils/format';

interface PixPaymentModalProps {
  split: SplitResponse | null;
  participant: ParticipantResponse | null;
  onClose: () => void;
}

export const PixPaymentModal: React.FC<PixPaymentModalProps> = ({
  split,
  participant,
  onClose,
}) => {
  const [copied, setCopied] = useState(false);

  if (!split || !participant || !participant.pixPayload) return null;

  const handleCopy = async () => {
    if (!participant.pixPayload) return;
    await navigator.clipboard.writeText(participant.pixPayload);
    setCopied(true);
    setTimeout(() => setCopied(false), 2500);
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

          <p className="mb-4 text-2xl font-extrabold text-[#a4d007]">
            {formatCurrency(participant.amountOwed)}
          </p>

          <div className="rounded-xl bg-white p-3.5 shadow-lg">
            <QRCodeSVG value={participant.pixPayload} size={200} level="M" />
          </div>

          {participant.txId && (
            <p className="mt-2.5 text-[11px] font-mono text-slate-400">
              TxID: {participant.txId}
            </p>
          )}
        </div>

        <div className="mt-4 space-y-2">
          <label className="block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Código Pix Copia e Cola (BR Code EMVCo)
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
      </div>
    </div>
  );
};
