import React, { createContext, useContext, useEffect, useState } from 'react';
import { memberApi, tokenStorage } from '../api/client';
import type { MemberResponse } from '../types/api';

interface AuthContextValue {
  member: MemberResponse | null;
  allMembers: MemberResponse[];
  loading: boolean;
  loginWithToken: (token: string) => Promise<void>;
  refreshMe: () => Promise<void>;
  refreshMembers: () => Promise<void>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [member, setMember] = useState<MemberResponse | null>(null);
  const [allMembers, setAllMembers] = useState<MemberResponse[]>([]);
  const [loading, setLoading] = useState<boolean>(true);

  const refreshMembers = async () => {
    try {
      const list = await memberApi.listMembers();
      setAllMembers(list);
    } catch {
      // ignora se nao autenticado
    }
  };

  const refreshMe = async () => {
    const token = tokenStorage.get();
    if (!token) {
      setMember(null);
      setLoading(false);
      return;
    }
    try {
      const me = await memberApi.getMe();
      setMember(me);
      await refreshMembers();
    } catch {
      tokenStorage.clear();
      setMember(null);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void refreshMe();
  }, []);

  const loginWithToken = async (token: string) => {
    tokenStorage.set(token);
    await refreshMe();
  };

  const logout = () => {
    tokenStorage.clear();
    setMember(null);
  };

  return (
    <AuthContext.Provider
      value={{
        member,
        allMembers,
        loading,
        loginWithToken,
        refreshMe,
        refreshMembers,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth deve ser utilizado dentro de um AuthProvider');
  }
  return ctx;
}
