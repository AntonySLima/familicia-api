import { useCallback, useEffect, useRef, useState } from 'react';
import { steamApi } from '../api/client';
import type { SteamPresenceResponse, SteamPresenceStatus } from '../types/api';

const POLL_INTERVAL_MS = 60_000;

/**
 * Consulta periodicamente o status na Steam (online / jogando) dos membros da familia.
 * Pausa as consultas enquanto a aba do navegador estiver oculta.
 */
export function useFamilyPresence() {
  const [presenceByMemberId, setPresenceByMemberId] = useState<Record<string, SteamPresenceResponse>>({});
  const [loading, setLoading] = useState(true);
  const [lastUpdatedAt, setLastUpdatedAt] = useState<Date | null>(null);
  const timerRef = useRef<number | null>(null);

  const refresh = useCallback(async () => {
    setLoading(true);
    try {
      const data = await steamApi.getFamilyPresence();
      const map: Record<string, SteamPresenceResponse> = {};
      for (const p of data) {
        if (p.memberId) map[p.memberId] = p;
      }
      setPresenceByMemberId(map);
      setLastUpdatedAt(new Date());
    } catch {
      // Falhas de status da Steam nao devem quebrar a tela; mantem o ultimo estado conhecido.
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const start = () => {
      if (timerRef.current !== null) return;
      timerRef.current = window.setInterval(() => void refresh(), POLL_INTERVAL_MS);
    };
    const stop = () => {
      if (timerRef.current !== null) {
        window.clearInterval(timerRef.current);
        timerRef.current = null;
      }
    };
    const onVisibilityChange = () => {
      if (document.hidden) {
        stop();
      } else {
        void refresh();
        start();
      }
    };

    void refresh();
    start();
    document.addEventListener('visibilitychange', onVisibilityChange);
    return () => {
      stop();
      document.removeEventListener('visibilitychange', onVisibilityChange);
    };
  }, [refresh]);

  return { presenceByMemberId, loading, lastUpdatedAt, refresh };
}

export const isOnlineStatus = (status?: SteamPresenceStatus | null) =>
  status === 'ONLINE' || status === 'BUSY' || status === 'AWAY' || status === 'SNOOZE';

/** Cor do indicador (bolinha) por status, seguindo o padrao visual da Steam. */
export const presenceDotClass = (status?: SteamPresenceStatus | null): string => {
  switch (status) {
    case 'IN_GAME':
      return 'bg-[#a4d007] shadow-[0_0_6px_#a4d007]';
    case 'ONLINE':
      return 'bg-[#57cbde]';
    case 'BUSY':
      return 'bg-red-400';
    case 'AWAY':
    case 'SNOOZE':
      return 'bg-[#57cbde]/50';
    case 'OFFLINE':
      return 'bg-slate-500';
    default:
      return 'bg-slate-700';
  }
};

export const presenceTextClass = (status?: SteamPresenceStatus | null): string => {
  switch (status) {
    case 'IN_GAME':
      return 'text-[#a4d007]';
    case 'ONLINE':
    case 'BUSY':
    case 'AWAY':
    case 'SNOOZE':
      return 'text-[#57cbde]';
    default:
      return 'text-slate-400';
  }
};

export function formatLastSeen(epochSeconds?: number | null): string | null {
  if (!epochSeconds) return null;
  const diffMs = Date.now() - epochSeconds * 1000;
  if (diffMs < 0) return null;
  const minutes = Math.floor(diffMs / 60_000);
  if (minutes < 1) return 'visto agora há pouco';
  if (minutes < 60) return `visto há ${minutes} min`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `visto há ${hours} h`;
  const days = Math.floor(hours / 24);
  return `visto há ${days} ${days === 1 ? 'dia' : 'dias'}`;
}
