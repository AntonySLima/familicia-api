import React, { useEffect, useState } from 'react';
import { X, KeyRound, CheckCircle2, Eye, EyeOff, Lock } from 'lucide-react';
import { memberApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type { PixKeyType } from '../types/api';
import { extractErrorMessage } from '../utils/format';

interface PixConfigModalProps {
  open: boolean;
  onClose: () => void;
}

const PIX_KEY_OPTIONS: {
  type: PixKeyType;
  label: string;
  placeholder: string;
  hint: string;
}[] = [
  {
    type: 'CPF',
    label: 'CPF',
    placeholder: 'Ex: 123.456.789-01 ou 12345678901',
    hint: 'Informe os 11 dígitos válidos do seu CPF.',
  },
  {
    type: 'PHONE',
    label: 'Celular',
    placeholder: 'Ex: (11) 99999-9999',
    hint: 'Informe DDD (2 dígitos) + 9 dígitos do celular.',
  },
  {
    type: 'EMAIL',
    label: 'E-mail',
    placeholder: 'Ex: seuemail@dominio.com',
    hint: 'Informe um endereço de e-mail válido.',
  },
  {
    type: 'RANDOM',
    label: 'Aleatória',
    placeholder: 'Ex: 123e4567-e89b-12d3-a456-426614174000',
    hint: 'Chave aleatória EVP de 36 caracteres (formato UUID).',
  },
];

function isValidCpf(raw: string): boolean {
  if (!/^(\d{11}|\d{3}\.\d{3}\.\d{3}-\d{2})$/.test(raw)) {
    return false;
  }
  const digits = raw.replace(/\D/g, '');
  if (digits.length !== 11 || /^(\d)\1{10}$/.test(digits)) {
    return false;
  }
  let sum1 = 0;
  for (let i = 0; i < 9; i++) {
    sum1 += Number(digits[i]) * (10 - i);
  }
  let check1 = (sum1 * 10) % 11;
  if (check1 === 10) check1 = 0;
  if (check1 !== Number(digits[9])) return false;

  let sum2 = 0;
  for (let i = 0; i < 10; i++) {
    sum2 += Number(digits[i]) * (11 - i);
  }
  let check2 = (sum2 * 10) % 11;
  if (check2 === 10) check2 = 0;
  return check2 === Number(digits[10]);
}

function validatePixKeyByType(type: PixKeyType, rawValue: string): string | null {
  const value = rawValue.trim();
  if (!value) {
    return 'Informe a chave Pix.';
  }

  switch (type) {
    case 'CPF': {
      if (!isValidCpf(value)) {
        return 'O conteúdo preenchido não é um CPF válido (verifique os 11 números).';
      }
      return null;
    }
    case 'PHONE': {
      if (!/^[0-9+()\s-]+$/.test(value)) {
        return 'O conteúdo preenchido não é um número de celular válido.';
      }
      let digits = value.replace(/\D/g, '');
      if (digits.startsWith('55') && digits.length === 13) {
        digits = digits.slice(2);
      }
      if (digits.length !== 11) {
        return 'Celular inválido: informe DDD (2 dígitos) + 9 dígitos (ex: (11) 99999-9999).';
      }
      const ddd = Number(digits.slice(0, 2));
      if (ddd < 11 || ddd > 99 || digits[2] !== '9') {
        return 'Celular inválido: informe um DDD válido (11 a 99) e número iniciado por 9.';
      }
      return null;
    }
    case 'EMAIL': {
      if (
        value.length > 77 ||
        !/^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(value)
      ) {
        return 'O conteúdo preenchido não é um e-mail válido (ex: seuemail@dominio.com).';
      }
      return null;
    }
    case 'RANDOM': {
      if (
        !/^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/.test(
          value
        )
      ) {
        return 'Chave aleatória inválida: deve ter 36 caracteres no formato UUID (xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx).';
      }
      return null;
    }
  }
}

export const PixConfigModal: React.FC<PixConfigModalProps> = ({ open, onClose }) => {
  const { member, refreshMe, refreshMembers } = useAuth();
  const [pixKeyType, setPixKeyType] = useState<PixKeyType>('CPF');
  const [pixKey, setPixKey] = useState('');
  const [showPixKey, setShowPixKey] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [savedSuccess, setSavedSuccess] = useState(false);

  useEffect(() => {
    if (member && open) {
      setPixKeyType(member.pixKeyType || 'CPF');
      setPixKey('');
      setShowPixKey(false);
      setError(null);
      setSavedSuccess(false);
    }
  }, [member, open]);

  if (!open || !member) return null;

  const currentOption =
    PIX_KEY_OPTIONS.find((opt) => opt.type === pixKeyType) || PIX_KEY_OPTIONS[0];

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSavedSuccess(false);

    const validationError = validatePixKeyByType(pixKeyType, pixKey);
    if (validationError) {
      setError(validationError);
      return;
    }

    setSaving(true);
    try {
      await memberApi.updatePixConfig({
        pixKeyType,
        pixKey: pixKey.trim(),
      });
      await refreshMe();
      await refreshMembers();
      setSavedSuccess(true);
      setPixKey('');
      setTimeout(() => {
        onClose();
      }, 700);
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao salvar configuração Pix'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
      <div className="w-full max-w-md rounded-xl border border-slate-700 bg-[#1b2838] p-6 shadow-2xl">
        <div className="mb-4 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-[#2a475e] text-[#66c0f4]">
              <KeyRound className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">Configurar Minha Chave Pix</h2>
              <p className="text-xs text-slate-400">
                Armazenada com criptografia AES-256-GCM e oculta para sua segurança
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

        {member.pixConfigured && (
          <div className="mb-4 flex items-center justify-between rounded-lg border border-[#a4d007]/30 bg-[#a4d007]/10 px-3 py-2 text-xs text-[#a4d007]">
            <div className="flex items-center gap-2">
              <Lock className="h-3.5 w-3.5 shrink-0" />
              <span>Usuário com chave Pix cadastrada</span>
            </div>
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          {/* Seletor do Tipo de Chave Pix */}
          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-slate-300">
              Tipo de Chave Pix
            </label>
            <div className="grid grid-cols-4 gap-1.5">
              {PIX_KEY_OPTIONS.map((opt) => {
                const selected = pixKeyType === opt.type;
                return (
                  <button
                    key={opt.type}
                    type="button"
                    onClick={() => {
                      setPixKeyType(opt.type);
                      setError(null);
                    }}
                    className={`rounded-lg border px-2.5 py-2 text-xs font-bold transition ${
                      selected
                        ? 'border-[#66c0f4] bg-[#2a475e] text-[#66c0f4] shadow'
                        : 'border-slate-700 bg-[#171a21] text-slate-400 hover:border-slate-600 hover:text-slate-200'
                    }`}
                  >
                    {opt.label}
                  </button>
                );
              })}
            </div>
          </div>

          {/* Campo da Chave Pix Oculto com Botao Mostrar/Esconder */}
          <div>
            <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-300">
              Chave Pix ({currentOption.label})
            </label>
            <div className="relative">
              <input
                type={showPixKey ? 'text' : 'password'}
                required
                maxLength={150}
                autoComplete="off"
                value={pixKey}
                onChange={(e) => {
                  setPixKey(e.target.value);
                  if (error) setError(null);
                }}
                placeholder={currentOption.placeholder}
                className="w-full rounded-lg border border-slate-700 bg-[#171a21] py-2 pl-3.5 pr-10 text-sm text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
              />
              <button
                type="button"
                onClick={() => setShowPixKey((prev) => !prev)}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded p-1 text-slate-400 hover:text-white"
                title={showPixKey ? 'Esconder chave Pix' : 'Mostrar chave Pix'}
              >
                {showPixKey ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
            <p className="mt-1 text-[11px] text-slate-400">{currentOption.hint}</p>
          </div>

          <p className="text-[11px] text-slate-400">
            Sua chave Pix fica oculta e criptografada, sendo utilizada apenas para gerar o QR Code / Copia e Cola oficial nos rateios.
          </p>

          {error && (
            <div className="rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-300">
              {error}
            </div>
          )}

          {savedSuccess && (
            <div className="flex items-center gap-2 rounded-lg border border-[#a4d007]/40 bg-[#a4d007]/10 px-3 py-2 text-xs text-[#a4d007]">
              <CheckCircle2 className="h-4 w-4" />
              <span>Chave Pix validada e salva com sucesso!</span>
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
              disabled={saving}
              className="rounded-lg bg-[#66c0f4] px-4 py-2 text-xs font-bold text-[#171a21] transition hover:bg-[#66c0f4]/90 disabled:opacity-50"
            >
              {saving ? 'Salvando...' : 'Salvar Chave Pix'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
