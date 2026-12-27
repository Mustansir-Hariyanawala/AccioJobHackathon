import { useCallback, useEffect, useState } from 'react';
import {
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  ExternalLink,
  Loader2,
  MapPin,
  MessageSquarePlus,
  RefreshCw,
  Search,
  XCircle,
} from 'lucide-react';
import { ApiError, backendApi } from '../api/client';
import type {
  BrandResponse,
  NdrImportSummary,
  OpsNdrSummary,
  PincodeValidationResult,
} from '../types/api';
import { cn, formatCurrency, formatDateTime } from '../lib/format';
import { LanguagePill, OwnerBadge, ReasonBadge, ShipmentStatusPill } from './Badges';

interface NdrQueueViewProps {
  brands: BrandResponse[];
  backendOnline: boolean;
  onStartChat: (awb: string, conversationId?: string | null) => void;
  onOpenInOps: (conversationId: string) => void;
}

export function NdrQueueView({
  brands,
  backendOnline,
  onStartChat,
  onOpenInOps,
}: NdrQueueViewProps) {
  const [items, setItems] = useState<OpsNdrSummary[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalItems, setTotalItems] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [search, setSearch] = useState('');
  const [sourceStatus, setSourceStatus] = useState('ALL');
  const [reasonCode, setReasonCode] = useState('ALL');
  const [brand, setBrand] = useState('ALL');
  const [language, setLanguage] = useState('ALL');
  const [hasConversation, setHasConversation] = useState('ALL');

  const [syncing, setSyncing] = useState<'open' | 'all' | null>(null);
  const [syncSummary, setSyncSummary] = useState<NdrImportSummary | null>(null);

  const [pincodeInput, setPincodeInput] = useState('');
  const [checkingPin, setCheckingPin] = useState(false);
  const [pinResult, setPinResult] = useState<PincodeValidationResult | null>(null);
  const [pinError, setPinError] = useState<string | null>(null);

  const fetchNdrs = useCallback(async () => {
    if (!backendOnline) return;
    setLoading(true);
    setError(null);
    try {
      const res = await backendApi.listNdrs({
        sourceStatus: sourceStatus !== 'ALL' ? sourceStatus : undefined,
        reasonCode: reasonCode !== 'ALL' ? reasonCode : undefined,
        brand: brand !== 'ALL' ? brand : undefined,
        language: language !== 'ALL' ? language : undefined,
        hasConversation:
          hasConversation === 'YES' ? true : hasConversation === 'NO' ? false : undefined,
        search: search.trim() || undefined,
        page,
        size: 20,
      });
      setItems(res.items);
      setTotalPages(res.totalPages);
      setTotalItems(res.totalItems);
    } catch (err) {
      setError(err instanceof ApiError ? err.detail : 'Failed to load NDR queue.');
    } finally {
      setLoading(false);
    }
  }, [backendOnline, sourceStatus, reasonCode, brand, language, hasConversation, search, page]);

  useEffect(() => {
    const t = setTimeout(() => {
      void fetchNdrs();
    }, 200);
    return () => clearTimeout(t);
  }, [fetchNdrs]);

  const handleSync = async (mode: 'open' | 'all') => {
    setSyncing(mode);
    setError(null);
    setSyncSummary(null);
    try {
      const summary = await backendApi.syncNdrs(mode);
      setSyncSummary(summary);
      setPage(0);
      await fetchNdrs();
    } catch (err) {
      setError(err instanceof ApiError ? err.detail : 'TMS NDR sync failed.');
    } finally {
      setSyncing(null);
    }
  };

  const handleCheckPincode = async (e: React.FormEvent) => {
    e.preventDefault();
    const cleaned = pincodeInput.trim();
    if (!cleaned) return;
    setCheckingPin(true);
    setPinResult(null);
    setPinError(null);
    try {
      const res = await backendApi.checkPincode(cleaned);
      setPinResult(res);
    } catch (err) {
      setPinError(err instanceof ApiError ? err.detail : 'Pincode check failed.');
    } finally {
      setCheckingPin(false);
    }
  };

  return (
    <div className="space-y-4">
      {/* Top Action Strip: Sync + Pincode Checker */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-[1fr_420px]">
        <div className="rounded-xl border border-slate-200 bg-white p-4 flex flex-col justify-between gap-3">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h2 className="text-sm font-semibold text-slate-900">NDR Queue & TMS Sync</h2>
              <p className="text-xs text-slate-500 mt-0.5">
                Pulls paginated NDR events from the Dellivery TMS sandbox with rate limiting and retry/backoff.
              </p>
            </div>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={Boolean(syncing) || !backendOnline}
                onClick={() => void handleSync('open')}
                className="inline-flex items-center gap-1.5 rounded-lg bg-teal-700 px-3 py-1.5 text-xs font-semibold text-white hover:bg-teal-800 disabled:opacity-50"
              >
                <RefreshCw className={cn('h-3.5 w-3.5', syncing === 'open' && 'animate-spin')} />
                Sync Open NDRs
              </button>
              <button
                type="button"
                disabled={Boolean(syncing) || !backendOnline}
                onClick={() => void handleSync('all')}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
              >
                <RefreshCw className={cn('h-3.5 w-3.5', syncing === 'all' && 'animate-spin')} />
                Sync All
              </button>
            </div>
          </div>

          {syncSummary && (
            <div className="flex flex-wrap items-center gap-x-4 gap-y-1 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-800">
              <CheckCircle2 className="h-4 w-4 shrink-0" />
              <span>
                Fetched <strong>{syncSummary.recordsReceived}</strong> records across{' '}
                <strong>{syncSummary.pagesFetched}</strong> pages · Inserted{' '}
                <strong>{syncSummary.inserted}</strong> · Updated{' '}
                <strong>{syncSummary.updated}</strong>
              </span>
            </div>
          )}
        </div>

        {/* Bonus: Live Pincode Serviceability Checker */}
        <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-2.5">
          <div className="flex items-center gap-2">
            <MapPin className="h-4 w-4 text-teal-700" />
            <h3 className="text-sm font-semibold text-slate-900">Pincode Serviceability Check</h3>
            <span className="ml-auto rounded bg-teal-50 px-1.5 py-0.5 text-[10px] font-semibold text-teal-700 border border-teal-200">
              Live TMS
            </span>
          </div>
          <form onSubmit={(e) => void handleCheckPincode(e)} className="flex gap-2">
            <input
              type="text"
              value={pincodeInput}
              onChange={(e) => setPincodeInput(e.target.value.replace(/\D/g, '').slice(0, 6))}
              placeholder="6-digit pincode (e.g. 560034)"
              className="flex-1 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-mono focus:border-teal-600 focus:outline-none"
            />
            <button
              type="submit"
              disabled={checkingPin || pincodeInput.length < 6 || !backendOnline}
              className="inline-flex items-center gap-1.5 rounded-lg bg-slate-900 px-3 py-1.5 text-xs font-semibold text-white hover:bg-slate-800 disabled:opacity-50"
            >
              {checkingPin && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              Check
            </button>
          </form>
          {pinResult && (
            <div
              className={cn(
                'flex items-center gap-2 rounded-lg border px-2.5 py-1.5 text-xs',
                pinResult.serviceable
                  ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                  : 'border-rose-200 bg-rose-50 text-rose-700'
              )}
            >
              {pinResult.serviceable ? (
                <CheckCircle2 className="h-3.5 w-3.5 shrink-0" />
              ) : (
                <XCircle className="h-3.5 w-3.5 shrink-0" />
              )}
              <span className="truncate">{pinResult.message}</span>
            </div>
          )}
          {pinError && <p className="text-xs text-rose-600">{pinError}</p>}
        </div>
      </div>

      {/* Filters + Table */}
      <div className="rounded-xl border border-slate-200 bg-white overflow-hidden">
        <div className="flex flex-wrap items-center gap-2 border-b border-slate-200 p-3 bg-slate-50/60">
          <div className="relative flex-1 min-w-[200px]">
            <Search className="absolute left-2.5 top-1/2 -translate-y-1/2 h-3.5 w-3.5 text-slate-400" />
            <input
              type="text"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
              }}
              placeholder="Search AWB, customer, city, pincode..."
              className="w-full rounded-lg border border-slate-200 bg-white pl-8 pr-3 py-1.5 text-xs focus:border-teal-600 focus:outline-none"
            />
          </div>

          <select
            value={sourceStatus}
            onChange={(e) => {
              setSourceStatus(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-700 focus:border-teal-600 focus:outline-none"
          >
            <option value="ALL">All Statuses</option>
            <option value="open">Open</option>
            <option value="closed">Closed</option>
          </select>

          <select
            value={reasonCode}
            onChange={(e) => {
              setReasonCode(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-700 focus:border-teal-600 focus:outline-none"
          >
            <option value="ALL">All Reasons</option>
            <option value="CUSTOMER_NOT_REACHABLE">Unreachable</option>
            <option value="FUTURE_DELIVERY_REQUESTED">Reschedule Req</option>
            <option value="COD_NOT_READY">COD Not Ready</option>
            <option value="ADDRESS_ISSUE">Address Issue</option>
            <option value="CUSTOMER_REFUSED">Refused</option>
          </select>

          <select
            value={brand}
            onChange={(e) => {
              setBrand(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-700 focus:border-teal-600 focus:outline-none"
          >
            <option value="ALL">All Brands</option>
            {brands.map((b) => (
              <option key={b.id} value={b.name}>
                {b.name}
              </option>
            ))}
          </select>

          <select
            value={language}
            onChange={(e) => {
              setLanguage(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-700 focus:border-teal-600 focus:outline-none"
          >
            <option value="ALL">All Languages</option>
            <option value="en">English</option>
            <option value="hinglish">Hinglish</option>
            <option value="hi">Hindi</option>
            <option value="ta">Tamil</option>
            <option value="unknown">Unspecified</option>
          </select>

          <select
            value={hasConversation}
            onChange={(e) => {
              setHasConversation(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-700 focus:border-teal-600 focus:outline-none"
          >
            <option value="ALL">Any Chat State</option>
            <option value="YES">Has Conversation</option>
            <option value="NO">Not Contacted</option>
          </select>

          <button
            type="button"
            onClick={() => void fetchNdrs()}
            className="rounded-lg border border-slate-200 bg-white p-1.5 text-slate-600 hover:bg-slate-100"
            title="Refresh"
          >
            <RefreshCw className={cn('h-3.5 w-3.5', loading && 'animate-spin')} />
          </button>
        </div>

        {error && (
          <div className="border-b border-rose-200 bg-rose-50 px-4 py-2 text-xs text-rose-700">
            {error}
          </div>
        )}

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-200 bg-slate-50 text-[11px] font-semibold uppercase tracking-wide text-slate-500">
              <tr>
                <th className="px-4 py-2.5">AWB / Brand</th>
                <th className="px-4 py-2.5">Customer & Location</th>
                <th className="px-4 py-2.5">Reason</th>
                <th className="px-4 py-2.5">Payment</th>
                <th className="px-4 py-2.5">Lang</th>
                <th className="px-4 py-2.5">Status</th>
                <th className="px-4 py-2.5">Attempted</th>
                <th className="px-4 py-2.5 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {items.length === 0 ? (
                <tr>
                  <td colSpan={8} className="px-4 py-12 text-center text-slate-500">
                    {loading
                      ? 'Loading NDR queue...'
                      : backendOnline
                        ? 'No NDR events match the current filters. Try clicking "Sync Open NDRs".'
                        : 'Backend (:8080) is offline.'}
                  </td>
                </tr>
              ) : (
                items.map((row) => (
                  <tr key={row.id} className="hover:bg-slate-50/80 transition-colors">
                    <td className="px-4 py-3">
                      <div className="font-mono font-semibold text-slate-900">{row.awb}</div>
                      <div className="text-[11px] text-slate-500">{row.brandName || '—'}</div>
                    </td>
                    <td className="px-4 py-3">
                      <div className="font-medium text-slate-800">
                        {row.customerName || '—'}
                      </div>
                      <div className="text-[11px] text-slate-500">
                        {row.city || '—'} {row.pincode ? `· ${row.pincode}` : ''}
                        {row.maskedPhone ? ` · ${row.maskedPhone}` : ''}
                      </div>
                    </td>
                    <td className="px-4 py-3">
                      <ReasonBadge reason={row.reasonCode} />
                    </td>
                    <td className="px-4 py-3 whitespace-nowrap">
                      <div className="font-medium text-slate-700 uppercase">
                        {row.paymentMode || '—'}
                      </div>
                      <div className="text-[11px] text-slate-500 tabular-nums">
                        {row.codAmount ? formatCurrency(row.codAmount) : '—'}
                      </div>
                    </td>
                    <td className="px-4 py-3">
                      <LanguagePill language={row.preferredLanguage} />
                    </td>
                    <td className="px-4 py-3">
                      <div className="flex flex-col items-start gap-1">
                        <ShipmentStatusPill status={row.shipmentStatus} />
                        {row.conversationOwnerType && (
                          <OwnerBadge ownerType={row.conversationOwnerType} />
                        )}
                      </div>
                    </td>
                    <td className="px-4 py-3 whitespace-nowrap text-[11px] text-slate-500">
                      {formatDateTime(row.attemptedAt)}
                    </td>
                    <td className="px-4 py-3 text-right whitespace-nowrap">
                      <div className="inline-flex items-center gap-1.5">
                        {row.conversationId ? (
                          <button
                            type="button"
                            onClick={() => onOpenInOps(row.conversationId!)}
                            className="inline-flex items-center gap-1 rounded-md border border-slate-200 bg-white px-2.5 py-1 text-[11px] font-semibold text-slate-700 hover:bg-slate-50"
                          >
                            <ExternalLink className="h-3 w-3" />
                            Ops
                          </button>
                        ) : null}
                        <button
                          type="button"
                          disabled={row.customerOptedOut}
                          onClick={() => onStartChat(row.awb, row.conversationId)}
                          className="inline-flex items-center gap-1 rounded-md bg-teal-700 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-teal-800 disabled:opacity-40"
                        >
                          <MessageSquarePlus className="h-3 w-3" />
                          {row.conversationId ? 'Open Chat' : 'Start AI Chat'}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {/* Pagination */}
        <div className="flex items-center justify-between border-t border-slate-200 bg-slate-50/60 px-4 py-2.5 text-xs text-slate-600">
          <span className="tabular-nums">
            Showing {items.length} of <strong>{totalItems}</strong> NDRs · Page{' '}
            {totalPages === 0 ? 0 : page + 1} of {totalPages}
          </span>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              disabled={page <= 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              className="inline-flex items-center gap-1 rounded-md border border-slate-200 bg-white px-2 py-1 hover:bg-slate-100 disabled:opacity-40"
            >
              <ChevronLeft className="h-3.5 w-3.5" /> Prev
            </button>
            <button
              type="button"
              disabled={page + 1 >= totalPages}
              onClick={() => setPage((p) => p + 1)}
              className="inline-flex items-center gap-1 rounded-md border border-slate-200 bg-white px-2 py-1 hover:bg-slate-100 disabled:opacity-40"
            >
              Next <ChevronRight className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
