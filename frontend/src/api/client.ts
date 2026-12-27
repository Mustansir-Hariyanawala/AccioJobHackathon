const BACKEND_BASE = (import.meta.env.VITE_BACKEND_URL ?? '').replace(/\/$/, '');
const AGENT_BASE = (import.meta.env.VITE_AGENT_URL ?? '').replace(/\/$/, '');

export class ApiError extends Error {
  status: number;
  detail: string;

  constructor(status: number, detail: string) {
    super(detail);
    this.name = 'ApiError';
    this.status = status;
    this.detail = detail;
  }
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  let response: Response;
  try {
    response = await fetch(url, {
      ...init,
      headers: {
        'Content-Type': 'application/json',
        ...(init?.headers ?? {}),
      },
    });
  } catch {
    throw new ApiError(0, 'Network unavailable. Ensure the service is running.');
  }

  if (!response.ok) {
    let detail = `Request failed (HTTP ${response.status})`;
    try {
      const text = await response.text();
      if (text) {
        try {
          const json = JSON.parse(text) as { detail?: string; message?: string; error?: string };
          detail = json.detail || json.message || json.error || detail;
        } catch {
          detail = text.slice(0, 200);
        }
      }
    } catch {
      // ignore body parsing failure
    }
    throw new ApiError(response.status, detail);
  }

  if (response.status === 204) {
    return undefined as T;
  }
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

function qs(params: Record<string, string | number | boolean | null | undefined>): string {
  const search = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '' && value !== 'ALL') {
      search.set(key, String(value));
    }
  });
  const s = search.toString();
  return s ? `?${s}` : '';
}

import type {
  AgentHealth,
  AgentMessageResponse,
  AgentStartResponse,
  BrandResponse,
  ConversationResponse,
  MessageResponse,
  NdrActionRequest,
  NdrImportSummary,
  OpsConversationSummary,
  OpsMetricsResponse,
  OpsNdrSummary,
  PageResponse,
  PincodeValidationResult,
  ShipmentDetailResponse,
  SystemStatus,
  TimelineEventResponse,
  WritebackDetailResponse,
  WritebackResponse,
} from '../types/api';

export const backendApi = {
  getStatus: () => request<SystemStatus>(`${BACKEND_BASE}/api/v1/system/status`),

  listConversations: (params: {
    status?: string;
    ownerType?: string;
    reasonCode?: string;
    language?: string;
    brand?: string;
    search?: string;
    page?: number;
    size?: number;
  }) =>
    request<PageResponse<OpsConversationSummary>>(
      `${BACKEND_BASE}/api/v1/ops/conversations${qs(params)}`
    ),

  listNdrs: (params: {
    sourceStatus?: string;
    processingStatus?: string;
    reasonCode?: string;
    brand?: string;
    language?: string;
    hasConversation?: boolean;
    search?: string;
    page?: number;
    size?: number;
  }) => request<PageResponse<OpsNdrSummary>>(`${BACKEND_BASE}/api/v1/ops/ndrs${qs(params)}`),

  getMetrics: () => request<OpsMetricsResponse>(`${BACKEND_BASE}/api/v1/ops/metrics`),

  getShipment: (awb: string) =>
    request<ShipmentDetailResponse>(`${BACKEND_BASE}/api/v1/shipments/${encodeURIComponent(awb)}`),

  getTimeline: (awb: string) =>
    request<TimelineEventResponse[]>(
      `${BACKEND_BASE}/api/v1/shipments/${encodeURIComponent(awb)}/timeline`
    ),

  getWritebacks: (awb: string) =>
    request<WritebackDetailResponse[]>(
      `${BACKEND_BASE}/api/v1/shipments/${encodeURIComponent(awb)}/writebacks`
    ),

  executeAction: (awb: string, body: NdrActionRequest) =>
    request<WritebackResponse>(
      `${BACKEND_BASE}/api/v1/shipments/${encodeURIComponent(awb)}/actions`,
      {
        method: 'POST',
        body: JSON.stringify(body),
      }
    ),

  getConversation: (id: string) =>
    request<ConversationResponse>(`${BACKEND_BASE}/api/v1/conversations/${id}`),

  getMessages: (id: string) =>
    request<MessageResponse[]>(`${BACKEND_BASE}/api/v1/conversations/${id}/messages`),

  sendHumanMessage: (id: string, content: string, language?: string | null) =>
    request<MessageResponse>(`${BACKEND_BASE}/api/v1/conversations/${id}/messages`, {
      method: 'POST',
      body: JSON.stringify({ sender: 'HUMAN', content, language: language ?? 'en' }),
    }),

  takeover: (id: string) =>
    request<ConversationResponse>(`${BACKEND_BASE}/api/v1/conversations/${id}/takeover`, {
      method: 'POST',
    }),

  releaseToAi: (id: string) =>
    request<ConversationResponse>(`${BACKEND_BASE}/api/v1/conversations/${id}/release`, {
      method: 'POST',
    }),

  resolve: (id: string) =>
    request<ConversationResponse>(`${BACKEND_BASE}/api/v1/conversations/${id}/resolve`, {
      method: 'POST',
    }),

  sendReminder: (id: string, content: string, language?: string | null) =>
    request<MessageResponse>(`${BACKEND_BASE}/api/v1/conversations/${id}/reminder`, {
      method: 'POST',
      body: JSON.stringify({ sender: 'AI', content, language: language ?? 'en' }),
    }),

  syncNdrs: (status: 'open' | 'closed' | 'all' = 'open') =>
    request<NdrImportSummary>(`${BACKEND_BASE}/api/v1/ndrs/sync?status=${status}`, {
      method: 'POST',
    }),

  checkPincode: (pincode: string) =>
    request<PincodeValidationResult>(
      `${BACKEND_BASE}/api/v1/pincodes/${encodeURIComponent(pincode.trim())}`
    ),

  listBrands: () => request<BrandResponse[]>(`${BACKEND_BASE}/api/v1/brands`),

  updateBrand: (id: string, body: { tone?: string; active?: boolean }) =>
    request<BrandResponse>(`${BACKEND_BASE}/api/v1/brands/${id}`, {
      method: 'PATCH',
      body: JSON.stringify(body),
    }),
};

export const agentApi = {
  getHealth: () =>
    request<AgentHealth>(AGENT_BASE ? `${AGENT_BASE}/health` : '/agent-health'),

  startConversation: (awb: string) =>
    request<AgentStartResponse>(`${AGENT_BASE}/api/agent/conversations`, {
      method: 'POST',
      body: JSON.stringify({ awb: awb.trim() }),
    }),

  sendMessage: (conversationId: string, text: string) =>
    request<AgentMessageResponse>(
      `${AGENT_BASE}/api/agent/conversations/${conversationId}/messages`,
      {
        method: 'POST',
        body: JSON.stringify({ text }),
      }
    ),
};
