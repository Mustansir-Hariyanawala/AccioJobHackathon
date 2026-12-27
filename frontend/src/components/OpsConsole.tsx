import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Bell,
  Bot,
  CheckCircle2,
  ExternalLink,
  Hand,
  Loader2,
  MapPin,
  MessageSquare,
  RefreshCw,
  Search,
  Send,
  ShieldAlert,
  User,
  AlertCircle,
  Clock,
  FileCode2,
} from 'lucide-react';
import { backendApi } from '../api/client';
import {
  cn,
  formatCurrency,
  formatDateTime,
  formatLanguage,
  formatRelative,
  formatTimeOnly,
  reminderTemplateForLanguage,
} from '../lib/format';
import type {
  MessageResponse,
  OpsConversationSummary,
  PincodeValidationResult,
  ShipmentDetailResponse,
  TimelineEventResponse,
} from '../types/api';
import { ActionPanel } from './ActionPanel';
import {
  LanguagePill,
  OutcomeBadge,
  OwnerBadge,
  ReasonBadge,
  ShipmentStatusPill,
  StatusBadge,
} from './Badges';
import { TimelineView } from './TimelineView';

interface OpsConsoleProps {
  backendOnline: boolean;
  initialConversationId?: string | null;
  onOpenCustomerChat: (awb: string, conversationId?: string) => void;
  onGoToQueue: () => void;
  brands: string[];
}

