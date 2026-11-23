import axios from 'axios';
import type {
  CloseSplitRequest,
  CreateSplitRequest,
  MemberResponse,
  ParticipantStatus,
  PixConfigRequest,
  PublicInviteInfoResponse,
  InviteResponse,
  SplitResponse,
  SplitStatus,
  SteamFriendResponse,
  SteamGameSearchResponse,
  SteamPresenceResponse,
} from '../types/api';

const TOKEN_STORAGE_KEY = 'familicia_token';

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || '/api',
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

export const tokenStorage = {
  get: () => localStorage.getItem(TOKEN_STORAGE_KEY),
  set: (token: string) => localStorage.setItem(TOKEN_STORAGE_KEY, token),
  clear: () => localStorage.removeItem(TOKEN_STORAGE_KEY),
};

export const authApi = {
  getSteamLoginUrl: (inviteToken?: string) => {
    const base = import.meta.env.VITE_API_URL || '/api';
    if (inviteToken) {
      return `${base}/auth/steam/login?inviteToken=${encodeURIComponent(inviteToken)}`;
    }
    return `${base}/auth/steam/login`;
  },
};

export const inviteApi = {
  listInvites: async () => {
    const { data } = await api.get<InviteResponse[]>('/invites');
    return data;
  },
  createInvite: async () => {
    const { data } = await api.post<InviteResponse>('/invites');
    return data;
  },
  deleteInvite: async (id: string) => {
    await api.delete(`/invites/${id}`);
  },
  getPublicInviteInfo: async (token: string) => {
    const { data } = await api.get<PublicInviteInfoResponse>(`/public/invites/${token}`);
    return data;
  },
};

export const memberApi = {
  getMe: async () => {
    const { data } = await api.get<MemberResponse>('/me');
    return data;
  },
  updatePixConfig: async (payload: PixConfigRequest) => {
    const { data } = await api.put<MemberResponse>('/me/pix-config', payload);
    return data;
  },
  updateSteamApiKey: async (steamApiKey: string) => {
    const { data } = await api.put<MemberResponse>('/me/steam-api-key', { steamApiKey });
    return data;
  },
  listMembers: async () => {
    const { data } = await api.get<MemberResponse[]>('/members');
    return data;
  },
  addMember: async (steamId: string, personaName: string, avatarUrl?: string) => {
    const { data } = await api.post<MemberResponse>('/members', {
      steamId,
      personaName,
      avatarUrl: avatarUrl || null,
    });
    return data;
  },
  addMemberByProfile: async (profileUrl: string) => {
    const { data } = await api.post<MemberResponse>('/members/by-profile', {
      profileUrl,
    });
    return data;
  },
  updateFamilyName: async (name: string) => {
    const { data } = await api.put<MemberResponse>('/family/name', { name });
    return data;
  },
  toggleMember: async (id: string) => {
    const { data } = await api.patch<MemberResponse>(`/members/${id}/toggle`);
    return data;
  },
  deleteMember: async (id: string) => {
    await api.delete(`/members/${id}`);
  },
};

export const steamApi = {
  searchGames: async (query: string) => {
    const { data } = await api.get<SteamGameSearchResponse[]>('/steam/games', {
      params: { q: query },
    });
    return data;
  },
  getFriends: async (profileUrl?: string) => {
    const { data } = await api.get<SteamFriendResponse[]>('/steam/friends', {
      params: profileUrl && profileUrl.trim() ? { profileUrl: profileUrl.trim() } : undefined,
    });
    return data;
  },
  getFamilyPresence: async () => {
    const { data } = await api.get<SteamPresenceResponse[]>('/steam/presence');
    return data;
  },
  fetchGameCoverBlobUrl: async (coverUrl: string): Promise<string> => {
    const { data } = await api.get<Blob>('/steam/game-cover', {
      params: { url: coverUrl },
      responseType: 'blob',
    });
    return URL.createObjectURL(data);
  },
};

export const splitApi = {
  listSplits: async (status?: SplitStatus, memberId?: string) => {
    const { data } = await api.get<SplitResponse[]>('/splits', {
      params: {
        ...(status ? { status } : {}),
        ...(memberId ? { memberId } : {}),
      },
    });
    return data;
  },
  getSplit: async (id: string) => {
    const { data } = await api.get<SplitResponse>(`/splits/${id}`);
    return data;
  },
  createSplit: async (payload: CreateSplitRequest) => {
    const { data } = await api.post<SplitResponse>('/splits', payload);
    return data;
  },
  updateOpenSplit: async (id: string, payload: { gameTitle?: string; gameCoverUrl?: string; totalAmount?: number }) => {
    const { data } = await api.patch<SplitResponse>(`/splits/${id}`, payload);
    return data;
  },
  joinSplit: async (id: string) => {
    const { data } = await api.post<SplitResponse>(`/splits/${id}/join`);
    return data;
  },
  leaveSplit: async (id: string) => {
    const { data } = await api.delete<SplitResponse>(`/splits/${id}/leave`);
    return data;
  },
  closeSplit: async (id: string, payload?: CloseSplitRequest) => {
    const { data } = await api.post<SplitResponse>(`/splits/${id}/close`, payload || {});
    return data;
  },
  updateParticipantStatus: async (splitId: string, participantId: string, status: ParticipantStatus) => {
    const { data } = await api.patch<SplitResponse>(
      `/splits/${splitId}/participants/${participantId}/status`,
      { status }
    );
    return data;
  },
  deleteSplit: async (id: string) => {
    await api.delete(`/splits/${id}`);
  },
  getPublicSplit: async (shareToken: string) => {
    const { data } = await api.get<SplitResponse>(`/public/splits/${shareToken}`);
    return data;
  },
};
