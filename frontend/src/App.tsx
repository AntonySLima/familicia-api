import React, { useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import { ThemeProvider } from './context/ThemeContext';
import { Navbar } from './components/Navbar';
import { PixConfigModal } from './components/PixConfigModal';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { FamilySummaryPage } from './pages/FamilySummaryPage';
import { BudgetSimulatorPage } from './pages/BudgetSimulatorPage';
import { FamilyPage } from './pages/FamilyPage';
import { AdminConsolePage } from './pages/AdminConsolePage';
import { PublicSplitPage } from './pages/PublicSplitPage';
import { InvitePage } from './pages/InvitePage';

const ProtectedLayout: React.FC = () => {
  const { member, loading } = useAuth();
  const [pixConfigOpen, setPixConfigOpen] = useState(false);
  const location = useLocation();

  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-[#171a21] text-sm text-slate-400">
        Carregando Familicia...
      </div>
    );
  }

  if (!member) {
    const target = location.pathname.startsWith('/familia')
      ? `/login?familia=${encodeURIComponent(location.pathname)}`
      : '/login';
    return <Navigate to={target} replace />;
  }

  return (
    <div className="min-h-screen bg-[#171a21] text-slate-100">
      <Navbar onOpenPixConfig={() => setPixConfigOpen(true)} />
      <main>
        <Routes>
          <Route
            path="/"
            element={<DashboardPage onOpenPixConfig={() => setPixConfigOpen(true)} />}
          />
          <Route path="/resumo" element={<FamilySummaryPage />} />
          <Route path="/orcamento" element={<BudgetSimulatorPage />} />
          <Route
            path="/familia"
            element={<Navigate to={`/familia/${member.familyId}`} replace />}
          />
          <Route path="/familia/:familyId" element={<FamilyPage />} />
          <Route path="/admin" element={<AdminConsolePage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
      <PixConfigModal open={pixConfigOpen} onClose={() => setPixConfigOpen(false)} />
    </div>
  );
};

export const App: React.FC = () => {
  return (
    <ThemeProvider>
      <AuthProvider>
        <BrowserRouter>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/convite/:token" element={<InvitePage />} />
            <Route path="/cobranca/:shareToken" element={<PublicSplitPage />} />
            <Route path="/*" element={<ProtectedLayout />} />
          </Routes>
        </BrowserRouter>
      </AuthProvider>
    </ThemeProvider>
  );
};
