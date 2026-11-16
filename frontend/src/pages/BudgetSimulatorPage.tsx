import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Users,
  Trash2,
  Search,
  Copy,
  Check,
  Download,
  Share2,
  Calculator,
  Sparkles,
  Loader2,
  Image as ImageIcon,
  Flame,
  AlertTriangle,
} from 'lucide-react';
import { splitApi, steamApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useTheme } from '../context/ThemeContext';
import type { SplitResponse, SteamGameSearchResponse } from '../types/api';
import { extractErrorMessage, formatCurrency } from '../utils/format';

interface BudgetGameItem {
  id: string;
  steamAppId: number | null;
  title: string;
  coverUrl: string | null;
  price: number;
}

function drawRoundedRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number
) {
  const radius = Math.min(r, w / 2, h / 2);
  ctx.beginPath();
  ctx.moveTo(x + radius, y);
  ctx.arcTo(x + w, y, x + w, y + h, radius);
  ctx.arcTo(x + w, y + h, x, y + h, radius);
  ctx.arcTo(x, y + h, x, y, radius);
  ctx.arcTo(x, y, x + w, y, radius);
  ctx.closePath();
}

function truncateCanvasText(
  ctx: CanvasRenderingContext2D,
  text: string,
  maxWidth: number
): string {
  if (ctx.measureText(text).width <= maxWidth) return text;
  let truncated = text;
  while (truncated.length > 0 && ctx.measureText(truncated + '…').width > maxWidth) {
    truncated = truncated.slice(0, -1);
  }
  return truncated + '…';
}

