export type ConversationStatus = 'ACTIVE' | 'RESOLVED';
export type OwnerType = 'AI' | 'HUMAN';
export type MessageSender = 'CUSTOMER' | 'AI' | 'HUMAN';

export type BusinessAction =
  | 'SCHEDULE_REATTEMPT'
  | 'UPDATE_ADDRESS'
  | 'SWITCH_TO_PREPAID'
  | 'CONFIRM_RTO'
  | 'OPT_OUT';

export type NdrReasonCode =
  | 'CUSTOMER_NOT_REACHABLE'
  | 'FUTURE_DELIVERY_REQUESTED'
  | 'COD_NOT_READY'
  | 'ADDRESS_ISSUE'
  | 'CUSTOMER_REFUSED';

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface SystemStatus {
  service: string;
  phase: string;
  status: string;
}

export interface AgentHealth {
  status: string;
}

export interface ConversationResponse {
  id: string;
  awb: string;
  language: string | null;
  status: ConversationStatus | string;
  ownerType: OwnerType | string;
  reminderSent: boolean;
  customerOptedOut: boolean;
  startedAt: string;
  resolvedAt: string | null;
}

export interface MessageResponse {
  id: string;
  sender: MessageSender | string;
  content: string;
  language: string | null;
  createdAt: string;
}

export interface TimelineEventResponse {
  id: string;
  eventType: string;
  actorType: string;
  description: string | null;
  metadata: Record<string, unknown> | null;
  createdAt: string;
}

export interface WritebackResponse {
  operationId: string;
  awb: string;
  operationType: string;
  status: string;
  attemptCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface WritebackDetailResponse {
  id: string;
  awb: string;
  operationType: string;
  status: string;
  idempotencyKey: string;
  attemptCount: number;
  requestPayload: Record<string, unknown> | null;
  lastError: string | null;
  nextRetryAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface OpsConversationSummary {
  id: string;
  awb: string;
  brandName: string | null;
  customerName: string | null;
  maskedPhone: string | null;
  city: string | null;
  pincode: string | null;
  reasonCode: string | null;
  courierRemark: string | null;
  attemptNo: number | null;
  paymentMode: string | null;
  codAmount: number | null;
  shipmentStatus: string;
  language: string | null;
  status: string;
  ownerType: string;
  reminderSent: boolean;
  customerOptedOut: boolean;
  messageCount: number;
  lastMessageSender: string | null;
  lastMessagePreview: string | null;
  lastMessageAt: string | null;
  latestOutcome: string | null;
  latestOutcomeStatus: string | null;
  startedAt: string;
  resolvedAt: string | null;
}

export interface OpsNdrSummary {
  id: string;
  tmsNdrId: string;
  awb: string;
  brandName: string | null;
  customerName: string | null;
  maskedPhone: string | null;
  city: string | null;
  pincode: string | null;
  reasonCode: string;
  courierRemark: string | null;
  attemptNo: number | null;
  attemptedAt: string | null;
  sourceStatus: string;
  processingStatus: string;
  preferredLanguage: string | null;
  paymentMode: string | null;
  codAmount: number | null;
  shipmentStatus: string;
  customerOptedOut: boolean;
  conversationId: string | null;
  conversationStatus: string | null;
  conversationOwnerType: string | null;
}

export interface OpsMetricsResponse {
  totalNdrs: number;
  openNdrs: number;
  totalShipments: number;
  contacted: number;
  activeConversations: number;
  resolvedConversations: number;
  humanTakeoverCount: number;
  optedOutCount: number;
  reminderSentCount: number;
  rescuedCount: number;
  rtoCount: number;
  failedWritebacks: number;
  contactRatePercent: number;
  resolutionRatePercent: number;
  rescuedPercent: number;
  medianTimeToResolveMinutes: number | null;
  avgTimeToResolveMinutes: number | null;
  estimatedRtoSavingsInr: number;
  estimatedCostPerRescuedInr: number;
  rtoSavingsPerShipmentInr: number;
  byReasonCode: Record<string, number>;
  byLanguage: Record<string, number>;
  byBrand: Record<string, number>;
  byOutcome: Record<string, number>;
}

export interface ShipmentDetailResponse {
  id: string;
  awb: string;
  brandName: string | null;
  brandTone: string | null;
  customerName: string | null;
  maskedPhone: string | null;
  preferredLanguage: string | null;
  addressLine1: string | null;
  landmark: string | null;
  city: string | null;
  pincode: string | null;
  paymentMode: string | null;
  codAmount: number | null;
  shipmentStatus: string;
  customerOptedOut: boolean;
  latestNdrId: string | null;
  tmsNdrId: string | null;
  reasonCode: string | null;
  courierRemark: string | null;
  attemptNo: number | null;
  attemptedAt: string | null;
  ndrSourceStatus: string | null;
  latestConversation: ConversationResponse | null;
  writebacks: WritebackDetailResponse[];
}

export interface PincodeValidationResult {
  valid: boolean;
  serviceable: boolean;
  code: string;
  message: string;
}

export interface BrandResponse {
  id: string;
  name: string;
  tone: 'friendly' | 'formal' | 'concise' | string;
  active: boolean;
  ndrCount: number;
  conversationCount: number;
  rescuedCount: number;
}

export interface NdrActionRequest {
  action: BusinessAction;
  customerConfirmed: boolean;
  deliveryDate?: string | null;
  deliverySlot?: 'morning' | 'afternoon' | 'evening' | null;
  addressLine1?: string | null;
  landmark?: string | null;
  city?: string | null;
  pincode?: string | null;
  rtoReason?: string | null;
}

export interface NdrImportSummary {
  pagesFetched: number;
  recordsReceived: number;
  inserted: number;
  updated: number;
  tmsReportedTotal: number;
  statuses: Array<{
    status: string;
    pagesFetched: number;
    recordsReceived: number;
    inserted: number;
    updated: number;
    tmsReportedTotal: number;
  }>;
  completedAt: string;
}

export interface AgentStartResponse {
  conversation_id: string;
  messages: Array<{ text: string }>;
}

export interface AgentMessageResponse {
  messages: Array<{ text: string }>;
}
