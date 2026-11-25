export type MemberRole = 'ADMIN' | 'MEMBER';
export type PixKeyType = 'CPF' | 'PHONE' | 'EMAIL' | 'RANDOM';
export type SplitStatus = 'OPEN' | 'AWAITING_PAYMENT' | 'COMPLETED' | 'CANCELLED';
export type ParticipantStatus = 'JOINED' | 'PENDING' | 'PAID';
export type PayoutStatus = 'NOT_APPLICABLE' | 'PENDING' | 'COMPLETED' | 'FAILED';
export type RefundStatus = 'NOT_APPLICABLE' | 'COMPLETED' | 'FAILED';
export type VoteType = 'APPROVE' | 'REJECT';
export type CommentSentiment = 'APPROVE' | 'REJECT' | 'NEUTRAL';

export interface MemberResponse {
  id: string;
  familyId: string;
  familyName: string;
  familyAvatarUrl: string | null;
  steamId: string;
  personaName: string;
  avatarUrl: string | null;
  role: MemberRole;
  pixKeyType: PixKeyType | null;
  maskedPixKey: string | null;
  pixMerchantName: string | null;
  pixMerchantCity: string | null;
  pixConfigured: boolean;
  steamApiKeyConfigured: boolean;
  maskedSteamApiKey: string | null;
  active: boolean;
  createdAt: string;
}

export interface MemberSummaryResponse {
  id: string;
  steamId: string;
  personaName: string;
  avatarUrl: string | null;
  pixConfigured: boolean;
}

export interface PaymentConfigResponse {
  asaasEnabled: boolean;
  pixInFee: number;
  pixOutFee: number;
  autoPayoutEnabled: boolean;
}

export interface ParticipantResponse {
  id: string;
  member: MemberSummaryResponse;
  amountOwed: number;
  pixFeeShare: number | null;
  pixPayload: string | null;
  txId: string | null;
  asaasQrCodeId: string | null;
  status: ParticipantStatus;
  paidAt: string | null;
  refundStatus: RefundStatus;
  refundedAt: string | null;
  refundErrorMessage: string | null;
}

export interface SplitVoteSummary {
  approveCount: number;
  rejectCount: number;
  eligibleVotersCount: number;
  rejectionsRequiredToCancel: number;
  myVote: VoteType | null;
  commentCount: number;
  approvers: MemberSummaryResponse[];
  rejectors: MemberSummaryResponse[];
}

export interface SplitCommentResponse {
  id: string;
  splitId: string;
  member: MemberSummaryResponse;
  sentiment: CommentSentiment;
  content: string;
  createdAt: string;
}

export interface AddCommentResponse {
  comment: SplitCommentResponse;
  split: SplitResponse;
}

export interface SplitResponse {
  id: string;
  shareToken: string;
  steamAppId: number | null;
  gameTitle: string;
  gameCoverUrl: string | null;
  description: string | null;
  totalAmount: number;
  totalPaid: number;
  totalPending: number;
  status: SplitStatus;
  asaasManaged: boolean;
  pixFeeTotal: number | null;
  payoutAmount: number | null;
  payoutStatus: PayoutStatus;
  payoutCompletedAt: string | null;
  payoutErrorMessage: string | null;
  paymentDeadlineMinutes: number;
  closedAt: string | null;
  paymentDeadlineAt: string | null;
  expiredAt: string | null;
  purchaseDate: string | null;
  createdAt: string;
  createdBy: MemberSummaryResponse;
  buyer: MemberSummaryResponse | null;
  participants: ParticipantResponse[];
  voteSummary: SplitVoteSummary;
}

export interface PublicMemberSummaryResponse {
  id: string;
  personaName: string;
  avatarUrl: string | null;
}

export interface PublicParticipantResponse {
  id: string;
  member: PublicMemberSummaryResponse;
  amountOwed: number;
  pixFeeShare: number | null;
  pixPayload: string | null;
  txId: string | null;
  status: ParticipantStatus;
  paidAt: string | null;
}

export interface PublicSplitResponse {
  id: string;
  shareToken: string;
  steamAppId: number | null;
  gameTitle: string;
  gameCoverUrl: string | null;
  description: string | null;
  totalAmount: number;
  totalPaid: number;
  totalPending: number;
  status: SplitStatus;
  asaasManaged: boolean;
  pixFeeTotal: number | null;
  paymentDeadlineAt: string | null;
  expiredAt: string | null;
  purchaseDate: string | null;
  createdAt: string;
  buyer: PublicMemberSummaryResponse | null;
  participants: PublicParticipantResponse[];
}

export interface AuthTokenResponse {
  token: string;
  member: MemberResponse;
}

export interface SteamGameSearchResponse {
  appId: number;
  title: string;
  coverUrl: string;
  currentPrice: number;
  currency: string;
}

export interface SteamFriendResponse {
  steamId: string;
  personaName: string;
  avatarUrl: string | null;
  profileUrl: string | null;
  alreadyInFamily: boolean;
}

export interface InviteResponse {
  id: string;
  token: string;
  used: boolean;
  createdAt: string;
  usedAt: string | null;
  createdBy: MemberSummaryResponse;
  usedBy: MemberSummaryResponse | null;
}

export interface PublicInviteInfoResponse {
  token: string;
  used: boolean;
  inviterName: string;
  inviterAvatarUrl: string | null;
  usedByName: string | null;
  usedAt: string | null;
  activeFamilyMembers: number;
  maxFamilyMembers: number;
}

export interface CreateSplitRequest {
  steamAppId?: number | null;
  gameTitle: string;
  gameCoverUrl?: string | null;
  totalAmount: number;
  participantMemberIds?: string[];
  description?: string | null;
  paymentDeadlineMinutes?: number;
}

export interface CloseSplitRequest {
  buyerId?: string;
  finalTotalAmount?: number;
  purchaseDate?: string;
  paymentDeadlineMinutes?: number;
}

export interface PixConfigRequest {
  pixKeyType: PixKeyType;
  pixKey: string;
  pixMerchantName?: string;
  pixMerchantCity?: string;
}

export type SteamPresenceStatus =
  | 'IN_GAME'
  | 'ONLINE'
  | 'BUSY'
  | 'AWAY'
  | 'SNOOZE'
  | 'OFFLINE'
  | 'UNKNOWN';

export interface SteamPresenceResponse {
  memberId: string;
  steamId: string;
  status: SteamPresenceStatus;
  statusLabel: string;
  gameAppId: number | null;
  gameName: string | null;
  gameCoverUrl: string | null;
  gameStoreUrl: string | null;
  lastLogoffEpochSeconds: number | null;
}
