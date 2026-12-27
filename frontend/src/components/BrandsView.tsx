import { useState } from 'react';
import { Loader2, RefreshCw, Store } from 'lucide-react';
import { ApiError, backendApi } from '../api/client';
import type { BrandResponse } from '../types/api';
import { cn } from '../lib/format';

interface BrandsViewProps {
  brands: BrandResponse[];
  backendOnline: boolean;
  onRefresh: () => Promise<void>;
}

const TONES: Array<{ value: 'friendly' | 'formal' | 'concise'; label: string; desc: string }> = [
  { value: 'friendly', label: 'Friendly', desc: 'Warm, empathetic D2C tone' },
  { value: 'formal', label: 'Formal', desc: 'Polite & structured copy' },
  { value: 'concise', label: 'Concise', desc: 'Short & direct prompts' },
];

export function BrandsView({ brands, backendOnline, onRefresh }: BrandsViewProps) {
  const [savingId, setSavingId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const handleUpdate = async (brand: BrandResponse, patch: { tone?: string; active?: boolean }) => {
    setSavingId(brand.id);
    setError(null);
    try {
      await backendApi.updateBrand(brand.id, patch);
      await onRefresh();
    } catch (err) {
      setError(err instanceof ApiError ? err.detail : 'Failed to update brand configuration.');
    } finally {
      setSavingId(null);
    }
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-sm font-semibold text-slate-900">Brand Configuration (G2)</h2>
          <p className="text-xs text-slate-500 mt-0.5">
            Configure conversation tone and active status per D2C brand. Persists directly to PostgreSQL.
          </p>
        </div>
        <button
          type="button"
          onClick={() => void onRefresh()}
          disabled={!backendOnline}
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
        >
          <RefreshCw className="h-3.5 w-3.5" />
          Refresh Brands
        </button>
      </div>

      {error && (
        <div className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-2 text-xs text-rose-700">
          {error}
        </div>
      )}

      {!backendOnline ? (
        <div className="rounded-xl border border-slate-200 bg-white p-10 text-center text-sm text-slate-600">
          Backend (:8080) is offline.
        </div>
      ) : brands.length === 0 ? (
        <div className="rounded-xl border border-slate-200 bg-white p-10 text-center text-xs text-slate-500">
          No brands seeded yet. Sync NDRs from the TMS sandbox to create brand profiles automatically.
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2 xl:grid-cols-3">
          {brands.map((brand) => {
            const rescuePct =
              brand.conversationCount > 0
                ? (brand.rescuedCount / brand.conversationCount) * 100
                : 0;
            const busy = savingId === brand.id;
            return (
              <div
                key={brand.id}
                className={cn(
                  'rounded-xl border bg-white p-4 space-y-4 transition-colors',
                  brand.active ? 'border-slate-200' : 'border-slate-200 opacity-75 bg-slate-50/70'
                )}
              >
                <div className="flex items-start justify-between gap-2">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-teal-50 text-teal-700 border border-teal-100">
                      <Store className="h-4 w-4" />
                    </div>
                    <div className="min-w-0">
                      <h3 className="truncate text-sm font-semibold text-slate-900">
                        {brand.name}
                      </h3>
                      <p className="text-[11px] text-slate-500">
                        Tone: <span className="capitalize font-medium">{brand.tone}</span>
                      </p>
                    </div>
                  </div>

                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => void handleUpdate(brand, { active: !brand.active })}
                    className={cn(
                      'inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[11px] font-semibold border transition-colors',
                      brand.active
                        ? 'border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100'
                        : 'border-slate-300 bg-slate-100 text-slate-600 hover:bg-slate-200'
                    )}
                  >
                    {busy && <Loader2 className="h-3 w-3 animate-spin" />}
                    {brand.active ? 'Active' : 'Paused'}
                  </button>
                </div>

                <div className="grid grid-cols-3 gap-2 text-center">
                  <div className="rounded-lg bg-slate-50 border border-slate-100 py-2">
                    <div className="text-[10px] font-medium text-slate-500 uppercase">NDRs</div>
                    <div className="text-sm font-bold text-slate-900 tabular-nums">
                      {brand.ndrCount}
                    </div>
                  </div>
                  <div className="rounded-lg bg-slate-50 border border-slate-100 py-2">
                    <div className="text-[10px] font-medium text-slate-500 uppercase">Chats</div>
                    <div className="text-sm font-bold text-slate-900 tabular-nums">
                      {brand.conversationCount}
                    </div>
                  </div>
                  <div className="rounded-lg bg-slate-50 border border-slate-100 py-2">
                    <div className="text-[10px] font-medium text-slate-500 uppercase">Rescued</div>
                    <div className="text-sm font-bold text-teal-700 tabular-nums">
                      {brand.conversationCount > 0 ? `${rescuePct.toFixed(0)}%` : '—'}
                    </div>
                  </div>
                </div>

                <div className="space-y-1.5">
                  <div className="text-[10px] font-semibold uppercase tracking-wide text-slate-400">
                    Voice & Tone
                  </div>
                  <div className="grid grid-cols-3 gap-1.5">
                    {TONES.map((t) => {
                      const selected = brand.tone === t.value;
                      return (
                        <button
                          key={t.value}
                          type="button"
                          disabled={busy || selected}
                          title={t.desc}
                          onClick={() => void handleUpdate(brand, { tone: t.value })}
                          className={cn(
                            'rounded-lg border px-2 py-1.5 text-[11px] font-medium transition-colors',
                            selected
                              ? 'border-teal-700 bg-teal-700 text-white'
                              : 'border-slate-200 bg-white text-slate-700 hover:border-teal-300 hover:bg-teal-50'
                          )}
                        >
                          {t.label}
                        </button>
                      );
                    })}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
