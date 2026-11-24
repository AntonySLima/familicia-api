import React, { useEffect, useState } from 'react';
import { X, Search, Sparkles, Loader2, Clock } from 'lucide-react';
import { splitApi, steamApi } from '../api/client';
import type { SteamGameSearchResponse } from '../types/api';
import { extractErrorMessage, formatCurrency } from '../utils/format';

interface SuggestGameModalProps {
  open: boolean;
  onClose: () => void;
  onCreated: () => void;
}

export const SuggestGameModal: React.FC<SuggestGameModalProps> = ({ open, onClose, onCreated }) => {
  const [searchQuery, setSearchQuery] = useState('');
  const [searchResults, setSearchResults] = useState<SteamGameSearchResponse[]>([]);
  const [searching, setSearching] = useState(false);

  const [steamAppId, setSteamAppId] = useState<number | null>(null);
  const [gameTitle, setGameTitle] = useState('');
  const [gameCoverUrl, setGameCoverUrl] = useState('');
  const [description, setDescription] = useState('');
  const [totalAmount, setTotalAmount] = useState('');
  const [paymentDeadlineMinutes, setPaymentDeadlineMinutes] = useState<number>(60);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) {
      setSearchQuery('');
      setSearchResults([]);
      setSteamAppId(null);
      setGameTitle('');
      setGameCoverUrl('');
      setDescription('');
      setTotalAmount('');
      setPaymentDeadlineMinutes(60);
      setError(null);
    }
  }, [open]);

  useEffect(() => {
    const trimmed = searchQuery.trim();
    if (trimmed.length < 2) {
      setSearchResults([]);
      return;
    }

    const timer = setTimeout(async () => {
      setSearching(true);
      try {
        const games = await steamApi.searchGames(trimmed);
        setSearchResults(games.slice(0, 6));
      } catch {
        setSearchResults([]);
      } finally {
        setSearching(false);
      }
    }, 350);

    return () => clearTimeout(timer);
  }, [searchQuery]);

  if (!open) return null;

  const handleSelectGame = (game: SteamGameSearchResponse) => {
    setSteamAppId(game.appId);
    setGameTitle(game.title);
    setGameCoverUrl(game.coverUrl);
    if (game.currentPrice > 0) {
      setTotalAmount(game.currentPrice.toFixed(2));
    }
    setSearchQuery('');
    setSearchResults([]);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const numericPrice = parseFloat(totalAmount.replace(',', '.'));
    if (Number.isNaN(numericPrice) || numericPrice <= 0) {
      setError('Informe um valor válido maior que zero.');
      return;
    }

    setSubmitting(true);
    setError(null);
    try {
      await splitApi.createSplit({
        steamAppId,
        gameTitle: gameTitle.trim(),
        gameCoverUrl: gameCoverUrl.trim() || null,
        totalAmount: numericPrice,
        description: description.trim() || null,
        paymentDeadlineMinutes: Math.min(10080, Math.max(5, paymentDeadlineMinutes || 60)),
      });
      onCreated();
      onClose();
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao criar sugestão de jogo'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
      <div className="w-full max-w-lg rounded-xl border border-slate-700 bg-[#1b2838] p-6 shadow-2xl">
        <div className="mb-4 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-[#2a475e] text-[#66c0f4]">
              <Sparkles className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">Sugerir Jogo para Rateio</h2>
              <p className="text-xs text-slate-400">
                A sugestão ficará aberta para os membros da família clicarem em "Tô Dentro!"
              </p>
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

        {/* Busca automatica na Loja Steam BR */}
        <div className="relative mb-5">
          <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-[#66c0f4]">
            Buscar na Loja da Steam (Auto-preencher)
          </label>
          <div className="relative">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Digite o nome do jogo na Steam (ex: Elden Ring, Baldur's Gate 3)..."
              className="w-full rounded-lg border border-slate-700 bg-[#171a21] py-2 pl-9 pr-9 text-sm text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
            />
            {searching && (
              <Loader2 className="absolute right-3 top-2.5 h-4 w-4 animate-spin text-[#66c0f4]" />
            )}
          </div>

          {searchResults.length > 0 && (
            <div className="absolute z-20 mt-1 max-h-64 w-full overflow-y-auto rounded-lg border border-slate-700 bg-[#171a21] shadow-xl">
              {searchResults.map((game) => (
                <button
                  key={game.appId}
                  type="button"
                  onClick={() => handleSelectGame(game)}
                  className="flex w-full items-center gap-3 border-b border-slate-800/80 px-3 py-2 text-left transition hover:bg-[#2a475e]"
                >
                  <img
                    src={game.coverUrl}
                    alt={game.title}
                    className="h-10 w-20 rounded object-cover"
                  />
                  <div className="flex-1 min-w-0">
                    <p className="truncate text-xs font-bold text-white">{game.title}</p>
                    <p className="text-[11px] text-slate-400">AppID: {game.appId}</p>
                  </div>
                  <span className="text-xs font-bold text-[#a4d007]">
                    {game.currentPrice > 0 ? formatCurrency(game.currentPrice) : 'Grátis / N/D'}
                  </span>
                </button>
              ))}
            </div>
          )}
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          {gameCoverUrl && (
            <div className="overflow-hidden rounded-lg border border-slate-700 bg-[#171a21]">
              <img src={gameCoverUrl} alt={gameTitle} className="h-32 w-full object-cover" />
            </div>
          )}

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div className="sm:col-span-2">
              <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-300">
                Nome do Jogo
              </label>
              <input
                type="text"
                required
                value={gameTitle}
                onChange={(e) => setGameTitle(e.target.value)}
                placeholder="Ex: Helldivers 2"
                className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-sm text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-300">
                Preço Total (R$)
              </label>
              <input
                type="number"
                step="0.01"
                min="0.01"
                required
                value={totalAmount}
                onChange={(e) => setTotalAmount(e.target.value)}
                placeholder="199.90"
                className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-sm font-bold text-[#a4d007] placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
              />
            </div>
          </div>

          <div>
            <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-300">
              URL da Capa (opcional)
            </label>
            <input
              type="url"
              value={gameCoverUrl}
              onChange={(e) => setGameCoverUrl(e.target.value)}
              placeholder="https://cdn.akamai.steamstatic.com/steam/apps/.../header.jpg"
              className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-xs text-slate-300 placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
            />
          </div>

          <div>
            <div className="mb-1 flex items-center justify-between">
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-300">
                Mensagem para a família (opcional)
              </label>
              <span className="text-[11px] text-slate-400">{description.length}/500</span>
            </div>
            <textarea
              rows={3}
              maxLength={500}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Ex: Tá em promoção até sexta! Bora fechar um grupo pra jogar co-op."
              className="w-full resize-none rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
            />
          </div>

          <div className="rounded-xl border border-slate-800 bg-[#171a21] p-3">
            <div className="mb-2 flex items-center justify-between gap-2">
              <label className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-slate-300">
                <Clock className="h-3.5 w-3.5 text-[#66c0f4]" />
                <span>Prazo para pagamento após fechar</span>
              </label>
              <div className="flex items-center gap-1.5">
                <input
                  type="number"
                  min={5}
                  max={10080}
                  value={paymentDeadlineMinutes}
                  onChange={(e) => setPaymentDeadlineMinutes(Number(e.target.value) || 60)}
                  className="w-20 rounded-lg border border-slate-700 bg-[#1b2838] px-2 py-1 text-right text-xs font-bold text-white focus:border-[#66c0f4] focus:outline-none"
                />
                <span className="text-[11px] text-slate-400">min</span>
              </div>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {[
                { label: '30 min', value: 30 },
                { label: '1 hora', value: 60 },
                { label: '2 horas', value: 120 },
                { label: '6 horas', value: 360 },
                { label: '24 horas', value: 1440 },
              ].map((preset) => (
                <button
                  key={preset.value}
                  type="button"
                  onClick={() => setPaymentDeadlineMinutes(preset.value)}
                  className={`rounded-full px-2.5 py-1 text-[11px] font-semibold transition ${
                    paymentDeadlineMinutes === preset.value
                      ? 'bg-[#66c0f4] text-[#171a21]'
                      : 'border border-slate-700 bg-[#1b2838] text-slate-300 hover:border-slate-500'
                  }`}
                >
                  {preset.label}
                </button>
              ))}
            </div>
            <p className="mt-2 text-[11px] text-slate-400">
              Se todas as cotas não forem pagas dentro do prazo após o fechamento, as cotas já pagas são estornadas automaticamente.
            </p>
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
              disabled={submitting}
              className="rounded-lg bg-[#66c0f4] px-4 py-2 text-xs font-bold text-[#171a21] transition hover:bg-[#66c0f4]/90 disabled:opacity-50"
            >
              {submitting ? 'Criando...' : 'Publicar Sugestão (Tô Dentro!)'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
