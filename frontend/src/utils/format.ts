export function formatCurrency(value: number | null | undefined): string {
  const numericValue = typeof value === 'number' && !Number.isNaN(value) ? value : 0;
  return new Intl.NumberFormat('pt-BR', {
    style: 'currency',
    currency: 'BRL',
  }).format(numericValue);
}

export function getInitials(name: string): string {
  if (!name) return 'ST';
  return name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() || '')
    .join('');
}

export function extractErrorMessage(err: unknown, fallback = 'Ocorreu um erro inesperado'): string {
  if (typeof err === 'object' && err !== null && 'response' in err) {
    const resp = (err as { response?: { data?: { detail?: string; message?: string } } }).response;
    if (resp?.data?.detail) return resp.data.detail;
    if (resp?.data?.message) return resp.data.message;
  }
  if (err instanceof Error) return err.message;
  return fallback;
}

export function formatRelativeTime(isoDate: string): string {
  const date = new Date(isoDate);
  if (Number.isNaN(date.getTime())) return '';
  const diffSeconds = Math.max(0, Math.floor((Date.now() - date.getTime()) / 1000));
  if (diffSeconds < 60) return 'agora';
  const diffMinutes = Math.floor(diffSeconds / 60);
  if (diffMinutes < 60) return `há ${diffMinutes} min`;
  const diffHours = Math.floor(diffMinutes / 60);
  if (diffHours < 24) return `há ${diffHours} h`;
  return new Intl.DateTimeFormat('pt-BR', {
    day: '2-digit',
    month: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date);
}

export function formatDeadlineDuration(minutes: number | null | undefined): string {
  const m = minutes && minutes > 0 ? minutes : 60;
  if (m < 60) return `${m} min`;
  if (m % 60 === 0) {
    const hours = m / 60;
    return hours === 1 ? '1 hora' : `${hours} horas`;
  }
  const hours = Math.floor(m / 60);
  const rem = m % 60;
  return `${hours}h ${rem}min`;
}

export function formatCountdown(
  deadlineIso: string,
  nowMs: number
): { label: string; expired: boolean; remainingMs: number } {
  const targetMs = new Date(deadlineIso).getTime();
  if (Number.isNaN(targetMs)) {
    return { label: '--:--', expired: false, remainingMs: 0 };
  }
  const remainingMs = Math.max(0, targetMs - nowMs);
  if (remainingMs <= 0) {
    return { label: '00:00', expired: true, remainingMs: 0 };
  }
  const totalSeconds = Math.floor(remainingMs / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  const pad = (n: number) => String(n).padStart(2, '0');
  const label =
    hours > 0
      ? `${pad(hours)}:${pad(minutes)}:${pad(seconds)}`
      : `${pad(minutes)}:${pad(seconds)}`;
  return { label, expired: false, remainingMs };
}