export const BudgetSimulatorPage: React.FC = () => {
  const { member, allMembers } = useAuth();
  const { theme } = useTheme();
  const navigate = useNavigate();

  const [error, setError] = useState<string | null>(null);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);
  const [splits, setSplits] = useState<SplitResponse[]>([]);

  // --- Estado: Simulador e Orcamento de Rateio ---
  const [budgetTitle, setBudgetTitle] = useState('Orçamento de Rateio — Família Steam');
  const [budgetNote, setBudgetNote] = useState(
    'Valores simulados para divisão entre os participantes'
  );
  const [searchQuery, setSearchQuery] = useState('');
  const [searchResults, setSearchResults] = useState<SteamGameSearchResponse[]>([]);
  const [searchingGames, setSearchingGames] = useState(false);

  const [manualTitle, setManualTitle] = useState('');
  const [manualPrice, setManualPrice] = useState('');

  const [budgetGames, setBudgetGames] = useState<BudgetGameItem[]>([
    {
      id: 'default-1',
      steamAppId: 1245620,
      title: 'Elden Ring',
      coverUrl: null,
      price: 229.9,
    },
  ]);

  const activeMembers = useMemo(
    () => allMembers.filter((m) => m.active),
    [allMembers]
  );

  const [selectedMemberIds, setSelectedMemberIds] = useState<string[]>([]);
  const [coverImageCache, setCoverImageCache] = useState<Record<string, HTMLImageElement>>({});
  const [copiedImageSuccess, setCopiedImageSuccess] = useState(false);
  const [creatingRealSplits, setCreatingRealSplits] = useState(false);

  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const isAdmin = member?.role === 'ADMIN';

  // Carrega os rateios para verificar se o membro possui pagamento Pix pendente
  useEffect(() => {
    splitApi
      .listSplits()
      .then((data) => setSplits(data))
      .catch(() => {
        // silencioso
      });
  }, [member?.id]);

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

  const isPublishBlockedByDebt = !isAdmin && pendingDebtInfo.count > 0;

  // Inicializa participantes selecionados no simulador com todos os membros ativos
  useEffect(() => {
    if (activeMembers.length > 0 && selectedMemberIds.length === 0) {
      setSelectedMemberIds(activeMembers.map((m) => m.id));
    }
  }, [activeMembers, selectedMemberIds.length]);

  // Busca de jogos na Loja Steam para o Orcamento
  useEffect(() => {
    const trimmed = searchQuery.trim();
    if (trimmed.length < 2) {
      setSearchResults([]);
      return;
    }
    const timer = setTimeout(async () => {
      setSearchingGames(true);
      try {
        const games = await steamApi.searchGames(trimmed);
        setSearchResults(games.slice(0, 6));
      } catch {
        setSearchResults([]);
      } finally {
        setSearchingGames(false);
      }
    }, 320);

    return () => clearTimeout(timer);
  }, [searchQuery]);

  // Carrega capas via proxy do backend para evitar bloqueio de CORS no Canvas
  useEffect(() => {
    budgetGames.forEach((g) => {
      if (!g.coverUrl || coverImageCache[g.coverUrl]) return;
      const targetUrl = g.coverUrl;
      steamApi
        .fetchGameCoverBlobUrl(targetUrl)
        .then((blobUrl) => {
          const img = new Image();
          img.onload = () => {
            setCoverImageCache((prev) => ({ ...prev, [targetUrl]: img }));
          };
          img.src = blobUrl;
        })
        .catch(() => {
          // fallback sem capa caso falhe
        });
    });
  }, [budgetGames, coverImageCache]);

  // Calculos do Orcamento
  const totalBudgetAmount = useMemo(
    () =>
      Math.round(
        budgetGames.reduce((acc, item) => acc + (Number(item.price) || 0), 0) * 100
      ) / 100,
    [budgetGames]
  );

  const selectedParticipants = useMemo(
    () => activeMembers.filter((m) => selectedMemberIds.includes(m.id)),
    [activeMembers, selectedMemberIds]
  );

  const participantCount = Math.max(1, selectedParticipants.length);
  const sharePerPerson =
    Math.round((totalBudgetAmount / participantCount) * 100) / 100;
  const savingsPerPerson = Math.max(
    0,
    Math.round((totalBudgetAmount - sharePerPerson) * 100) / 100
  );
  const savingsPercent =
    totalBudgetAmount > 0 && participantCount > 1
      ? Math.round(((totalBudgetAmount - sharePerPerson) / totalBudgetAmount) * 100)
      : 0;

  // Desenha o Card de Orcamento no HTML5 Canvas sempre que os dados mudarem
  const renderBudgetCanvas = useCallback(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const width = 920;
    const gamesCount = Math.max(1, budgetGames.length);
    const gamesSectionHeight = gamesCount * 76 + 24;
    const participantsRows = Math.ceil(Math.max(1, selectedParticipants.length) / 2);
    const participantsSectionHeight = participantsRows * 46 + 52;
    const tiersSectionHeight = 128;
    const height =
      310 + gamesSectionHeight + participantsSectionHeight + tiersSectionHeight;

    canvas.width = width;
    canvas.height = height;

    const isDark = theme === 'dark';
    const bgPrimary = isDark ? '#09090b' : '#f4f4f5';
    const bgSurface = isDark ? '#141417' : '#ffffff';
    const bgElevated = isDark ? '#1f1f23' : '#e4e4e7';
    const textMain = isDark ? '#fafafa' : '#09090b';
    const textMuted = isDark ? '#a1a1aa' : '#52525b';
    const borderSubtle = isDark ? 'rgba(255, 255, 255, 0.14)' : 'rgba(9, 9, 11, 0.12)';
    const greenAccent = isDark ? '#4ade80' : '#15803d';

    // Fundo Minimalista Preto e Branco (Escuro ou Claro)
    ctx.fillStyle = bgPrimary;
    ctx.fillRect(0, 0, width, height);

    // Moldura externa sutil
    ctx.strokeStyle = isDark ? 'rgba(255, 255, 255, 0.22)' : 'rgba(9, 9, 11, 0.18)';
    ctx.lineWidth = 2;
    drawRoundedRect(ctx, 14, 14, width - 28, height - 28, 22);
    ctx.stroke();

    // Topo / Header Banner
    ctx.fillStyle = bgSurface;
    drawRoundedRect(ctx, 36, 36, width - 72, 102, 16);
    ctx.fill();
    ctx.strokeStyle = borderSubtle;
    ctx.lineWidth = 1;
    ctx.stroke();

    // Badge FAMILICIA
    ctx.fillStyle = textMuted;
    ctx.font = 'bold 13px system-ui, -apple-system, BlinkMacSystemFont, sans-serif';
    ctx.fillText(
      `🎮 FAMILICIA • ${(member?.familyName || 'FAMÍLIA STEAM').toUpperCase()}`,
      58,
      66
    );

    // Titulo do Orcamento
    ctx.fillStyle = textMain;
    ctx.font = '800 26px system-ui, -apple-system, BlinkMacSystemFont, sans-serif';
    ctx.fillText(
      truncateCanvasText(ctx, budgetTitle || 'Orçamento de Rateio', width - 280),
      58,
      99
    );

    // Subtitulo / Nota
    ctx.fillStyle = textMuted;
    ctx.font = '500 13px system-ui, -apple-system, BlinkMacSystemFont, sans-serif';
    ctx.fillText(
      truncateCanvasText(ctx, budgetNote || 'Simulação de rateio colaborativo', width - 280),
      58,
      122
    );

    // Data no canto direito
    const dateStr = new Date().toLocaleDateString('pt-BR');
    ctx.fillStyle = textMuted;
    ctx.font = 'bold 13px system-ui, -apple-system, BlinkMacSystemFont, sans-serif';
    ctx.textAlign = 'right';
    ctx.fillText(`Data: ${dateStr}`, width - 58, 68);
    ctx.fillStyle = textMain;
    ctx.font = 'bold 14px system-ui, -apple-system, BlinkMacSystemFont, sans-serif';
    ctx.fillText(`${participantCount} participante(s)`, width - 58, 95);
    ctx.textAlign = 'left';

    // Lista de Jogos do Orcamento
    let cursorY = 158;
    ctx.fillStyle = textMuted;
    ctx.font = 'bold 12px system-ui, -apple-system, BlinkMacSystemFont, sans-serif';
    ctx.fillText(
      `JOGOS INCLUÍDOS NO ORÇAMENTO (${budgetGames.length})`,
      40,
      cursorY
    );
    cursorY += 12;

    if (budgetGames.length === 0) {
      ctx.fillStyle = bgSurface;
      drawRoundedRect(ctx, 36, cursorY, width - 72, 64, 12);
      ctx.fill();
      ctx.fillStyle = textMuted;
      ctx.font = '600 15px system-ui, sans-serif';
      ctx.fillText('Adicione pelo menos 1 jogo para simular o orçamento.', 56, cursorY + 38);
      cursorY += 76;
    } else {
      budgetGames.forEach((game, idx) => {
        ctx.fillStyle = bgSurface;
        drawRoundedRect(ctx, 36, cursorY, width - 72, 64, 12);
        ctx.fill();
        ctx.strokeStyle = borderSubtle;
        ctx.lineWidth = 1;
        ctx.stroke();

        // Capa ou Placeholder
        const cachedImg = game.coverUrl ? coverImageCache[game.coverUrl] : undefined;
        if (cachedImg) {
          ctx.save();
          drawRoundedRect(ctx, 46, cursorY + 8, 104, 48, 8);
          ctx.clip();
          ctx.drawImage(cachedImg, 46, cursorY + 8, 104, 48);
          ctx.restore();
        } else {
          ctx.fillStyle = bgElevated;
          drawRoundedRect(ctx, 46, cursorY + 8, 104, 48, 8);
          ctx.fill();
          ctx.fillStyle = textMain;
          ctx.font = 'bold 12px system-ui, sans-serif';
          ctx.fillText(`JOGO #${idx + 1}`, 70, cursorY + 36);
        }

        // Nome do Jogo
        ctx.fillStyle = textMain;
        ctx.font = 'bold 18px system-ui, -apple-system, BlinkMacSystemFont, sans-serif';
        ctx.fillText(
          truncateCanvasText(ctx, game.title || 'Jogo sem título', width - 360),
          166,
          cursorY + 36
        );

        // Preco do Jogo
        ctx.fillStyle = textMain;
        ctx.font = '800 18px system-ui, -apple-system, BlinkMacSystemFont, sans-serif';
        ctx.textAlign = 'right';
        ctx.fillText(formatCurrency(Number(game.price) || 0), width - 56, cursorY + 38);
        ctx.textAlign = 'left';

        cursorY += 74;
      });
    }

    cursorY += 8;

    // Cards de Destaque: VALOR TOTAL vs VALOR POR PESSOA vs ECONOMIA
    const cardW = (width - 72 - 24) / 3;
    const cardH = 98;

    // Card 1: Total
    ctx.fillStyle = bgSurface;
    drawRoundedRect(ctx, 36, cursorY, cardW, cardH, 14);
    ctx.fill();
    ctx.strokeStyle = borderSubtle;
    ctx.stroke();
    ctx.fillStyle = textMuted;
    ctx.font = 'bold 12px system-ui, sans-serif';
    ctx.fillText('VALOR TOTAL DO PACOTE', 54, cursorY + 28);
    ctx.fillStyle = textMain;
    ctx.font = '800 28px system-ui, sans-serif';
    ctx.fillText(formatCurrency(totalBudgetAmount), 54, cursorY + 66);

    // Card 2: Valor por Pessoa (Destaque Principal P&B Invertido)
    const c2X = 36 + cardW + 12;
    ctx.fillStyle = isDark ? '#fafafa' : '#09090b';
    drawRoundedRect(ctx, c2X, cursorY, cardW, cardH, 14);
    ctx.fill();
    ctx.fillStyle = isDark ? '#09090b' : '#fafafa';
    ctx.font = 'bold 12px system-ui, sans-serif';
    ctx.fillText(`COTA POR PESSOA (${participantCount}x)`, c2X + 18, cursorY + 28);
    ctx.font = '900 30px system-ui, sans-serif';
    ctx.fillText(`${formatCurrency(sharePerPerson)}`, c2X + 18, cursorY + 66);
    ctx.fillStyle = isDark ? '#3f3f46' : '#d4d4d8';
    ctx.font = '600 11px system-ui, sans-serif';
    ctx.fillText('para cada participante', c2X + 18, cursorY + 84);

    // Card 3: Economia por Pessoa
    const c3X = c2X + cardW + 12;
    ctx.fillStyle = bgSurface;
    drawRoundedRect(ctx, c3X, cursorY, cardW, cardH, 14);
    ctx.fill();
    ctx.strokeStyle = borderSubtle;
    ctx.lineWidth = 1.5;
    ctx.stroke();
    ctx.fillStyle = textMuted;
    ctx.font = 'bold 12px system-ui, sans-serif';
    ctx.fillText('ECONOMIA INDIVIDUAL', c3X + 18, cursorY + 28);
    ctx.fillStyle = greenAccent;
    ctx.font = '800 26px system-ui, sans-serif';
    ctx.fillText(
      `${formatCurrency(savingsPerPerson)} (-${savingsPercent}%)`,
      c3X + 18,
      cursorY + 66
    );
    ctx.fillStyle = textMuted;
    ctx.font = '600 11px system-ui, sans-serif';
    ctx.fillText('em relação à compra solo', c3X + 18, cursorY + 84);

    cursorY += cardH + 24;

    // Secao: Participantes Simulados
    ctx.fillStyle = textMuted;
    ctx.font = 'bold 12px system-ui, sans-serif';
    ctx.fillText(
      `PARTICIPANTES INCLUÍDOS NA SIMULAÇÃO (${selectedParticipants.length})`,
      40,
      cursorY
    );
    cursorY += 12;

    const colW = (width - 72 - 12) / 2;
    selectedParticipants.forEach((p, idx) => {
      const col = idx % 2;
      const row = Math.floor(idx / 2);
      const px = 36 + col * (colW + 12);
      const py = cursorY + row * 44;

      ctx.fillStyle = bgSurface;
      drawRoundedRect(ctx, px, py, colW, 38, 10);
      ctx.fill();
      ctx.strokeStyle = borderSubtle;
      ctx.lineWidth = 1;
      ctx.stroke();

      ctx.fillStyle = textMain;
      ctx.font = 'bold 14px system-ui, sans-serif';
      ctx.fillText(
        truncateCanvasText(ctx, `• ${p.personaName}`, colW - 130),
        px + 14,
        py + 24
      );

      ctx.fillStyle = textMain;
      ctx.font = 'bold 14px system-ui, sans-serif';
      ctx.textAlign = 'right';
      ctx.fillText(formatCurrency(sharePerPerson), px + colW - 14, py + 24);
      ctx.textAlign = 'left';
    });

    cursorY += participantsRows * 44 + 22;

    // Tabela comparativa de 2 a 6 pessoas
    ctx.fillStyle = textMuted;
    ctx.font = 'bold 12px system-ui, sans-serif';
    ctx.fillText('TABELA COMPARATIVA: QUANTO FICA SE MAIS GENTE ENTRAR?', 40, cursorY);
    cursorY += 12;

    const tierCount = 5; // 2, 3, 4, 5, 6 pessoas
    const tierW = (width - 72 - (tierCount - 1) * 10) / tierCount;
    for (let n = 2; n <= 6; n++) {
      const idx = n - 2;
      const tx = 36 + idx * (tierW + 10);
      const tierShare = Math.round((totalBudgetAmount / n) * 100) / 100;
      const isCurrent = n === participantCount;

      ctx.fillStyle = isCurrent ? (isDark ? '#fafafa' : '#09090b') : bgSurface;
      drawRoundedRect(ctx, tx, cursorY, tierW, 68, 10);
      ctx.fill();
      ctx.strokeStyle = isCurrent ? (isDark ? '#fafafa' : '#09090b') : borderSubtle;
      ctx.lineWidth = isCurrent ? 2 : 1;
      ctx.stroke();

      ctx.fillStyle = isCurrent ? (isDark ? '#3f3f46' : '#d4d4d8') : textMuted;
      ctx.font = 'bold 12px system-ui, sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(`${n} PESSOAS`, tx + tierW / 2, cursorY + 24);

      ctx.fillStyle = isCurrent ? (isDark ? '#09090b' : '#fafafa') : textMain;
      ctx.font = '800 16px system-ui, sans-serif';
      ctx.fillText(`${formatCurrency(tierShare)}`, tx + tierW / 2, cursorY + 50);
      ctx.textAlign = 'left';
    }

    // Rodape
    ctx.fillStyle = textMuted;
    ctx.font = '600 12px system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(
      'FAMILICIA — Rateio Colaborativo da Família Steam • Pix QR Code Oficial',
      width / 2,
      height - 26
    );
    ctx.textAlign = 'left';
  }, [
    budgetGames,
    budgetNote,
    budgetTitle,
    coverImageCache,
    member?.familyName,
    participantCount,
    savingsPerPerson,
    savingsPercent,
    selectedParticipants,
    sharePerPerson,
    theme,
    totalBudgetAmount,
  ]);

  useEffect(() => {
    renderBudgetCanvas();
  }, [renderBudgetCanvas]);

  // --- Handlers: Simulador e Orcamento ---
  const handleAddSteamGameToBudget = (game: SteamGameSearchResponse) => {
    setBudgetGames((prev) => [
      ...prev,
      {
        id: `${game.appId}-${Date.now()}`,
        steamAppId: game.appId,
        title: game.title,
        coverUrl: game.coverUrl,
        price: game.currentPrice > 0 ? game.currentPrice : 99.9,
      },
    ]);
    setSearchQuery('');
    setSearchResults([]);
  };

  const handleAddManualGameToBudget = (e: React.FormEvent) => {
    e.preventDefault();
    const numericPrice = parseFloat(manualPrice.replace(',', '.'));
    if (!manualTitle.trim() || Number.isNaN(numericPrice) || numericPrice <= 0) {
      setError('Preencha o nome do jogo e um preço válido maior que zero.');
      return;
    }
    setBudgetGames((prev) => [
      ...prev,
      {
        id: `manual-${Date.now()}`,
        steamAppId: null,
        title: manualTitle.trim(),
        coverUrl: null,
        price: numericPrice,
      },
    ]);
    setManualTitle('');
    setManualPrice('');
    setError(null);
  };

  const handleUpdateBudgetGamePrice = (id: string, rawPrice: string) => {
    const parsed = parseFloat(rawPrice.replace(',', '.'));
    setBudgetGames((prev) =>
      prev.map((g) => (g.id === id ? { ...g, price: Number.isNaN(parsed) ? 0 : parsed } : g))
    );
  };

  const handleUpdateBudgetGameTitle = (id: string, title: string) => {
    setBudgetGames((prev) => prev.map((g) => (g.id === id ? { ...g, title } : g)));
  };

  const handleRemoveBudgetGame = (id: string) => {
    setBudgetGames((prev) => prev.filter((g) => g.id !== id));
  };

  const handleToggleSimulatedMember = (id: string) => {
    setSelectedMemberIds((prev) => {
      if (prev.includes(id)) {
        if (prev.length <= 1) return prev; // mantem pelo menos 1 participante
        return prev.filter((item) => item !== id);
      }
      return [...prev, id];
    });
  };

  const handleDownloadBudgetImage = () => {
    renderBudgetCanvas();
    const canvas = canvasRef.current;
    if (!canvas) return;
    const dataUrl = canvas.toDataURL('image/png');
    const link = document.createElement('a');
    link.download = 'orcamento-rateio-familicia.png';
    link.href = dataUrl;
    link.click();
  };

  const handleCopyBudgetImage = async () => {
    renderBudgetCanvas();
    const canvas = canvasRef.current;
    if (!canvas) return;
    setError(null);
    canvas.toBlob(async (blob) => {
      if (!blob) return;
      try {
        await navigator.clipboard.write([
          new ClipboardItem({ 'image/png': blob }),
        ]);
        setCopiedImageSuccess(true);
        setSuccessMsg(
          'Imagem do orçamento copiada para a área de transferência! Basta dar Ctrl+V no WhatsApp ou Discord.'
        );
        setTimeout(() => setCopiedImageSuccess(false), 3000);
      } catch {
        handleDownloadBudgetImage();
        setSuccessMsg(
          'Seu navegador baixou a imagem PNG do orçamento automaticamente para você enviar no grupo!'
        );
      }
    }, 'image/png');
  };

  const handleShareBudgetImage = async () => {
    renderBudgetCanvas();
    const canvas = canvasRef.current;
    if (!canvas) return;
    canvas.toBlob(async (blob) => {
      if (!blob) return;
      const file = new File([blob], 'orcamento-rateio-familicia.png', {
        type: 'image/png',
      });
      if (navigator.canShare && navigator.canShare({ files: [file] })) {
        try {
          await navigator.share({
            title: budgetTitle,
            text: `${budgetTitle} — ${formatCurrency(sharePerPerson)} por pessoa (${participantCount} participantes)`,
            files: [file],
          });
          return;
        } catch {
          // fallback para download
        }
      }
      handleDownloadBudgetImage();
    }, 'image/png');
  };

  const handleCreateRealSuggestionsFromBudget = async () => {
    if (budgetGames.length === 0 || isPublishBlockedByDebt) return;
    setCreatingRealSplits(true);
    setError(null);
    setSuccessMsg(null);
    try {
      for (const g of budgetGames) {
        if (!g.title.trim() || g.price <= 0) continue;
        await splitApi.createSplit({
          steamAppId: g.steamAppId,
          gameTitle: g.title.trim(),
          gameCoverUrl: g.coverUrl,
          totalAmount: g.price,
          participantMemberIds: selectedMemberIds,
        });
      }
      navigate('/');
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao publicar sugestão de rateio no Dashboard'));
    } finally {
      setCreatingRealSplits(false);
    }
  };

  return (
    <div className="mx-auto max-w-6xl px-4 py-6">
      {/* Cabecalho */}
      <div className="mb-6 flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-[#a4d007]/40 bg-gradient-to-r from-[#1b2838] via-[#233520] to-[#1b2838] p-5 shadow-xl">
        <div className="flex items-center gap-3.5">
          <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-[#a4d007] text-[#171a21] shadow-lg">
            <Calculator className="h-6 w-6" />
          </div>
          <div>
            <div className="flex items-center gap-2">
              <span className="rounded-full bg-[#a4d007]/20 px-2.5 py-0.5 text-[10px] font-extrabold uppercase tracking-wider text-[#a4d007]">
                Simulador da Família
              </span>
              <span className="font-mono text-xs text-slate-400">
                {member?.familyName}
              </span>
            </div>
            <h1 className="mt-0.5 text-xl font-extrabold text-white">
              Simulador & Exportador de Orçamentos
            </h1>
            <p className="text-xs text-slate-300">
              Monte pacotes de jogos da Steam, simule a divisão entre os membros e exporte o card em PNG para o WhatsApp ou Discord.
            </p>
          </div>
        </div>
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

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        {/* Coluna Esquerda: Configuracao da Simulacao / Orcamento */}
        <div className="space-y-5 lg:col-span-5">
          {/* Personalizacao do Cabecalho do Orcamento */}
          <div className="rounded-2xl border border-slate-800 bg-[#1b2838] p-5 shadow-xl space-y-3">
            <h2 className="flex items-center gap-2 text-sm font-extrabold text-white">
              <Sparkles className="h-4 w-4 text-[#a4d007]" />
              <span>1. Título & Jogos do Orçamento</span>
            </h2>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                Título do Orçamento
              </label>
              <input
                type="text"
                value={budgetTitle}
                onChange={(e) => setBudgetTitle(e.target.value)}
                className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-xs text-white focus:border-[#66c0f4] focus:outline-none"
              />
            </div>

            <div>
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                Observação / Subtítulo
              </label>
              <input
                type="text"
                value={budgetNote}
                onChange={(e) => setBudgetNote(e.target.value)}
                className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-xs text-slate-300 focus:border-[#66c0f4] focus:outline-none"
              />
            </div>

            {/* Busca na Loja da Steam */}
            <div className="relative pt-1">
              <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-[#66c0f4]">
                Adicionar Jogo da Loja Steam (Busca Automática)
              </label>
              <div className="relative">
                <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="Buscar jogo na Steam (ex: Baldur's Gate 3, Helldivers 2)..."
                  className="w-full rounded-lg border border-slate-700 bg-[#171a21] py-2 pl-9 pr-9 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
                />
                {searchingGames && (
                  <Loader2 className="absolute right-3 top-2.5 h-4 w-4 animate-spin text-[#66c0f4]" />
                )}
              </div>

              {searchResults.length > 0 && (
                <div className="absolute z-20 mt-1 max-h-60 w-full overflow-y-auto rounded-xl border border-slate-700 bg-[#171a21] shadow-2xl">
                  {searchResults.map((game) => (
                    <button
                      key={game.appId}
                      type="button"
                      onClick={() => handleAddSteamGameToBudget(game)}
                      className="flex w-full items-center gap-3 border-b border-slate-800/80 px-3 py-2 text-left transition hover:bg-[#2a475e]"
                    >
                      <img
                        src={game.coverUrl}
                        alt={game.title}
                        className="h-9 w-16 rounded object-cover"
                      />
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-xs font-bold text-white">{game.title}</p>
                        <p className="text-[10px] text-slate-400">AppID: {game.appId}</p>
                      </div>
                      <span className="text-xs font-bold text-[#a4d007]">
                        {game.currentPrice > 0 ? formatCurrency(game.currentPrice) : 'Adicionar'}
                      </span>
                    </button>
                  ))}
                </div>
              )}
            </div>

            {/* Adicionar Jogo Manualmente */}
            <form onSubmit={handleAddManualGameToBudget} className="flex gap-2 pt-1">
              <input
                type="text"
                value={manualTitle}
                onChange={(e) => setManualTitle(e.target.value)}
                placeholder="Ou digite um jogo manual..."
                className="flex-1 rounded-lg border border-slate-700 bg-[#171a21] px-3 py-1.5 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
              />
              <input
                type="number"
                step="0.01"
                min="0.01"
                value={manualPrice}
                onChange={(e) => setManualPrice(e.target.value)}
                placeholder="R$ 99,90"
                className="w-24 rounded-lg border border-slate-700 bg-[#171a21] px-2.5 py-1.5 text-xs font-bold text-[#a4d007] placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
              />
              <button
                type="submit"
                className="rounded-lg bg-[#2a475e] px-3 py-1.5 text-xs font-bold text-[#66c0f4] hover:bg-[#66c0f4] hover:text-[#171a21]"
              >
                + Item
              </button>
            </form>

            {/* Lista de Jogos adicionados na simulacao */}
            <div className="space-y-2 pt-2">
              {budgetGames.map((g) => (
                <div
                  key={g.id}
                  className="flex items-center gap-2 rounded-xl border border-slate-800 bg-[#171a21] p-2.5"
                >
                  <input
                    type="text"
                    value={g.title}
                    onChange={(e) => handleUpdateBudgetGameTitle(g.id, e.target.value)}
                    className="min-w-0 flex-1 rounded border border-transparent bg-transparent px-1.5 py-1 text-xs font-bold text-white focus:border-slate-700 focus:bg-[#1b2838] focus:outline-none"
                  />
                  <div className="flex items-center gap-1">
                    <span className="text-[11px] text-slate-400">R$</span>
                    <input
                      type="number"
                      step="0.01"
                      min="0"
                      value={g.price}
                      onChange={(e) => handleUpdateBudgetGamePrice(g.id, e.target.value)}
                      className="w-20 rounded border border-slate-700 bg-[#1b2838] px-2 py-1 text-right text-xs font-extrabold text-[#a4d007] focus:border-[#66c0f4] focus:outline-none"
                    />
                  </div>
                  <button
                    type="button"
                    onClick={() => handleRemoveBudgetGame(g.id)}
                    className="rounded p-1 text-slate-400 hover:bg-red-500/15 hover:text-red-400"
                    title="Remover jogo do orçamento"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </button>
                </div>
              ))}
            </div>
          </div>

          {/* Selecao de Participantes do Rateio */}
          <div className="rounded-2xl border border-slate-800 bg-[#1b2838] p-5 shadow-xl space-y-3">
            <div className="flex items-center justify-between">
              <h2 className="flex items-center gap-2 text-sm font-extrabold text-white">
                <Users className="h-4 w-4 text-[#66c0f4]" />
                <span>2. Quem entra na Simulação? ({selectedParticipants.length})</span>
              </h2>
              <button
                type="button"
                onClick={() => setSelectedMemberIds(activeMembers.map((m) => m.id))}
                className="text-[11px] font-bold text-[#66c0f4] hover:underline"
              >
                Selecionar todos ({activeMembers.length})
              </button>
            </div>

            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
              {activeMembers.map((m) => {
                const selected = selectedMemberIds.includes(m.id);
                return (
                  <button
                    key={m.id}
                    type="button"
                    onClick={() => handleToggleSimulatedMember(m.id)}
                    className={`flex items-center justify-between rounded-xl border px-3 py-2 text-left text-xs transition ${
                      selected
                        ? 'border-[#a4d007]/60 bg-[#a4d007]/10 text-white'
                        : 'border-slate-800 bg-[#171a21] text-slate-400 hover:border-slate-700'
                    }`}
                  >
                    <span className="truncate font-bold">{m.personaName}</span>
                    <span
                      className={`ml-2 text-[11px] font-extrabold ${
                        selected ? 'text-[#a4d007]' : 'text-slate-500'
                      }`}
                    >
                      {selected ? formatCurrency(sharePerPerson) : 'Fora'}
                    </span>
                  </button>
                );
              })}
            </div>
          </div>
        </div>

        {/* Coluna Direita: Preview da Imagem e Botoes de Compartilhamento */}
        <div className="space-y-4 lg:col-span-7">
          <div className="rounded-2xl border border-slate-800 bg-[#1b2838] p-5 shadow-xl">
            <div className="mb-4 flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="flex items-center gap-2 text-base font-extrabold text-white">
                  <ImageIcon className="h-5 w-5 text-[#a4d007]" />
                  <span>Preview da Imagem do Orçamento</span>
                </h2>
                <p className="text-xs text-slate-400">
                  Copie a imagem com 1 clique e cole (Ctrl+V) no grupo do WhatsApp ou Discord!
                </p>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <button
                  type="button"
                  onClick={handleCopyBudgetImage}
                  className={`inline-flex items-center gap-1.5 rounded-xl px-4 py-2.5 text-xs font-extrabold shadow-lg transition ${
                    copiedImageSuccess
                      ? 'bg-[#a4d007] text-[#171a21]'
                      : 'bg-[#66c0f4] text-[#171a21] hover:bg-[#66c0f4]/90'
                  }`}
                >
                  {copiedImageSuccess ? (
                    <>
                      <Check className="h-4 w-4" />
                      <span>Imagem Copiada!</span>
                    </>
                  ) : (
                    <>
                      <Copy className="h-4 w-4" />
                      <span>Copiar Imagem (WhatsApp/Discord)</span>
                    </>
                  )}
                </button>

                <button
                  type="button"
                  onClick={handleDownloadBudgetImage}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-[#171a21] px-3.5 py-2.5 text-xs font-bold text-slate-200 transition hover:border-[#66c0f4] hover:text-white"
                >
                  <Download className="h-4 w-4 text-[#66c0f4]" />
                  <span>Baixar PNG</span>
                </button>

                <button
                  type="button"
                  onClick={handleShareBudgetImage}
                  className="inline-flex items-center gap-1.5 rounded-xl border border-slate-700 bg-[#171a21] px-3.5 py-2.5 text-xs font-bold text-slate-200 transition hover:border-[#a4d007] hover:text-white"
                  title="Compartilhar imagem"
                >
                  <Share2 className="h-4 w-4 text-[#a4d007]" />
                  <span>Compartilhar</span>
                </button>
              </div>
            </div>

            {/* Canvas Responsivo */}
            <div className="overflow-hidden rounded-xl border border-slate-800 bg-[#131822] p-2 shadow-inner">
              <canvas
                ref={canvasRef}
                className="mx-auto block h-auto w-full max-w-full rounded-lg"
              />
            </div>

            {/* Opcao de transformar a simulacao em Sugestao Real no Dashboard */}
            <div className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-800 bg-[#171a21] px-4 py-3">
              {isPublishBlockedByDebt ? (
                <div className="flex flex-1 flex-wrap items-center justify-between gap-3">
                  <div className="flex items-center gap-2 text-xs text-amber-300">
                    <AlertTriangle className="h-4 w-4 shrink-0 text-amber-400" />
                    <span>
                      Você possui <strong>{pendingDebtInfo.count}</strong> pagamento(s) Pix pendente(s) ({formatCurrency(pendingDebtInfo.totalAmount)}). Quite suas cotas em aberto antes de publicar sugestões no Dashboard.
                    </span>
                  </div>
                  <Link
                    to="/?tab=AWAITING_PAYMENT"
                    className="shrink-0 rounded-xl bg-amber-400 px-3.5 py-2 text-xs font-extrabold text-[#171a21] transition hover:bg-amber-300"
                  >
                    Ver Pagamentos Pendentes
                  </Link>
                </div>
              ) : (
                <>
                  <div className="text-xs text-slate-300">
                    <strong>A galera aprovou o orçamento no grupo?</strong> Publique agora mesmo como sugestão aberta no Dashboard com os participantes selecionados.
                  </div>
                  <button
                    type="button"
                    disabled={creatingRealSplits || budgetGames.length === 0}
                    onClick={handleCreateRealSuggestionsFromBudget}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-[#a4d007] px-4 py-2 text-xs font-extrabold text-[#171a21] transition hover:bg-[#a4d007]/90 disabled:opacity-40"
                  >
                    <Flame className="h-4 w-4" />
                    <span>
                      {creatingRealSplits ? 'Publicando...' : 'Publicar no Dashboard'}
                    </span>
                  </button>
                </>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
