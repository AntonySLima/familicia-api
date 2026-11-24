import React, { useEffect, useState } from 'react';
import { X, Camera, Upload, Trash2, Loader2, Image as ImageIcon } from 'lucide-react';
import { memberApi } from '../api/client';
import { extractErrorMessage } from '../utils/format';

interface FamilyAvatarModalProps {
  open: boolean;
  currentAvatarUrl: string | null;
  familyName: string;
  onClose: () => void;
  onSaved: () => Promise<void> | void;
}

const MAX_DATA_URL_LENGTH = 55000;

function renderCroppedSquareDataUrl(img: HTMLImageElement, size: number, quality: number): string {
  const canvas = document.createElement('canvas');
  canvas.width = size;
  canvas.height = size;
  const ctx = canvas.getContext('2d');
  if (!ctx) {
    throw new Error('Não foi possível processar a imagem no navegador');
  }

  const side = Math.min(img.width, img.height);
  const sx = Math.max(0, (img.width - side) / 2);
  const sy = Math.max(0, (img.height - side) / 2);
  ctx.drawImage(img, sx, sy, side, side, 0, 0, size, size);
  return canvas.toDataURL('image/jpeg', quality);
}

async function compressImageFile(file: File): Promise<string> {
  const objectUrl = URL.createObjectURL(file);
  try {
    const img = await new Promise<HTMLImageElement>((resolve, reject) => {
      const image = new Image();
      image.onload = () => resolve(image);
      image.onerror = () => reject(new Error('Arquivo de imagem inválido ou corrompido'));
      image.src = objectUrl;
    });

    let dataUrl = renderCroppedSquareDataUrl(img, 256, 0.82);
    if (dataUrl.length > MAX_DATA_URL_LENGTH) {
      dataUrl = renderCroppedSquareDataUrl(img, 192, 0.72);
    }
    if (dataUrl.length > 60000) {
      throw new Error('A imagem ainda ficou muito grande após compressão. Tente outra foto.');
    }
    return dataUrl;
  } finally {
    URL.revokeObjectURL(objectUrl);
  }
}

export const FamilyAvatarModal: React.FC<FamilyAvatarModalProps> = ({
  open,
  currentAvatarUrl,
  familyName,
  onClose,
  onSaved,
}) => {
  const [avatarUrl, setAvatarUrl] = useState(currentAvatarUrl ?? '');
  const [processingFile, setProcessingFile] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (open) {
      setAvatarUrl(currentAvatarUrl ?? '');
      setError(null);
    }
  }, [open, currentAvatarUrl]);

  if (!open) return null;

  const trimmedPreview = avatarUrl.trim();
  const hasPreview = trimmedPreview.length > 0;

  const handleFileChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;

    setError(null);
    setProcessingFile(true);
    try {
      const compressed = await compressImageFile(file);
      setAvatarUrl(compressed);
    } catch (err) {
      setError(extractErrorMessage(err, 'Não foi possível processar a imagem selecionada'));
    } finally {
      setProcessingFile(false);
    }
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError(null);
    try {
      await memberApi.updateFamilyAvatar(trimmedPreview || null);
      await onSaved();
      onClose();
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao atualizar foto de perfil da família'));
    } finally {
      setSaving(false);
    }
  };

  const handleRemove = async () => {
    setSaving(true);
    setError(null);
    try {
      await memberApi.updateFamilyAvatar(null);
      await onSaved();
      onClose();
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao remover foto de perfil da família'));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
      <div className="w-full max-w-md rounded-2xl border border-slate-700 bg-[#1b2838] p-6 shadow-2xl">
        <div className="mb-4 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-[#2a475e] text-[#66c0f4]">
              <Camera className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-base font-bold text-white">Foto de Perfil da Família</h2>
              <p className="text-xs text-slate-400">{familyName}</p>
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-800 hover:text-white"
            aria-label="Fechar"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSave} className="space-y-4">
          {/* Preview + Upload */}
          <div className="flex items-center gap-4 rounded-xl border border-slate-800 bg-[#171a21] p-4">
            {hasPreview ? (
              <img
                src={trimmedPreview}
                alt={familyName}
                className="h-20 w-20 shrink-0 rounded-2xl border border-slate-700 object-cover shadow"
              />
            ) : (
              <div className="flex h-20 w-20 shrink-0 items-center justify-center rounded-2xl border border-slate-700 bg-[#1b2838] text-slate-500">
                <ImageIcon className="h-8 w-8" />
              </div>
            )}

            <div className="flex flex-1 flex-col gap-2">
              <label className="inline-flex cursor-pointer items-center justify-center gap-1.5 rounded-lg bg-[#66c0f4] px-3 py-2 text-xs font-extrabold text-[#171a21] transition hover:bg-[#66c0f4]/90">
                {processingFile ? (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" />
                ) : (
                  <Upload className="h-3.5 w-3.5" />
                )}
                <span>{processingFile ? 'Processando...' : 'Enviar do dispositivo'}</span>
                <input
                  type="file"
                  accept="image/png,image/jpeg,image/webp,image/gif"
                  onChange={handleFileChange}
                  disabled={processingFile || saving}
                  className="hidden"
                />
              </label>

              {hasPreview && (
                <button
                  type="button"
                  disabled={saving}
                  onClick={handleRemove}
                  className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-red-500/40 px-3 py-1.5 text-xs font-semibold text-red-400 transition hover:bg-red-500/10 disabled:opacity-50"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  <span>Remover foto</span>
                </button>
              )}
            </div>
          </div>

          {/* URL externa opcional */}
          <div>
            <label className="mb-1 block text-xs font-semibold uppercase tracking-wider text-slate-300">
              Ou cole a URL da imagem
            </label>
            <input
              type="text"
              value={avatarUrl.startsWith('data:image/') ? '' : avatarUrl}
              onChange={(e) => setAvatarUrl(e.target.value)}
              placeholder="https://exemplo.com/foto-da-familia.png"
              className="w-full rounded-lg border border-slate-700 bg-[#171a21] px-3 py-2 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
            />
            {avatarUrl.startsWith('data:image/') && (
              <p className="mt-1 text-[11px] text-[#a4d007]">
                Imagem carregada e otimizada para a família.
              </p>
            )}
          </div>

          {error && (
            <div className="rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-300">
              {error}
            </div>
          )}

          <div className="flex justify-end gap-2 pt-1">
            <button
              type="button"
              onClick={onClose}
              disabled={saving}
              className="rounded-lg border border-slate-700 px-4 py-2 text-xs font-semibold text-slate-300 hover:bg-slate-800"
            >
              Cancelar
            </button>
            <button
              type="submit"
              disabled={saving || processingFile}
              className="rounded-lg bg-[#66c0f4] px-4 py-2 text-xs font-extrabold text-[#171a21] transition hover:bg-[#66c0f4]/90 disabled:opacity-50"
            >
              {saving ? 'Salvando...' : 'Salvar foto'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