export function OpsConsole({
  backendOnline,
  initialConversationId,
  onOpenCustomerChat,
  onGoToQueue,
  brands,
}: OpsConsoleProps) {
  const [conversations, setConversations] = useState<OpsConversationSummary[]>([]);
  const [loadingList, setLoadingList] = useState(false);
  const [listError, setListError] = useState<string | null>(null);
  const [autoRefresh, setAutoRefresh] = useState(true);

  // Filters
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [ownerFilter, setOwnerFilter] = useState('ALL');
  const [reasonFilter, setReasonFilter] = useState('ALL');
  const [langFilter, setLangFilter] = useState('ALL');
  const [brandFilter, setBrandFilter] = useState('ALL');

  // Selected conversation
  const [selectedId, setSelectedId] = useState<string | null>(initialConversationId ?? null);
  const [messages, setMessages] = useState<MessageResponse[]>([]);
  const [shipment, setShipment] = useState<ShipmentDetailResponse | null>(null);
  const [timeline, setTimeline] = useState<TimelineEventResponse[]>([]);
  const [inspectorTab, setInspectorTab] = useState<'details' | 'timeline' | 'writebacks'>('details');
  const [loadingDetail, setLoadingDetail] = useState(false);

  // Controls
  const [humanText, setHumanText] = useState('');
  const [acting, setActing] = useState<string | null>(null);
  const [toast, setToast] = useState<{ kind: 'ok' | 'err'; text: string } | null>(null);
  const [pinCheck, setPinCheck] = useState<PincodeValidationResult | null>(null);
  const [checkingPin, setCheckingPin] = useState(false);

  const showToast = useCallback((kind: 'ok' | 'err', text: string) => {
    setToast({ kind, text });
    window.setTimeout(() => {
      setToast((prev) => (prev?.text === text ? null : prev));
    }, 4500);
  }, []);

  useEffect(() => {
    if (initialConversationId) {
      setSelectedId(initialConversationId);
    }
  }, [initialConversationId]);

  const fetchList = useCallback(async () => {
    if (!backendOnline) return;
    setLoadingList(true);
    setListError(null);
    try {
      const res = await backendApi.listConversations({
        status: statusFilter,
        ownerType: ownerFilter,
        reasonCode: reasonFilter,
        language: langFilter,
        brand: brandFilter,
        search: search.trim(),
        page: 0,
        size: 100,
      });
      setConversations(res.items);
      setSelectedId((prev) => {
        if (prev && res.items.some((c) => c.id === prev)) return prev;
        return res.items[0]?.id ?? prev;
      });
    } catch (e) {
      setListError(e instanceof Error ? e.message : 'Unable to load conversations');
    } finally {
      setLoadingList(false);
    }
  }, [backendOnline, statusFilter, ownerFilter, reasonFilter, langFilter, brandFilter, search]);

  useEffect(() => {
    fetchList();
  }, [fetchList]);

  const selectedSummary = useMemo(
    () => conversations.find((c) => c.id === selectedId) ?? null,
    [conversations, selectedId]
  );

  const fetchDetail = useCallback(
    async (convId: string, awb?: string, quiet = false) => {
      if (!backendOnline) return;
      if (!quiet) setLoadingDetail(true);
      try {
        const msgs = await backendApi.getMessages(convId);
        setMessages(msgs);
        const targetAwb = awb ?? selectedSummary?.awb;
        if (targetAwb) {
          const [detail, tl] = await Promise.all([
            backendApi.getShipment(targetAwb),
            backendApi.getTimeline(targetAwb),
          ]);
          setShipment(detail);
          setTimeline(tl);
        }
      } catch (e) {
        if (!quiet) {
          showToast('err', e instanceof Error ? e.message : 'Failed to load conversation details');
        }
      } finally {
        if (!quiet) setLoadingDetail(false);
      }
    },
    [backendOnline, selectedSummary?.awb, showToast]
  );

  useEffect(() => {
    setPinCheck(null);
    if (!selectedId) {
      setMessages([]);
      setShipment(null);
      setTimeline([]);
      return;
    }
    const found = conversations.find((c) => c.id === selectedId);
    fetchDetail(selectedId, found?.awb);
  }, [selectedId]); // eslint-disable-line react-hooks/exhaustive-deps

  // Auto-refresh polling
  useEffect(() => {
    if (!autoRefresh || !backendOnline) return;
    const timer = window.setInterval(() => {
      fetchList();
      if (selectedId && selectedSummary?.awb) {
        fetchDetail(selectedId, selectedSummary.awb, true);
      }
    }, 5000);
    return () => window.clearInterval(timer);
  }, [autoRefresh, backendOnline, fetchList, fetchDetail, selectedId, selectedSummary?.awb]);

  const conv = shipment?.latestConversation?.id === selectedId
    ? shipment.latestConversation
    : selectedSummary;

  const isActive = (conv?.status ?? '').toUpperCase() === 'ACTIVE';
  const isHuman = (conv?.ownerType ?? '').toUpperCase() === 'HUMAN';
  const isOptedOut = !!conv?.customerOptedOut || !!shipment?.customerOptedOut;
  const reminderSent = !!conv?.reminderSent;

  const runConvAction = async (
    key: string,
    fn: () => Promise<unknown>,
    successMsg: string
  ) => {
    if (!selectedId || !selectedSummary) return;
    setActing(key);
    try {
      await fn();
      await Promise.all([fetchList(), fetchDetail(selectedId, selectedSummary.awb, true)]);
      showToast('ok', successMsg);
    } catch (e) {
      showToast('err', e instanceof Error ? e.message : 'Action failed');
    } finally {
      setActing(null);
    }
  };

  const handleSendHuman = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedId || !selectedSummary || !humanText.trim()) return;
    const text = humanText.trim();
    setActing('send');
    try {
      await backendApi.sendHumanMessage(selectedId, text, selectedSummary.language ?? 'en');
      setHumanText('');
      await Promise.all([fetchList(), fetchDetail(selectedId, selectedSummary.awb, true)]);
    } catch (err) {
      showToast('err', err instanceof Error ? err.message : 'Failed to send reply');
    } finally {
      setActing(null);
    }
  };

  const handleQuickPinCheck = async () => {
    if (!shipment?.pincode) return;
    setCheckingPin(true);
    try {
      const res = await backendApi.checkPincode(shipment.pincode);
      setPinCheck(res);
    } catch (e) {
      showToast('err', e instanceof Error ? e.message : 'Pincode check failed');
    } finally {
      setCheckingPin(false);
    }
  };

  return (
    <div className="flex flex-col h-[calc(100vh-4rem)] min-h-[620px]">
      {toast && (
        <div
          className={cn(
            'fixed bottom-5 right-5 z-50 flex items-center gap-2 rounded-lg border px-3.5 py-2.5 text-xs font-medium shadow-lg',
            toast.kind === 'ok'
              ? 'border-emerald-200 bg-emerald-50 text-emerald-900'
              : 'border-rose-200 bg-rose-50 text-rose-900'
          )}
        >
          {toast.kind === 'ok' ? (
            <CheckCircle2 className="h-4 w-4 text-emerald-600" />
          ) : (
            <AlertCircle className="h-4 w-4 text-rose-600" />
          )}
          {toast.text}
        </div>
      )}

      <div className="grid flex-1 min-h-0 grid-cols-1 lg:grid-cols-12 overflow-hidden bg-white">
        {/* LEFT PANE: LIVE CONVERSATION LIST */}
        <aside className="lg:col-span-3 flex flex-col min-h-0 border-r border-slate-200 bg-slate-50/40">
          <div className="p-3 border-b border-slate-200 bg-white space-y-2.5">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <h2 className="text-sm font-semibold text-slate-900">Conversations</h2>
                <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600 tabular-nums">
                  {conversations.length}
                </span>
              </div>
              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  onClick={() => setAutoRefresh((v) => !v)}
                  title="Toggle 5s auto-refresh"
                  className={cn(
                    'inline-flex items-center gap-1 rounded-md border px-2 py-1 text-[11px] font-medium cursor-pointer transition-colors',
                    autoRefresh
                      ? 'border-teal-200 bg-teal-50 text-teal-700'
                      : 'border-slate-200 bg-white text-slate-500'
                  )}
                >
                  <span
                    className={cn(
                      'h-1.5 w-1.5 rounded-full',
                      autoRefresh ? 'bg-teal-500 animate-pulse' : 'bg-slate-300'
                    )}
                  />
                  Live
                </button>
                <button
                  type="button"
                  onClick={fetchList}
                  title="Refresh list"
                  className="rounded-md border border-slate-200 bg-white p-1 text-slate-600 hover:bg-slate-50 cursor-pointer"
                >
                  <RefreshCw className={cn('h-3.5 w-3.5', loadingList && 'animate-spin')} />
                </button>
              </div>
            </div>

            <div className="relative">
              <Search className="pointer-events-none absolute left-2.5 top-2 h-3.5 w-3.5 text-slate-400" />
              <input
                type="text"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Search AWB, customer, brand, city…"
                className="w-full rounded-md border border-slate-200 bg-slate-50 pl-8 pr-3 py-1.5 text-xs focus:border-teal-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-teal-500/20"
              />
            </div>

            <div className="flex flex-wrap gap-1">
              {(['ALL', 'ACTIVE', 'RESOLVED'] as const).map((s) => (
                <button
                  key={s}
                  type="button"
                  onClick={() => setStatusFilter(s)}
                  className={cn(
                    'rounded-md px-2 py-1 text-[11px] font-medium cursor-pointer transition-colors',
                    statusFilter === s
                      ? 'bg-slate-900 text-white'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200/70'
                  )}
                >
                  {s === 'ALL' ? 'All' : s === 'ACTIVE' ? 'Active' : 'Resolved'}
                </button>
              ))}
              <div className="mx-0.5 w-px bg-slate-200" />
              {(['ALL', 'AI', 'HUMAN'] as const).map((o) => (
                <button
                  key={o}
                  type="button"
                  onClick={() => setOwnerFilter(o)}
                  className={cn(
                    'rounded-md px-2 py-1 text-[11px] font-medium cursor-pointer transition-colors',
                    ownerFilter === o
                      ? 'bg-teal-700 text-white'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200/70'
                  )}
                >
                  {o === 'ALL' ? 'Any Owner' : o === 'AI' ? 'AI' : 'Human'}
                </button>
              ))}
            </div>

            <div className="grid grid-cols-3 gap-1.5">
              <select
                value={reasonFilter}
                onChange={(e) => setReasonFilter(e.target.value)}
                className="rounded-md border border-slate-200 bg-white px-1.5 py-1 text-[11px] text-slate-700 focus:border-teal-500 focus:outline-none"
              >
                <option value="ALL">All Reasons</option>
                <option value="CUSTOMER_NOT_REACHABLE">Unreachable</option>
                <option value="FUTURE_DELIVERY_REQUESTED">Reschedule</option>
                <option value="COD_NOT_READY">COD Issue</option>
                <option value="ADDRESS_ISSUE">Address</option>
                <option value="CUSTOMER_REFUSED">Refused</option>
              </select>
              <select
                value={langFilter}
                onChange={(e) => setLangFilter(e.target.value)}
                className="rounded-md border border-slate-200 bg-white px-1.5 py-1 text-[11px] text-slate-700 focus:border-teal-500 focus:outline-none"
              >
                <option value="ALL">All Langs</option>
                <option value="en">English</option>
                <option value="hinglish">Hinglish</option>
                <option value="hi">Hindi</option>
                <option value="ta">Tamil</option>
              </select>
              <select
                value={brandFilter}
                onChange={(e) => setBrandFilter(e.target.value)}
                className="rounded-md border border-slate-200 bg-white px-1.5 py-1 text-[11px] text-slate-700 focus:border-teal-500 focus:outline-none"
              >
                <option value="ALL">All Brands</option>
                {brands.map((b) => (
                  <option key={b} value={b}>
                    {b}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="flex-1 overflow-y-auto slim-scroll divide-y divide-slate-200/70">
            {listError && (
              <div className="m-3 rounded-lg border border-rose-200 bg-rose-50 p-3 text-xs text-rose-700">
                {listError}
              </div>
            )}

            {!listError && conversations.length === 0 && !loadingList && (
              <div className="p-6 text-center">
                <MessageSquare className="mx-auto h-7 w-7 text-slate-300" />
                <p className="mt-2 text-xs font-medium text-slate-700">No conversations yet</p>
                <p className="mt-1 text-[11px] text-slate-500">
                  Start an AI rescue chat from the NDR Queue to see live threads appear here.
                </p>
                <button
                  type="button"
                  onClick={onGoToQueue}
                  className="mt-3 inline-flex items-center gap-1.5 rounded-md bg-teal-700 px-3 py-1.5 text-xs font-medium text-white hover:bg-teal-800 cursor-pointer"
                >
                  Open NDR Queue
                </button>
              </div>
            )}

            {conversations.map((item) => {
              const selected = item.id === selectedId;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setSelectedId(item.id)}
                  className={cn(
                    'w-full text-left px-3.5 py-3 transition-colors cursor-pointer relative',
                    selected ? 'bg-teal-50/70' : 'bg-white hover:bg-slate-50'
                  )}
                >
                  {selected && (
                    <span className="absolute left-0 top-0 bottom-0 w-[3px] bg-teal-600" />
                  )}
                  <div className="flex items-start justify-between gap-2">
                    <div className="min-w-0">
                      <p className="truncate text-xs font-semibold text-slate-900">
                        {item.customerName || 'Customer'}{' '}
                        <span className="font-normal text-slate-400">
                          · {item.brandName || 'Brand'}
                        </span>
                      </p>
                      <p className="font-mono text-[11px] text-slate-500">{item.awb}</p>
                    </div>
                    <span className="shrink-0 text-[10px] text-slate-400 tabular-nums">
                      {formatRelative(item.lastMessageAt ?? item.startedAt)}
                    </span>
                  </div>

                  {item.lastMessagePreview && (
                    <p className="mt-1.5 line-clamp-1 text-[11px] text-slate-600">
                      <span className="font-medium text-slate-500">
                        {item.lastMessageSender === 'CUSTOMER'
                          ? 'Cust: '
                          : item.lastMessageSender === 'HUMAN'
                            ? 'Ops: '
                            : 'AI: '}
                      </span>
                      {item.lastMessagePreview}
                    </p>
                  )}

                  <div className="mt-2 flex flex-wrap items-center gap-1">
                    <ReasonBadge reason={item.reasonCode} />
                    <OwnerBadge ownerType={item.ownerType} />
                    {item.customerOptedOut ? (
                      <StatusBadge optedOut />
                    ) : (
                      item.latestOutcome && (
                        <OutcomeBadge
                          action={item.latestOutcome}
                          status={item.latestOutcomeStatus}
                        />
                      )
                    )}
                    <LanguagePill language={item.language} />
                  </div>
                </button>
              );
            })}
          </div>
        </aside>

        {/* CENTER PANE: CONVERSATION THREAD & TAKEOVER */}
        <section className="lg:col-span-5 flex flex-col min-h-0 border-r border-slate-200 bg-white">
          {!selectedSummary ? (
            <div className="flex flex-1 flex-col items-center justify-center p-8 text-center">
              <div className="flex h-12 w-12 items-center justify-center rounded-xl bg-slate-100 text-slate-400">
                <MessageSquare className="h-6 w-6" />
              </div>
              <p className="mt-3 text-sm font-semibold text-slate-800">
                Select a conversation to inspect
              </p>
              <p className="mt-1 max-w-xs text-xs text-slate-500">
                Watch AI rescue conversations live, send the single allowed reminder, take over as a human ops agent, or trigger TMS write-backs.
              </p>
            </div>
          ) : (
            <>
              {/* Thread header */}
              <div className="border-b border-slate-200 px-4 py-3 space-y-2.5 bg-white">
                <div className="flex items-start justify-between gap-2">
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <h3 className="text-sm font-semibold text-slate-900">
                        {selectedSummary.customerName || 'Customer'}
                      </h3>
                      <StatusBadge status={conv?.status} optedOut={isOptedOut} />
                      <OwnerBadge ownerType={conv?.ownerType} />
                      <LanguagePill language={conv?.language} />
                    </div>
                    <p className="mt-0.5 text-[11px] text-slate-500">
                      <span className="font-mono font-medium text-slate-700">
                        {selectedSummary.awb}
                      </span>{' '}
                      · {selectedSummary.brandName || '—'} · {selectedSummary.city || '—'} ·{' '}
                      {formatCurrency(selectedSummary.codAmount)}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() => onOpenCustomerChat(selectedSummary.awb, selectedSummary.id)}
                    className="shrink-0 inline-flex items-center gap-1 rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-[11px] font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
                  >
                    <ExternalLink className="h-3 w-3" />
                    Customer View
                  </button>
                </div>

                {/* Human takeover & lifecycle actions */}
                <div className="flex flex-wrap items-center gap-1.5">
                  {isActive && !isHuman && !isOptedOut && (
                    <button
                      type="button"
                      disabled={acting !== null}
                      onClick={() =>
                        runConvAction(
                          'takeover',
                          () => backendApi.takeover(selectedSummary.id),
                          'Conversation taken over by human ops.'
                        )
                      }
                      className="inline-flex items-center gap-1.5 rounded-md bg-amber-600 px-2.5 py-1.5 text-[11px] font-semibold text-white hover:bg-amber-700 cursor-pointer disabled:opacity-50"
                    >
                      {acting === 'takeover' ? (
                        <Loader2 className="h-3 w-3 animate-spin" />
                      ) : (
                        <Hand className="h-3 w-3" />
                      )}
                      Take Over
                    </button>
                  )}

                  {isActive && isHuman && !isOptedOut && (
                    <button
                      type="button"
                      disabled={acting !== null}
                      onClick={() =>
                        runConvAction(
                          'release',
                          () => backendApi.releaseToAi(selectedSummary.id),
                          'Returned conversation ownership to AI.'
                        )
                      }
                      className="inline-flex items-center gap-1.5 rounded-md border border-teal-300 bg-teal-50 px-2.5 py-1.5 text-[11px] font-semibold text-teal-800 hover:bg-teal-100 cursor-pointer disabled:opacity-50"
                    >
                      {acting === 'release' ? (
                        <Loader2 className="h-3 w-3 animate-spin" />
                      ) : (
                        <Bot className="h-3 w-3" />
                      )}
                      Release to AI
                    </button>
                  )}

                  {isActive && !isHuman && !isOptedOut && (
                    <button
                      type="button"
                      disabled={acting !== null || reminderSent}
                      onClick={() =>
                        runConvAction(
                          'reminder',
                          () =>
                            backendApi.sendReminder(
                              selectedSummary.id,
                              reminderTemplateForLanguage(conv?.language),
                              conv?.language
                            ),
                          'Single reminder sent to customer.'
                        )
                      }
                      title={
                        reminderSent
                          ? 'Policy allows only 1 reminder per conversation.'
                          : 'Send the single allowed reminder'
                      }
                      className="inline-flex items-center gap-1.5 rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-[11px] font-medium text-slate-700 hover:bg-slate-50 cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed"
                    >
                      {acting === 'reminder' ? (
                        <Loader2 className="h-3 w-3 animate-spin" />
                      ) : (
                        <Bell className="h-3 w-3" />
                      )}
                      {reminderSent ? 'Reminder Sent (1/1)' : 'Send Reminder'}
                    </button>
                  )}

                  {isActive && (
                    <button
                      type="button"
                      disabled={acting !== null}
                      onClick={() =>
                        runConvAction(
                          'resolve',
                          () => backendApi.resolve(selectedSummary.id),
                          'Conversation marked as resolved.'
                        )
                      }
                      className="inline-flex items-center gap-1.5 rounded-md border border-emerald-200 bg-emerald-50 px-2.5 py-1.5 text-[11px] font-semibold text-emerald-800 hover:bg-emerald-100 cursor-pointer disabled:opacity-50"
                    >
                      {acting === 'resolve' ? (
                        <Loader2 className="h-3 w-3 animate-spin" />
                      ) : (
                        <CheckCircle2 className="h-3 w-3" />
                      )}
                      Resolve
                    </button>
                  )}
                </div>
              </div>

              {/* Opt-out banner */}
              {isOptedOut && (
                <div className="flex items-center gap-2 border-b border-rose-200 bg-rose-50 px-4 py-2 text-xs text-rose-800">
                  <ShieldAlert className="h-4 w-4 shrink-0" />
                  <span>
                    Customer sent <strong>STOP</strong>. Opted out in DB &amp; synced to TMS. Outbound messaging is permanently disabled.
                  </span>
                </div>
              )}

              {/* Messages */}
              <div className="flex-1 overflow-y-auto slim-scroll bg-slate-50/70 px-4 py-4 space-y-3">
                {loadingDetail && messages.length === 0 ? (
                  <div className="flex items-center justify-center py-12 text-xs text-slate-500 gap-2">
                    <Loader2 className="h-4 w-4 animate-spin" />
                    Loading conversation…
                  </div>
                ) : messages.length === 0 ? (
                  <div className="rounded-lg border border-dashed border-slate-200 bg-white p-6 text-center text-xs text-slate-500">
                    No messages recorded yet.
                  </div>
                ) : (
                  messages.map((m) => {
                    const isCustomer = m.sender === 'CUSTOMER';
                    const isHumanMsg = m.sender === 'HUMAN';
                    return (
                      <div
                        key={m.id}
                        className={cn(
                          'flex flex-col max-w-[85%]',
                          isCustomer ? 'items-start mr-auto' : 'items-end ml-auto'
                        )}
                      >
                        <div className="mb-1 flex items-center gap-1.5 text-[10px] font-medium text-slate-500">
                          {isCustomer ? (
                            <>
                              <User className="h-3 w-3 text-sky-600" />
                              Customer
                            </>
                          ) : isHumanMsg ? (
                            <>
                              <Hand className="h-3 w-3 text-amber-600" />
                              Ops Agent
                            </>
                          ) : (
                            <>
                              <Bot className="h-3 w-3 text-teal-600" />
                              AI Agent
                            </>
                          )}
                          {m.language && (
                            <span className="uppercase text-slate-400">· {m.language}</span>
                          )}
                        </div>
                        <div
                          className={cn(
                            'rounded-2xl px-3.5 py-2 text-xs leading-relaxed shadow-xs whitespace-pre-wrap',
                            isCustomer
                              ? 'rounded-tl-sm border border-slate-200 bg-white text-slate-900'
                              : isHumanMsg
                                ? 'rounded-tr-sm border border-amber-300 bg-amber-50 text-amber-950'
                                : 'rounded-tr-sm bg-teal-700 text-white'
                          )}
                        >
                          {m.content}
                        </div>
                        <span className="mt-1 text-[10px] text-slate-400 tabular-nums">
                          {formatTimeOnly(m.createdAt)}
                        </span>
                      </div>
                    );
                  })
                )}
              </div>

              {/* Composer */}
              <div className="border-t border-slate-200 bg-white p-3">
                {isOptedOut ? (
                  <p className="rounded-md bg-rose-50 px-3 py-2 text-center text-xs text-rose-700">
                    Messaging blocked — customer opted out.
                  </p>
                ) : !isActive ? (
                  <p className="rounded-md bg-slate-100 px-3 py-2 text-center text-xs text-slate-600">
                    This conversation is resolved.
                  </p>
                ) : !isHuman ? (
                  <div className="flex items-center justify-between gap-2 rounded-md border border-teal-100 bg-teal-50/70 px-3 py-2">
                    <span className="flex items-center gap-1.5 text-xs text-teal-900">
                      <Bot className="h-4 w-4 text-teal-700" />
                      AI agent currently owns this chat.
                    </span>
                    <button
                      type="button"
                      onClick={() =>
                        runConvAction(
                          'takeover',
                          () => backendApi.takeover(selectedSummary.id),
                          'Conversation taken over by human ops.'
                        )
                      }
                      className="rounded-md bg-amber-600 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-amber-700 cursor-pointer"
                    >
                      Take Over to Reply
                    </button>
                  </div>
                ) : (
                  <form onSubmit={handleSendHuman} className="flex items-center gap-2">
                    <input
                      type="text"
                      value={humanText}
                      onChange={(e) => setHumanText(e.target.value)}
                      placeholder="Reply as human ops agent…"
                      className="flex-1 rounded-lg border border-amber-300 bg-amber-50/30 px-3 py-2 text-xs text-slate-900 focus:border-amber-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-amber-500/20"
                    />
                    <button
                      type="submit"
                      disabled={!humanText.trim() || acting === 'send'}
                      className="inline-flex items-center gap-1.5 rounded-lg bg-amber-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-amber-700 cursor-pointer disabled:opacity-50"
                    >
                      {acting === 'send' ? (
                        <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      ) : (
                        <Send className="h-3.5 w-3.5" />
                      )}
                      Send
                    </button>
                  </form>
                )}
              </div>
            </>
          )}
        </section>

        {/* RIGHT PANE: SHIPMENT INSPECTOR, TIMELINE & WRITE-BACKS */}
        <aside className="lg:col-span-4 flex flex-col min-h-0 bg-slate-50/40">
          <div className="flex border-b border-slate-200 bg-white px-2">
            {(
              [
                { id: 'details', label: 'Details & Actions' },
                { id: 'timeline', label: `Timeline (${timeline.length})` },
                {
                  id: 'writebacks',
                  label: `Write-backs (${shipment?.writebacks.length ?? 0})`,
                },
              ] as const
            ).map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setInspectorTab(tab.id)}
                className={cn(
                  'relative px-3 py-3 text-xs font-medium transition-colors cursor-pointer whitespace-nowrap',
                  inspectorTab === tab.id
                    ? 'text-teal-700'
                    : 'text-slate-500 hover:text-slate-800'
                )}
              >
                {tab.label}
                {inspectorTab === tab.id && (
                  <span className="absolute bottom-0 left-2 right-2 h-0.5 rounded-full bg-teal-600" />
                )}
              </button>
            ))}
          </div>

          <div className="flex-1 overflow-y-auto slim-scroll p-4 space-y-4">
            {!shipment ? (
              <div className="rounded-lg border border-dashed border-slate-200 bg-white p-6 text-center text-xs text-slate-500">
                Select a conversation to inspect shipment details, timeline, and TMS write-backs.
              </div>
            ) : inspectorTab === 'details' ? (
              <>
                <div className="rounded-lg border border-slate-200 bg-white p-3.5 space-y-3">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="text-[11px] font-medium uppercase tracking-wide text-slate-400">
                        Shipment
                      </p>
                      <p className="font-mono text-sm font-semibold text-slate-900">
                        {shipment.awb}
                      </p>
                    </div>
                    <ShipmentStatusPill status={shipment.shipmentStatus} />
                  </div>

                  <dl className="grid grid-cols-2 gap-x-3 gap-y-2.5 text-xs">
                    <div>
                      <dt className="text-[11px] text-slate-400">Brand</dt>
                      <dd className="font-medium text-slate-800">
                        {shipment.brandName || '—'}
                        {shipment.brandTone && (
                          <span className="ml-1 text-[10px] text-slate-400">
                            ({shipment.brandTone})
                          </span>
                        )}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-[11px] text-slate-400">Payment</dt>
                      <dd className="font-medium text-slate-800 tabular-nums">
                        {shipment.paymentMode || '—'} · {formatCurrency(shipment.codAmount)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-[11px] text-slate-400">Customer (PII masked)</dt>
                      <dd className="font-medium text-slate-800">
                        {shipment.customerName || '—'}
                        <div className="font-mono text-[11px] font-normal text-slate-500">
                          {shipment.maskedPhone || '—'}
                        </div>
                      </dd>
                    </div>
                    <div>
                      <dt className="text-[11px] text-slate-400">Language</dt>
                      <dd className="font-medium text-slate-800">
                        {formatLanguage(shipment.preferredLanguage)}
                      </dd>
                    </div>
                    <div className="col-span-2">
                      <dt className="text-[11px] text-slate-400">NDR Failure Reason</dt>
                      <dd className="mt-0.5 flex flex-wrap items-center gap-1.5">
                        <ReasonBadge reason={shipment.reasonCode} />
                        {shipment.attemptNo && (
                          <span className="text-[11px] text-slate-500">
                            Attempt #{shipment.attemptNo}
                          </span>
                        )}
                        {shipment.attemptedAt && (
                          <span className="inline-flex items-center gap-1 text-[11px] text-slate-400 tabular-nums">
                            <Clock className="h-3 w-3" />
                            {formatDateTime(shipment.attemptedAt)}
                          </span>
                        )}
                      </dd>
                      {shipment.courierRemark && (
                        <p className="mt-1 rounded bg-slate-50 px-2 py-1 text-[11px] text-slate-600 border border-slate-100">
                          “{shipment.courierRemark}”
                        </p>
                      )}
                    </div>
                    <div className="col-span-2">
                      <dt className="text-[11px] text-slate-400 flex items-center justify-between">
                        <span className="inline-flex items-center gap-1">
                          <MapPin className="h-3 w-3" /> Delivery Address
                        </span>
                        {shipment.pincode && (
                          <button
                            type="button"
                            onClick={handleQuickPinCheck}
                            disabled={checkingPin}
                            className="text-[11px] font-medium text-teal-700 hover:underline cursor-pointer"
                          >
                            {checkingPin ? 'Checking…' : `Verify ${shipment.pincode}`}
                          </button>
                        )}
                      </dt>
                      <dd className="mt-0.5 text-slate-700 leading-snug">
                        {shipment.addressLine1 || '—'}
                        {shipment.landmark ? `, near ${shipment.landmark}` : ''}
                        <div className="text-slate-500">
                          {shipment.city || '—'} —{' '}
                          <span className="font-mono">{shipment.pincode || '—'}</span>
                        </div>
                      </dd>
                      {pinCheck && (
                        <div
                          className={cn(
                            'mt-1.5 rounded border px-2 py-1 text-[11px]',
                            pinCheck.valid && pinCheck.serviceable
                              ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                              : 'border-rose-200 bg-rose-50 text-rose-800'
                          )}
                        >
                          {pinCheck.message}
                        </div>
                      )}
                    </div>
                  </dl>
                </div>

                <div className="rounded-lg border border-slate-200 bg-white p-3.5 space-y-2.5">
                  <div>
                    <h4 className="text-xs font-semibold text-slate-900">
                      Manual TMS Write-back
                    </h4>
                    <p className="text-[11px] text-slate-500">
                      Idempotent &amp; rule-validated through the Spring Boot backend.
                    </p>
                  </div>
                  <ActionPanel
                    shipment={shipment}
                    onSuccess={async (msg) => {
                      showToast('ok', msg);
                      if (selectedId) {
                        await Promise.all([
                          fetchList(),
                          fetchDetail(selectedId, shipment.awb, true),
                        ]);
                      }
                    }}
                  />
                </div>
              </>
            ) : inspectorTab === 'timeline' ? (
              <TimelineView events={timeline} />
            ) : (
              <div className="space-y-2.5">
                {shipment.writebacks.length === 0 ? (
                  <div className="rounded-lg border border-dashed border-slate-200 bg-white p-6 text-center text-xs text-slate-500">
                    No TMS write-back operations executed for this shipment yet.
                  </div>
                ) : (
                  shipment.writebacks.map((wb) => (
                    <div
                      key={wb.id}
                      className="rounded-lg border border-slate-200 bg-white p-3 space-y-2 text-xs"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <OutcomeBadge action={wb.operationType} status={wb.status} />
                        <span
                          className={cn(
                            'rounded-full px-2 py-0.5 text-[10px] font-semibold',
                            wb.status === 'SUCCEEDED'
                              ? 'bg-emerald-50 text-emerald-700'
                              : wb.status === 'FAILED'
                                ? 'bg-rose-50 text-rose-700'
                                : 'bg-amber-50 text-amber-800'
                          )}
                        >
                          {wb.status}
                        </span>
                      </div>
                      <div className="flex items-center justify-between text-[11px] text-slate-500 tabular-nums">
                        <span>Attempts: {wb.attemptCount}</span>
                        <span>{formatDateTime(wb.updatedAt)}</span>
                      </div>
                      <div className="flex items-center gap-1.5 rounded bg-slate-50 px-2 py-1 font-mono text-[10px] text-slate-600">
                        <FileCode2 className="h-3 w-3 shrink-0 text-slate-400" />
                        <span className="truncate" title={wb.idempotencyKey}>
                          Key: {wb.idempotencyKey.slice(0, 26)}…
                        </span>
                      </div>
                      {wb.lastError && (
                        <p className="rounded border border-rose-200 bg-rose-50 px-2 py-1 text-[11px] text-rose-700">
                          {wb.lastError}
                          {wb.nextRetryAt && ` · Retry after ${formatTimeOnly(wb.nextRetryAt)}`}
                        </p>
                      )}
                      {wb.requestPayload && Object.keys(wb.requestPayload).length > 0 && (
                        <pre className="overflow-x-auto rounded bg-slate-900 p-2 font-mono text-[10px] text-slate-100">
                          {JSON.stringify(wb.requestPayload, null, 2)}
                        </pre>
                      )}
                    </div>
                  ))
                )}
              </div>
            )}
          </div>
        </aside>
      </div>
    </div>
  );
}
