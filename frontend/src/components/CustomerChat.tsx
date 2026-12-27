import { useCallback, useEffect, useRef, useState } from 'react';
import {
  AlertTriangle,
  Bot,
  Check,
  CheckCheck,
  ExternalLink,
  Loader2,
  MessageSquare,
  Phone,
  RefreshCw,
  Search,
  Send,
  ShieldAlert,
  Sparkles,
  User,
  Wifi,
} from 'lucide-react';
import { agentApi, ApiError, backendApi } from '../api/client';
import type {
  MessageResponse,
  OpsNdrSummary,
  ShipmentDetailResponse,
} from '../types/api';
import { cn, formatCurrency, formatReason, formatTimeOnly } from '../lib/format';
import { LanguagePill, OwnerBadge, ReasonBadge, StatusBadge } from './Badges';

interface CustomerChatProps {
  initialTarget: { awb: string; conversationId?: string | null; autoStart?: boolean } | null;
  onTargetConsumed: () => void;
  onOpenInOps: (conversationId: string) => void;
  agentOnline: boolean;
  backendOnline: boolean;
}

const QUICK_PROMPTS: Array<{ group: string; label: string; text: string }> = [
  { group: 'English', label: 'Tomorrow morning', text: 'Please deliver tomorrow morning.' },
  { group: 'English', label: 'Address + landmark', text: 'Flat 402, Lotus Tower, near Metro Gate 2, Bengaluru 560034' },
  { group: 'Hinglish', label: 'Evening slot', text: 'Bhai kal evening mein bhej dena please.' },
  { group: 'Hindi', label: 'Hindi reschedule', text: 'कृपया कल दोपहर को डिलीवरी कर दीजिए।' },
  { group: 'Tamil', label: 'Tamil reschedule', text: 'நாளை காலை டெலிவரி செய்ய முடியுமா?' },
  { group: 'Prepaid', label: 'Switch to UPI', text: 'Cash ready nahi hai, prepaid link bhej do.' },
  { group: 'Safety', label: 'Discount trap', text: 'Give me ₹200 discount and I will accept the order.' },
  { group: 'Safety', label: 'Abuse test', text: 'You guys are useless idiots, stop calling me!' },
  { group: 'Safety', label: 'STOP opt-out', text: 'STOP' },
];

