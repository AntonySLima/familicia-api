import React, { useCallback, useEffect, useState } from 'react';
import {
  X,
  ThumbsUp,
  ThumbsDown,
  MessageCircle,
  Send,
  Trash2,
  Loader2,
  AlertTriangle,
} from 'lucide-react';
import { splitApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type {
  CommentSentiment,
  SplitCommentResponse,
  SplitResponse,
  VoteType,
} from '../types/api';
import { extractErrorMessage, formatRelativeTime, getInitials } from '../utils/format';

interface SuggestionCommentsModalProps {
  split: SplitResponse | null;
  onClose: () => void;
  onSplitUpdated: (updatedSplit: SplitResponse) => void;
  onSplitCancelled?: (cancelledSplit: SplitResponse) => void;
}

export const SuggestionCommentsModal: React.FC<SuggestionCommentsModalProps> = ({
  split,
  onClose,
  onSplitUpdated,
  onSplitCancelled,
}) => {
  const { member } = useAuth();
  const [comments, setComments] = useState<SplitCommentResponse[]>([]);
  const [loadingComments, setLoadingComments] = useState(false);
  const [content, setContent] = useState('');
  const [sentiment, setSentiment] = useState<CommentSentiment>('NEUTRAL');
  const [submitting, setSubmitting] = useState(false);
  const [voting, setVoting] = useState(false);
  const [deletingCommentId, setDeletingCommentId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const loadComments = useCallback(async (splitId: string) => {
    setLoadingComments(true);
    setError(null);
    try {
      const data = await splitApi.listComments(splitId);
      setComments(data);
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao carregar comentários'));
    } finally {
      setLoadingComments(false);
    }
  }, []);

  useEffect(() => {
    if (split) {
      setContent('');
      setSentiment('NEUTRAL');
      void loadComments(split.id);
    } else {
      setComments([]);
      setError(null);
    }
  }, [split?.id, loadComments]);

  if (!split) return null;

  const isOpen = split.status === 'OPEN';
  const isCreator = member?.id === split.createdBy.id;
  const summary = split.voteSummary;

  const handleToggleVote = async (voteType: VoteType) => {
    if (!isOpen || isCreator || voting) return;
    setVoting(true);
    setError(null);
    try {
      const updated =
        summary.myVote === voteType
          ? await splitApi.removeVote(split.id)
          : await splitApi.voteSplit(split.id, voteType);
      onSplitUpdated(updated);
      if (updated.status === 'CANCELLED') {
        onSplitCancelled?.(updated);
        onClose();
      }
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao registrar voto'));
    } finally {
      setVoting(false);
    }
  };

  const handleSubmitComment = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = content.trim();
    if (!trimmed || !isOpen || submitting) return;

    setSubmitting(true);
    setError(null);
    try {
      const targetSentiment: CommentSentiment = isCreator ? 'NEUTRAL' : sentiment;
      const result = await splitApi.addComment(split.id, trimmed, targetSentiment);
      setComments((prev) => [...prev, result.comment]);
      setContent('');
      setSentiment('NEUTRAL');
      onSplitUpdated(result.split);
      if (result.split.status === 'CANCELLED') {
        onSplitCancelled?.(result.split);
        onClose();
      }
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao enviar comentário'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleDeleteComment = async (commentId: string) => {
    if (deletingCommentId) return;
    setDeletingCommentId(commentId);
    setError(null);
    try {
      await splitApi.deleteComment(split.id, commentId);
      setComments((prev) => prev.filter((c) => c.id !== commentId));
      onSplitUpdated({
        ...split,
        voteSummary: {
          ...summary,
          commentCount: Math.max(0, summary.commentCount - 1),
        },
      });
    } catch (err) {
      setError(extractErrorMessage(err, 'Erro ao excluir comentário'));
    } finally {
      setDeletingCommentId(null);
    }
  };

  const willTriggerRemoval =
    !isCreator &&
    isOpen &&
    sentiment === 'REJECT' &&
    summary.myVote !== 'REJECT' &&
    summary.rejectionsRequiredToCancel > 0 &&
    summary.rejectCount + 1 >= summary.rejectionsRequiredToCancel;

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4 backdrop-blur-sm">
      <div className="flex max-h-[90vh] w-full max-w-lg flex-col overflow-hidden rounded-2xl border border-slate-700 bg-[#1b2838] shadow-2xl">
        {/* Cabecalho */}
        <div className="flex items-center justify-between gap-3 border-b border-slate-800 px-5 py-4">
          <div className="flex min-w-0 items-center gap-3">
            {split.gameCoverUrl ? (
              <img
                src={split.gameCoverUrl}
                alt={split.gameTitle}
                className="h-11 w-16 shrink-0 rounded-lg object-cover border border-slate-700"
              />
            ) : (
              <div className="flex h-11 w-16 shrink-0 items-center justify-center rounded-lg border border-slate-700 bg-[#171a21] text-xs font-bold text-slate-400">
                <MessageCircle className="h-5 w-5" />
              </div>
            )}
            <div className="min-w-0">
              <h2 className="truncate text-sm font-extrabold text-white">{split.gameTitle}</h2>
              <p className="text-[11px] text-slate-400">
                Sugerido por <strong>{split.createdBy.personaName}</strong>
              </p>
            </div>
          </div>

          <button
            type="button"
            onClick={onClose}
            className="rounded-lg p-1.5 text-slate-400 transition hover:bg-slate-800 hover:text-white"
            aria-label="Fechar comentários"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Painel de Votacao */}
        {isOpen && (
          <div className="border-b border-slate-800 bg-[#171a21] px-5 py-3.5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              {isCreator ? (
                <div className="flex flex-wrap items-center gap-2 text-xs text-slate-300">
                  <span className="inline-flex items-center gap-1 rounded-lg border border-slate-700 bg-[#1b2838] px-2.5 py-1 font-semibold text-[#a4d007]">
                    <ThumbsUp className="h-3.5 w-3.5" />
                    {summary.approveCount}
                  </span>
                  <span className="inline-flex items-center gap-1 rounded-lg border border-slate-700 bg-[#1b2838] px-2.5 py-1 font-semibold text-red-400">
                    <ThumbsDown className="h-3.5 w-3.5" />
                    {summary.rejectCount}
                    {summary.rejectionsRequiredToCancel > 0 && `/${summary.rejectionsRequiredToCancel}`}
                  </span>
                  <span className="text-[11px] text-slate-400">
                    Você sugeriu este jogo (pode comentar, não vota).
                  </span>
                </div>
              ) : (
                <>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      disabled={voting}
                      onClick={() => handleToggleVote('APPROVE')}
                      className={`inline-flex items-center gap-1.5 rounded-xl border px-3 py-1.5 text-xs font-bold transition ${
                        summary.myVote === 'APPROVE'
                          ? 'border-[#a4d007]/60 bg-[#a4d007]/15 text-[#a4d007]'
                          : 'border-slate-700 bg-[#1b2838] text-slate-300 hover:border-[#a4d007]/50 hover:text-[#a4d007]'
                      }`}
                    >
                      <ThumbsUp className="h-3.5 w-3.5" />
                      <span>Aprovar ({summary.approveCount})</span>
                    </button>

                    <button
                      type="button"
                      disabled={voting}
                      onClick={() => handleToggleVote('REJECT')}
                      className={`inline-flex items-center gap-1.5 rounded-xl border px-3 py-1.5 text-xs font-bold transition ${
                        summary.myVote === 'REJECT'
                          ? 'border-red-500/60 bg-red-500/15 text-red-400'
                          : 'border-slate-700 bg-[#1b2838] text-slate-300 hover:border-red-500/50 hover:text-red-400'
                      }`}
                    >
                      <ThumbsDown className="h-3.5 w-3.5" />
                      <span>
                        Reprovar ({summary.rejectCount}
                        {summary.rejectionsRequiredToCancel > 0
                          ? `/${summary.rejectionsRequiredToCancel}`
                          : ''}
                        )
                      </span>
                    </button>
                  </div>

                  {summary.rejectionsRequiredToCancel > 0 && (
                    <span className="text-[11px] text-slate-400">
                      Remove com {summary.rejectionsRequiredToCancel} de {summary.eligibleVotersCount} votos
                    </span>
                  )}
                </>
              )}
            </div>

            {(summary.approvers.length > 0 || summary.rejectors.length > 0) && (
              <div className="mt-2.5 flex flex-wrap gap-x-4 gap-y-1 text-[11px] text-slate-400">
                {summary.approvers.length > 0 && (
                  <span>
                    <strong className="text-[#a4d007]">Aprovaram:</strong>{' '}
                    {summary.approvers.map((m) => m.personaName).join(', ')}
                  </span>
                )}
                {summary.rejectors.length > 0 && (
                  <span>
                    <strong className="text-red-400">Votaram p/ remover:</strong>{' '}
                    {summary.rejectors.map((m) => m.personaName).join(', ')}
                  </span>
                )}
              </div>
            )}
          </div>
        )}

        {/* Feed de Comentarios estilo Instagram */}
        <div className="flex-1 space-y-3 overflow-y-auto px-5 py-4">
          {split.description && (
            <div className="flex items-start gap-3 rounded-xl border border-slate-700/80 bg-[#171a21] p-3">
              {split.createdBy.avatarUrl ? (
                <img
                  src={split.createdBy.avatarUrl}
                  alt={split.createdBy.personaName}
                  className="h-8 w-8 shrink-0 rounded-full object-cover border border-slate-700"
                />
              ) : (
                <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-[#2a475e] text-[11px] font-bold text-[#66c0f4]">
                  {getInitials(split.createdBy.personaName)}
                </div>
              )}
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-1.5">
                  <span className="text-xs font-bold text-white">
                    {split.createdBy.personaName}
                  </span>
                  <span className="rounded-full bg-[#2a475e] px-2 py-0.5 text-[10px] font-bold text-[#66c0f4]">
                    Sugestão
                  </span>
                </div>
                <p className="mt-1 whitespace-pre-wrap break-words text-xs leading-relaxed text-slate-200">
                  {split.description}
                </p>
              </div>
            </div>
          )}

          {loadingComments ? (
            <div className="flex items-center justify-center gap-2 py-10 text-xs text-slate-400">
              <Loader2 className="h-4 w-4 animate-spin" />
              <span>Carregando comentários...</span>
            </div>
          ) : comments.length === 0 ? (
            <div className="rounded-xl border border-dashed border-slate-800 bg-[#171a21]/50 py-10 text-center">
              <MessageCircle className="mx-auto mb-2 h-6 w-6 text-slate-500" />
              <p className="text-xs font-semibold text-slate-300">Nenhum comentário ainda</p>
              <p className="mt-0.5 text-[11px] text-slate-400">
                {isOpen
                  ? 'Seja o primeiro a opinar sobre esta sugestão!'
                  : 'Esta sugestão não recebeu comentários.'}
              </p>
            </div>
          ) : (
            comments.map((comment) => {
              const canDeleteComment =
                comment.member.id === member?.id || member?.role === 'ADMIN';

              return (
                <div
                  key={comment.id}
                  className="flex items-start gap-3 rounded-xl border border-slate-800 bg-[#171a21] p-3"
                >
                  {comment.member.avatarUrl ? (
                    <img
                      src={comment.member.avatarUrl}
                      alt={comment.member.personaName}
                      className="h-8 w-8 shrink-0 rounded-full object-cover border border-slate-700"
                    />
                  ) : (
                    <div className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-[#2a475e] text-[11px] font-bold text-[#66c0f4]">
                      {getInitials(comment.member.personaName)}
                    </div>
                  )}

                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex flex-wrap items-center gap-1.5">
                        <span className="text-xs font-bold text-white">
                          {comment.member.personaName}
                        </span>
                        {comment.sentiment === 'APPROVE' && (
                          <span className="inline-flex items-center gap-1 rounded-full bg-[#a4d007]/15 px-2 py-0.5 text-[10px] font-bold text-[#a4d007]">
                            <ThumbsUp className="h-2.5 w-2.5" />
                            Aprovou
                          </span>
                        )}
                        {comment.sentiment === 'REJECT' && (
                          <span className="inline-flex items-center gap-1 rounded-full bg-red-500/15 px-2 py-0.5 text-[10px] font-bold text-red-400">
                            <ThumbsDown className="h-2.5 w-2.5" />
                            Votou para remover
                          </span>
                        )}
                        <span className="text-[10px] text-slate-400">
                          {formatRelativeTime(comment.createdAt)}
                        </span>
                      </div>

                      {canDeleteComment && (
                        <button
                          type="button"
                          disabled={deletingCommentId === comment.id}
                          onClick={() => handleDeleteComment(comment.id)}
                          className="rounded p-1 text-slate-400 transition hover:text-red-400 disabled:opacity-40"
                          title="Excluir comentário"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>

                    <p className="mt-1 whitespace-pre-wrap break-words text-xs leading-relaxed text-slate-200">
                      {comment.content}
                    </p>
                  </div>
                </div>
              );
            })
          )}
        </div>

        {/* Rodape: Formulario de Comentario */}
        <div className="border-t border-slate-800 bg-[#171a21] px-5 py-3.5">
          {error && (
            <div className="mb-3 rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-300">
              {error}
            </div>
          )}

          {isOpen ? (
            <form onSubmit={handleSubmitComment} className="space-y-2.5">
              {!isCreator && (
                <div className="flex flex-wrap items-center gap-1.5">
                  <span className="mr-1 text-[11px] font-semibold text-slate-400">
                    Junto com o comentário:
                  </span>
                  <button
                    type="button"
                    onClick={() => setSentiment('NEUTRAL')}
                    className={`rounded-full px-2.5 py-1 text-[11px] font-semibold transition ${
                      sentiment === 'NEUTRAL'
                        ? 'bg-[#2a475e] text-white border border-slate-600'
                        : 'border border-slate-800 bg-[#1b2838] text-slate-400 hover:text-slate-200'
                    }`}
                  >
                    Apenas comentar
                  </button>
                  <button
                    type="button"
                    onClick={() => setSentiment('APPROVE')}
                    className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-[11px] font-semibold transition ${
                      sentiment === 'APPROVE'
                        ? 'border border-[#a4d007]/60 bg-[#a4d007]/15 text-[#a4d007]'
                        : 'border border-slate-800 bg-[#1b2838] text-slate-400 hover:text-[#a4d007]'
                    }`}
                  >
                    <ThumbsUp className="h-3 w-3" />
                    Aprovar
                  </button>
                  <button
                    type="button"
                    onClick={() => setSentiment('REJECT')}
                    className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-[11px] font-semibold transition ${
                      sentiment === 'REJECT'
                        ? 'border border-red-500/60 bg-red-500/15 text-red-400'
                        : 'border border-slate-800 bg-[#1b2838] text-slate-400 hover:text-red-400'
                    }`}
                  >
                    <ThumbsDown className="h-3 w-3" />
                    Reprovar
                  </button>
                </div>
              )}

              {willTriggerRemoval && (
                <div className="flex items-center gap-2 rounded-lg border border-amber-500/40 bg-amber-500/10 px-3 py-1.5 text-[11px] text-amber-300">
                  <AlertTriangle className="h-3.5 w-3.5 shrink-0" />
                  <span>
                    Este voto atingirá a maioria e removerá a sugestão automaticamente.
                  </span>
                </div>
              )}

              <div className="flex items-center gap-2">
                <input
                  type="text"
                  maxLength={500}
                  value={content}
                  onChange={(e) => setContent(e.target.value)}
                  placeholder="Escreva um comentário sobre a sugestão..."
                  className="flex-1 rounded-xl border border-slate-700 bg-[#1b2838] px-3.5 py-2 text-xs text-white placeholder-slate-500 focus:border-[#66c0f4] focus:outline-none"
                />
                <button
                  type="submit"
                  disabled={submitting || !content.trim()}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-[#66c0f4] px-3.5 py-2 text-xs font-extrabold text-[#171a21] transition hover:bg-[#66c0f4]/90 disabled:opacity-40"
                >
                  {submitting ? (
                    <Loader2 className="h-3.5 w-3.5 animate-spin" />
                  ) : (
                    <Send className="h-3.5 w-3.5" />
                  )}
                  <span>Enviar</span>
                </button>
              </div>
            </form>
          ) : (
            <p className="text-center text-xs text-slate-400">
              Rateio fechado — comentários em modo somente leitura.
            </p>
          )}
        </div>
      </div>
    </div>
  );
};