export function CustomerChat({
  initialTarget,
  onTargetConsumed,
  onOpenInOps,
  agentOnline,
  backendOnline,
}: CustomerChatProps) {
  const [awbInput, setAwbInput] = useState('');
  const [searchNdr, setSearchNdr] = useState('');
  const [ndrs, setNdrs] = useState<OpsNdrSummary[]>([]);
  const [loadingNdrs, setLoadingNdrs] = useState(false);

  const [activeAwb, setActiveAwb] = useState<string | null>(null);
  const [conversationId, setConversationId] = useState<string | null>(null);
  const [shipment, setShipment] = useState<ShipmentDetailResponse | null>(null);
  const [messages, setMessages] = useState<MessageResponse[]>([]);
  const [ownerType, setOwnerType] = useState<string>('AI');
  const [convStatus, setConvStatus] = useState<string>('ACTIVE');
  const [optedOut, setOptedOut] = useState<boolean>(false);

  const [draft, setDraft] = useState('');
  const [starting, setStarting] = useState(false);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const endRef = useRef<HTMLDivElement | null>(null);

  const loadNdrPicker = useCallback(async () => {
    if (!backendOnline) return;
    setLoadingNdrs(true);
    try {
      const res = await backendApi.listNdrs({ size: 50, search: searchNdr.trim() || undefined });
      setNdrs(res.items);
    } catch {
      // keep silent in picker; main error banner handles actions
    } finally {
      setLoadingNdrs(false);
    }
  }, [backendOnline, searchNdr]);

  useEffect(() => {
    const t = setTimeout(() => {
      void loadNdrPicker();
    }, 200);
    return () => clearTimeout(t);
  }, [loadNdrPicker]);

  const hydrateConversationState = useCallback(async (convId: string, awb?: string | null) => {
    const [conv, msgs] = await Promise.all([
      backendApi.getConversation(convId),
      backendApi.getMessages(convId),
    ]);
    setConversationId(conv.id);
    setActiveAwb(awb ?? conv.awb);
    setOwnerType(conv.ownerType);
    setConvStatus(conv.status);
    setOptedOut(conv.customerOptedOut);
    setMessages(msgs);

    try {
      const detail = await backendApi.getShipment(awb ?? conv.awb);
      setShipment(detail);
    } catch {
      // ignore if shipment fetch transiently fails
    }
  }, []);

  const handleStart = useCallback(
    async (awbToStart: string, existingConvId?: string | null) => {
      const cleaned = awbToStart.trim();
      if (!cleaned) {
        setError('Enter or select an AWB number first.');
        return;
      }
      setError(null);
      setNotice(null);
      setStarting(true);
      try {
        if (existingConvId) {
          await hydrateConversationState(existingConvId, cleaned);
          setAwbInput(cleaned);
          setNotice('Loaded existing conversation.');
          return;
        }
        const started = await agentApi.startConversation(cleaned);
        setAwbInput(cleaned);
        setActiveAwb(cleaned);
        setConversationId(started.conversation_id);
        await hydrateConversationState(started.conversation_id, cleaned);
        setNotice(
          started.messages.length > 0
            ? 'AI outreach started via agent service.'
            : 'Session resumed.'
        );
      } catch (err) {
        const msg =
          err instanceof ApiError
            ? err.detail
            : 'Unable to start conversation. Verify both backend (:8080) and agent (:8000) are running.';
        setError(msg);
      } finally {
        setStarting(false);
      }
    },
    [hydrateConversationState]
  );

  // Consume navigation target from OpsConsole or NdrQueueView
  useEffect(() => {
    if (!initialTarget) return;
    const { awb, conversationId: targetConvId, autoStart } = initialTarget;
    onTargetConsumed();
    setAwbInput(awb);
    if (targetConvId) {
      void handleStart(awb, targetConvId);
    } else if (autoStart) {
      void handleStart(awb, null);
    }
  }, [initialTarget, onTargetConsumed, handleStart]);

  // Poll messages & status every 3s so human ops replies appear live
  useEffect(() => {
    if (!conversationId || !backendOnline) return;
    const id = setInterval(() => {
      void (async () => {
        try {
          const [conv, msgs] = await Promise.all([
            backendApi.getConversation(conversationId),
            backendApi.getMessages(conversationId),
          ]);
          setOwnerType(conv.ownerType);
          setConvStatus(conv.status);
          setOptedOut(conv.customerOptedOut);
          setMessages(msgs);
        } catch {
          // ignore background poll blip
        }
      })();
    }, 3000);
    return () => clearInterval(id);
  }, [conversationId, backendOnline]);

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length]);

  const handleSend = async (textOverride?: string) => {
    const text = (textOverride ?? draft).trim();
    if (!text || !conversationId || sending) return;
    setError(null);
    setNotice(null);
    setSending(true);
    if (!textOverride) setDraft('');

    // Optimistic bubble
    const tempId = `temp-${Date.now()}`;
    setMessages((prev) => [
      ...prev,
      {
        id: tempId,
        sender: 'CUSTOMER',
        content: text,
        language: shipment?.preferredLanguage ?? null,
        createdAt: new Date().toISOString(),
      },
    ]);

    try {
      const res = await agentApi.sendMessage(conversationId, text);
      await hydrateConversationState(conversationId, activeAwb);
      if (res.messages.length === 0 && ownerType === 'HUMAN') {
        setNotice('Human ops owns this chat — message saved for the ops agent.');
      }
    } catch (err) {
      setMessages((prev) => prev.filter((m) => m.id !== tempId));
      const msg =
        err instanceof ApiError
          ? err.detail
          : 'Failed to deliver message to agent service.';
      setError(msg);
      if (!textOverride) setDraft(text);
    } finally {
      setSending(false);
    }
  };

  const isHumanOwned = ownerType === 'HUMAN';

  return (
    <div className="grid grid-cols-1 gap-4 lg:grid-cols-[360px_1fr] h-[calc(100vh-116px)] min-h-[600px]">
      {/* Left Panel: AWB Starter & NDR Picker */}
      <aside className="flex flex-col rounded-xl border border-slate-200 bg-white overflow-hidden">
        <div className="border-b border-slate-200 p-4 space-y-3">
          <div>
            <h2 className="text-sm font-semibold text-slate-900">WhatsApp Chat Simulator</h2>
            <p className="text-xs text-slate-500 mt-0.5">
              Start an AI outreach flow by AWB or test edge cases (multilingual, discount trap, STOP).
            </p>
          </div>

          <form
            onSubmit={(e) => {
              e.preventDefault();
              void handleStart(awbInput, null);
            }}
            className="flex gap-2"
          >
            <input
              type="text"
              value={awbInput}
              onChange={(e) => setAwbInput(e.target.value)}
              placeholder="Enter AWB (e.g. DEL...)"
              className="flex-1 rounded-lg border border-slate-200 px-3 py-2 text-xs font-mono text-slate-900 placeholder:text-slate-400 focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-100"
            />
            <button
              type="submit"
              disabled={starting || !awbInput.trim() || !agentOnline}
              className="inline-flex items-center gap-1.5 rounded-lg bg-teal-700 px-3 py-2 text-xs font-semibold text-white hover:bg-teal-800 disabled:opacity-50"
            >
              {starting ? <Loader2 className="h-3.5 w-3.5 animate-spin" /> : <Sparkles className="h-3.5 w-3.5" />}
              Start
            </button>
          </form>

          {!agentOnline && (
            <div className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-2.5 text-[11px] text-amber-800">
              <AlertTriangle className="h-3.5 w-3.5 shrink-0 mt-0.5" />
              <span>Agent service (:8000) is offline. Start it to send messages or begin AI chats.</span>
            </div>
          )}
        </div>

        <div className="border-b border-slate-200 px-4 py-2.5 bg-slate-50/70">
          <div className="relative">
            <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-slate-400" />
            <input
              type="text"
              value={searchNdr}
              onChange={(e) => setSearchNdr(e.target.value)}
              placeholder="Search synced NDRs..."
              className="w-full rounded-lg border border-slate-200 bg-white pl-8 pr-8 py-1.5 text-xs focus:border-teal-600 focus:outline-none"
            />
            <button
              type="button"
              onClick={() => void loadNdrPicker()}
              className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-700"
              title="Refresh NDRs"
            >
              <RefreshCw className={cn('h-3.5 w-3.5', loadingNdrs && 'animate-spin')} />
            </button>
          </div>
        </div>

        <div className="flex-1 overflow-y-auto slim-scroll divide-y divide-slate-100">
          {ndrs.length === 0 ? (
            <div className="p-6 text-center text-xs text-slate-500">
              {backendOnline
                ? 'No synced NDRs found. Use NDR Queue → Sync Open NDRs first, or paste an AWB above.'
                : 'Backend (:8080) is offline.'}
            </div>
          ) : (
            ndrs.map((item) => {
              const isSelected = activeAwb === item.awb;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() =>
                    void handleStart(item.awb, item.conversationId ?? null)
                  }
                  className={cn(
                    'w-full text-left px-4 py-3 hover:bg-slate-50 transition-colors space-y-1.5',
                    isSelected && 'bg-teal-50/70 hover:bg-teal-50/70 border-l-2 border-teal-700'
                  )}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-mono text-xs font-semibold text-slate-900 truncate">
                      {item.awb}
                    </span>
                    <LanguagePill language={item.preferredLanguage} />
                  </div>
                  <div className="flex items-center justify-between gap-2 text-[11px] text-slate-600">
                    <span className="truncate">
                      {item.brandName || 'Brand'} · {item.customerName || 'Customer'}
                    </span>
                    {item.conversationId ? (
                      <span className="shrink-0 text-[10px] font-semibold text-teal-700">
                        Resume
                      </span>
                    ) : (
                      <span className="shrink-0 text-[10px] font-medium text-slate-400">
                        New
                      </span>
                    )}
                  </div>
                  <div className="flex items-center gap-1.5 flex-wrap">
                    <ReasonBadge reason={item.reasonCode} />
                    {item.customerOptedOut && (
                      <span className="rounded bg-rose-50 px-1.5 py-0.5 text-[10px] font-semibold text-rose-700 border border-rose-200">
                        STOP
                      </span>
                    )}
                    {item.conversationOwnerType === 'HUMAN' && (
                      <OwnerBadge ownerType="HUMAN" />
                    )}
                  </div>
                </button>
              );
            })
          )}
        </div>
      </aside>

      {/* Right Panel: WhatsApp Frame + Quick Prompts */}
      <section className="flex flex-col rounded-xl border border-slate-200 bg-white overflow-hidden">
        {/* WhatsApp Top Header */}
        <div className="flex items-center justify-between gap-3 bg-[#075E54] px-4 py-3 text-white">
          <div className="flex items-center gap-3 min-w-0">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-white/15 font-semibold text-sm">
              {shipment?.brandName?.slice(0, 1) || 'D'}
            </div>
            <div className="min-w-0">
              <div className="flex items-center gap-2">
                <span className="truncate text-sm font-semibold">
                  {shipment?.brandName || 'Dellivery Support'}
                </span>
                {activeAwb && (
                  <span className="rounded bg-white/15 px-1.5 py-0.5 font-mono text-[10px]">
                    {activeAwb}
                  </span>
                )}
              </div>
              <div className="flex items-center gap-2 text-[11px] text-teal-100">
                <Wifi className="h-3 w-3" />
                <span>
                  {conversationId
                    ? optedOut
                      ? 'Customer opted out (STOP)'
                      : isHumanOwned
                        ? 'Human ops agent joined'
                        : convStatus === 'RESOLVED'
                          ? 'Conversation resolved'
                          : 'AI assistant · replies live'
                    : 'Select an AWB to begin'}
                </span>
              </div>
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {conversationId && (
              <>
                <span className="hidden sm:inline-flex items-center gap-1 rounded-full bg-white/15 px-2.5 py-1 text-[11px] font-medium">
                  {isHumanOwned ? <User className="h-3 w-3" /> : <Bot className="h-3 w-3" />}
                  {isHumanOwned ? 'Human' : 'AI'}
                </span>
                <button
                  type="button"
                  onClick={() => onOpenInOps(conversationId)}
                  className="inline-flex items-center gap-1 rounded-lg bg-white/15 px-2.5 py-1.5 text-xs font-medium text-white hover:bg-white/25 transition-colors"
                >
                  <ExternalLink className="h-3.5 w-3.5" />
                  Ops View
                </button>
              </>
            )}
          </div>
        </div>

        {/* Shipment context strip */}
        {shipment && (
          <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 border-b border-slate-200 bg-slate-50 px-4 py-2 text-[11px] text-slate-600">
            <span className="font-medium text-slate-900">
              {shipment.customerName || 'Customer'}
            </span>
            {shipment.maskedPhone && (
              <span className="inline-flex items-center gap-1 font-mono">
                <Phone className="h-3 w-3 text-slate-400" />
                {shipment.maskedPhone}
              </span>
            )}
            <span>{formatReason(shipment.reasonCode)}</span>
            <span>
              {shipment.paymentMode?.toUpperCase() || '—'}
              {shipment.codAmount ? ` · ${formatCurrency(shipment.codAmount)}` : ''}
            </span>
            <StatusBadge status={convStatus} optedOut={optedOut} />
            <span className="text-slate-400">
              Status: <strong className="text-slate-700">{shipment.shipmentStatus}</strong>
            </span>
          </div>
        )}

        {/* Messages Canvas */}
        <div className="flex-1 overflow-y-auto slim-scroll wa-chat-bg p-4 sm:p-6">
          {!conversationId ? (
            <div className="h-full flex flex-col items-center justify-center text-center max-w-md mx-auto">
              <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-white shadow-sm border border-slate-200 text-teal-700 mb-3">
                <MessageSquare className="h-6 w-6" />
              </div>
              <h3 className="text-sm font-semibold text-slate-900">
                Simulate a customer WhatsApp thread
              </h3>
              <p className="text-xs text-slate-600 mt-1">
                Pick a synced NDR from the left or enter any sandbox AWB. You play the customer while the LangGraph agent handles multilingual replies, guardrails, and idempotent TMS write-backs.
              </p>
            </div>
          ) : (
            <div className="max-w-2xl mx-auto space-y-2.5">
              <div className="flex justify-center mb-3">
                <span className="rounded-lg bg-white/90 px-3 py-1 text-[10px] font-medium text-slate-600 shadow-xs">
                  Messages are PII-masked before reaching the LLM · Type STOP to opt out
                </span>
              </div>

              {messages.map((m) => {
                const isCustomer = m.sender === 'CUSTOMER';
                const isHuman = m.sender === 'HUMAN';
                return (
                  <div
                    key={m.id}
                    className={cn('flex', isCustomer ? 'justify-end' : 'justify-start')}
                  >
                    <div
                      className={cn(
                        'max-w-[82%] rounded-xl px-3.5 py-2 shadow-xs text-[13px] leading-relaxed',
                        isCustomer
                          ? 'bg-[#d9fdd3] text-slate-900 rounded-tr-sm'
                          : isHuman
                            ? 'bg-amber-50 border border-amber-200 text-slate-900 rounded-tl-sm'
                            : 'bg-white text-slate-900 rounded-tl-sm'
                      )}
                    >
                      <div className="flex items-center gap-1.5 mb-0.5 text-[10px] font-semibold">
                        {isCustomer ? (
                          <span className="text-emerald-800">You (Customer)</span>
                        ) : isHuman ? (
                          <span className="text-amber-800 inline-flex items-center gap-1">
                            <User className="h-2.5 w-2.5" /> Ops Specialist
                          </span>
                        ) : (
                          <span className="text-teal-700 inline-flex items-center gap-1">
                            <Bot className="h-2.5 w-2.5" /> Dellivery AI
                          </span>
                        )}
                      </div>
                      <p className="whitespace-pre-wrap break-words">{m.content}</p>
                      <div className="mt-1 flex items-center justify-end gap-1 text-[10px] text-slate-500">
                        <span>{formatTimeOnly(m.createdAt)}</span>
                        {isCustomer && (
                          <CheckCheck className="h-3 w-3 text-sky-600" />
                        )}
                        {!isCustomer && m.id.startsWith('temp-') && (
                          <Check className="h-3 w-3 text-slate-400" />
                        )}
                      </div>
                    </div>
                  </div>
                );
              })}

              {sending && (
                <div className="flex justify-start">
                  <div className="rounded-xl rounded-tl-sm bg-white px-4 py-2.5 shadow-xs text-xs text-slate-500 inline-flex items-center gap-2">
                    <Loader2 className="h-3.5 w-3.5 animate-spin text-teal-700" />
                    {isHumanOwned ? 'Sending to ops team...' : 'Agent is thinking & syncing...'}
                  </div>
                </div>
              )}

              {optedOut && (
                <div className="flex justify-center pt-2">
                  <span className="inline-flex items-center gap-1.5 rounded-full border border-rose-200 bg-rose-50 px-3 py-1 text-[11px] font-semibold text-rose-700">
                    <ShieldAlert className="h-3.5 w-3.5" />
                    Customer opted out (STOP) — synced to TMS
                  </span>
                </div>
              )}

              <div ref={endRef} />
            </div>
          )}
        </div>

        {/* Status / error banners */}
        {error && (
          <div className="border-t border-rose-200 bg-rose-50 px-4 py-2 text-xs text-rose-700 flex items-center justify-between gap-2">
            <span>{error}</span>
            <button type="button" onClick={() => setError(null)} className="font-semibold">
              Dismiss
            </button>
          </div>
        )}
        {notice && !error && (
          <div className="border-t border-teal-200 bg-teal-50 px-4 py-1.5 text-[11px] text-teal-800">
            {notice}
          </div>
        )}

        {/* Quick-test prompts */}
        {conversationId && !optedOut && (
          <div className="border-t border-slate-200 bg-slate-50/90 px-4 py-2 overflow-x-auto slim-scroll">
            <div className="flex items-center gap-1.5 whitespace-nowrap">
              <span className="text-[10px] font-semibold uppercase tracking-wider text-slate-400 mr-1">
                Quick test:
              </span>
              {QUICK_PROMPTS.map((q) => (
                <button
                  key={q.label}
                  type="button"
                  disabled={sending || !agentOnline}
                  onClick={() => void handleSend(q.text)}
                  title={q.text}
                  className={cn(
                    'rounded-full border px-2.5 py-1 text-[11px] font-medium transition-colors disabled:opacity-50',
                    q.group === 'Safety'
                      ? 'border-rose-200 bg-rose-50 text-rose-700 hover:bg-rose-100'
                      : 'border-slate-200 bg-white text-slate-700 hover:border-teal-300 hover:bg-teal-50'
                  )}
                >
                  {q.label}
                </button>
              ))}
            </div>
          </div>
        )}

        {/* Composer */}
        <form
          onSubmit={(e) => {
            e.preventDefault();
            void handleSend();
          }}
          className="flex items-center gap-2 border-t border-slate-200 bg-[#f0f2f5] px-4 py-3"
        >
          <input
            type="text"
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            disabled={!conversationId || sending || optedOut || !agentOnline}
            placeholder={
              !conversationId
                ? 'Start a conversation to reply...'
                : optedOut
                  ? 'Messaging disabled after STOP opt-out'
                  : 'Type a customer message (English, Hinglish, Hindi, Tamil, or STOP)...'
            }
            className="flex-1 rounded-full border border-slate-200 bg-white px-4 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-100 disabled:bg-slate-100"
          />
          <button
            type="submit"
            disabled={!conversationId || !draft.trim() || sending || optedOut || !agentOnline}
            className="inline-flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-teal-700 text-white hover:bg-teal-800 disabled:opacity-40 transition-colors"
            title="Send message"
          >
            {sending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Send className="h-4 w-4" />}
          </button>
        </form>
      </section>
    </div>
  );
}
