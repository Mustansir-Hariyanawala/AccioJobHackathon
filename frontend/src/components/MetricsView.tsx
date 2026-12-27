import { useCallback, useEffect, useState } from 'react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import {
  CheckCircle2,
  Clock,
  IndianRupee,
  RefreshCw,
  ShieldCheck,
  TrendingUp,
  UserCheck,
  Users,
} from 'lucide-react';
import { ApiError, backendApi } from '../api/client';
import type { OpsMetricsResponse } from '../types/api';
import {
  cn,
  formatAction,
  formatCurrency,
  formatDurationMinutes,
  formatLanguage,
  formatReason,
} from '../lib/format';

interface MetricsViewProps {
  backendOnline: boolean;
}

const CHART_COLORS = ['#0f766e', '#0284c7', '#6366f1', '#d97706', '#e11d48', '#64748b'];

export function MetricsView({ backendOnline }: MetricsViewProps) {
  const [metrics, setMetrics] = useState<OpsMetricsResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    if (!backendOnline) return;
    setLoading(true);
    setError(null);
    try {
      const data = await backendApi.getMetrics();
      setMetrics(data);
    } catch (err) {
      setError(err instanceof ApiError ? err.detail : 'Failed to load metrics.');
    } finally {
      setLoading(false);
    }
  }, [backendOnline]);

  useEffect(() => {
    void load();
    const t = setInterval(() => void load(), 10000);
    return () => clearInterval(t);
  }, [load]);

  if (!backendOnline) {
    return (
      <div className="rounded-xl border border-slate-200 bg-white p-10 text-center text-sm text-slate-600">
        Backend (:8080) is offline. Start the Spring Boot service to inspect live metrics.
      </div>
    );
  }

  const reasonData = metrics
    ? Object.entries(metrics.byReasonCode).map(([key, value]) => ({
        name: formatReason(key),
        value,
      }))
    : [];

  const languageData = metrics
    ? Object.entries(metrics.byLanguage).map(([key, value]) => ({
        name: formatLanguage(key),
        value,
      }))
    : [];

  const outcomeData = metrics
    ? Object.entries(metrics.byOutcome).map(([key, value]) => ({
        name: formatAction(key),
        value,
      }))
    : [];

  const brandData = metrics
    ? Object.entries(metrics.byBrand)
        .map(([name, value]) => ({ name, value }))
        .sort((a, b) => b.value - a.value)
        .slice(0, 8)
    : [];

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-3">
        <div>
          <h2 className="text-sm font-semibold text-slate-900">Ops Performance & Safety Metrics</h2>
          <p className="text-xs text-slate-500 mt-0.5">
            Live M5 & G1 metrics from PostgreSQL. Auto-refreshes every 10 seconds.
          </p>
        </div>
        <button
          type="button"
          onClick={() => void load()}
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
        >
          <RefreshCw className={cn('h-3.5 w-3.5', loading && 'animate-spin')} />
          Refresh
        </button>
      </div>

      {error && (
        <div className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-2 text-xs text-rose-700">
          {error}
        </div>
      )}

      {metrics && metrics.contacted === 0 && (
        <div className="rounded-lg border border-amber-200 bg-amber-50 px-4 py-2.5 text-xs text-amber-800">
          No customer conversations recorded yet. Sync NDRs and start a chat in{' '}
          <strong>Customer Chat</strong> to populate rescue rate, resolution time, and outcome charts.
        </div>
      )}

      {/* Primary KPI Grid */}
      <div className="grid grid-cols-2 gap-3 lg:grid-cols-6">
        <KpiCard
          label="Total NDRs"
          value={metrics ? metrics.totalNdrs.toLocaleString('en-IN') : '—'}
          sub={metrics ? `${metrics.openNdrs} open` : ''}
          icon={Users}
          accent="slate"
        />
        <KpiCard
          label="Contacted"
          value={metrics ? metrics.contacted.toLocaleString('en-IN') : '—'}
          sub={metrics ? `${metrics.contactRatePercent.toFixed(1)}% of NDRs` : ''}
          icon={UserCheck}
          accent="sky"
        />
        <KpiCard
          label="Resolved"
          value={metrics ? metrics.resolvedConversations.toLocaleString('en-IN') : '—'}
          sub={metrics ? `${metrics.resolutionRatePercent.toFixed(1)}% rate` : ''}
          icon={CheckCircle2}
          accent="teal"
        />
        <KpiCard
          label="Rescued %"
          value={metrics ? `${metrics.rescuedPercent.toFixed(1)}%` : '—'}
          sub={
            metrics
              ? `${metrics.rescuedCount} rescued · ${metrics.rtoCount} RTO`
              : 'Target > 70%'
          }
          icon={TrendingUp}
          accent="emerald"
        />
        <KpiCard
          label="Median Resolve"
          value={formatDurationMinutes(metrics?.medianTimeToResolveMinutes)}
          sub={
            metrics?.avgTimeToResolveMinutes != null
              ? `Avg ${formatDurationMinutes(metrics.avgTimeToResolveMinutes)}`
              : 'Target < 2h'
          }
          icon={Clock}
          accent="indigo"
        />
        <KpiCard
          label="Cost / Rescued"
          value={
            metrics && metrics.rescuedCount > 0
              ? `₹${metrics.estimatedCostPerRescuedInr.toFixed(2)}`
              : '—'
          }
          sub={
            metrics
              ? `Saved ${formatCurrency(metrics.estimatedRtoSavingsInr)}`
              : 'Target < ₹10'
          }
          icon={IndianRupee}
          accent="amber"
        />
      </div>

      {/* Charts Row 1 */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <ChartCard title="NDRs by Failure Reason" empty={reasonData.length === 0}>
          <ResponsiveContainer width="100%" height={240}>
            <BarChart data={reasonData} margin={{ top: 8, right: 16, left: 0, bottom: 16 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
              <XAxis
                dataKey="name"
                tick={{ fontSize: 11, fill: '#475569' }}
                angle={-12}
                textAnchor="end"
              />
              <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#475569' }} />
              <Tooltip />
              <Bar dataKey="value" fill="#0f766e" radius={[6, 6, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard title="Conversations by Language" empty={languageData.length === 0}>
          <ResponsiveContainer width="100%" height={240}>
            <PieChart>
              <Pie
                data={languageData}
                dataKey="value"
                nameKey="name"
                cx="50%"
                cy="50%"
                innerRadius={52}
                outerRadius={86}
                paddingAngle={3}
                label={({ name, value }) => `${name} (${value})`}
              >
                {languageData.map((_, i) => (
                  <Cell key={i} fill={CHART_COLORS[i % CHART_COLORS.length]} />
                ))}
              </Pie>
              <Tooltip />
            </PieChart>
          </ResponsiveContainer>
        </ChartCard>
      </div>

      {/* Charts Row 2 */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
        <ChartCard title="Write-back Outcomes" empty={outcomeData.length === 0}>
          <ResponsiveContainer width="100%" height={240}>
            <BarChart
              data={outcomeData}
              layout="vertical"
              margin={{ top: 8, right: 20, left: 20, bottom: 8 }}
            >
              <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
              <XAxis type="number" allowDecimals={false} tick={{ fontSize: 11, fill: '#475569' }} />
              <YAxis
                type="category"
                dataKey="name"
                width={130}
                tick={{ fontSize: 11, fill: '#475569' }}
              />
              <Tooltip />
              <Bar dataKey="value" fill="#0284c7" radius={[0, 6, 6, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>

        <ChartCard title="Top Brands by NDR Volume" empty={brandData.length === 0}>
          <ResponsiveContainer width="100%" height={240}>
            <BarChart data={brandData} margin={{ top: 8, right: 16, left: 0, bottom: 24 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
              <XAxis
                dataKey="name"
                tick={{ fontSize: 10, fill: '#475569' }}
                angle={-20}
                textAnchor="end"
              />
              <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: '#475569' }} />
              <Tooltip />
              <Bar dataKey="value" fill="#6366f1" radius={[6, 6, 0, 0]} />
            </BarChart>
          </ResponsiveContainer>
        </ChartCard>
      </div>

      {/* M6 Safety & Operations Guardrails Summary */}
      <div className="rounded-xl border border-slate-200 bg-white p-4">
        <div className="flex items-center gap-2 mb-3">
          <ShieldCheck className="h-4 w-4 text-teal-700" />
          <h3 className="text-sm font-semibold text-slate-900">Safety, Guardrails & Economics (M6 / G1)</h3>
        </div>
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-5 text-xs">
          <StatBox label="Human Takeovers" value={metrics?.humanTakeoverCount ?? 0} />
          <StatBox label="STOP Opt-Outs" value={metrics?.optedOutCount ?? 0} warn={(metrics?.optedOutCount ?? 0) > 0} />
          <StatBox label="Reminders Sent (max 1)" value={metrics?.reminderSentCount ?? 0} />
          <StatBox
            label="Failed Write-backs"
            value={metrics?.failedWritebacks ?? 0}
            danger={(metrics?.failedWritebacks ?? 0) > 0}
          />
          <StatBox
            label="Assumed RTO Cost"
            value={metrics ? `₹${metrics.rtoSavingsPerShipmentInr}/shpt` : '₹175/shpt'}
          />
        </div>
        <p className="mt-3 text-[11px] text-slate-500">
          Cost-per-rescued estimate uses ₹1.85 per contacted shipment (Groq LLM + messaging). RTO savings assumes the ₹175 midpoint of the ₹150–₹200 per-RTO cost range from the client brief. Phone numbers are masked as <code className="font-mono">XXXXXX1234</code> in APIs and LLM prompts.
        </p>
      </div>
    </div>
  );
}

function KpiCard({
  label,
  value,
  sub,
  icon: Icon,
  accent,
}: {
  label: string;
  value: string;
  sub: string;
  icon: React.ComponentType<{ className?: string }>;
  accent: 'slate' | 'sky' | 'teal' | 'emerald' | 'indigo' | 'amber';
}) {
  const accentMap: Record<typeof accent, string> = {
    slate: 'bg-slate-100 text-slate-700',
    sky: 'bg-sky-50 text-sky-700',
    teal: 'bg-teal-50 text-teal-700',
    emerald: 'bg-emerald-50 text-emerald-700',
    indigo: 'bg-indigo-50 text-indigo-700',
    amber: 'bg-amber-50 text-amber-700',
  };
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-3.5 space-y-2">
      <div className="flex items-center justify-between">
        <span className="text-[11px] font-medium text-slate-500">{label}</span>
        <span className={cn('rounded-lg p-1.5', accentMap[accent])}>
          <Icon className="h-3.5 w-3.5" />
        </span>
      </div>
      <div className="text-xl font-bold text-slate-900 tabular-nums">{value}</div>
      <div className="text-[11px] text-slate-500 truncate">{sub}</div>
    </div>
  );
}

function ChartCard({
  title,
  empty,
  children,
}: {
  title: string;
  empty: boolean;
  children: React.ReactNode;
}) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-4">
      <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-600 mb-3">{title}</h3>
      {empty ? (
        <div className="h-[240px] flex items-center justify-center text-xs text-slate-400">
          No data available yet.
        </div>
      ) : (
        children
      )}
    </div>
  );
}

function StatBox({
  label,
  value,
  warn,
  danger,
}: {
  label: string;
  value: string | number;
  warn?: boolean;
  danger?: boolean;
}) {
  return (
    <div
      className={cn(
        'rounded-lg border p-2.5',
        danger
          ? 'border-rose-200 bg-rose-50 text-rose-800'
          : warn
            ? 'border-amber-200 bg-amber-50 text-amber-900'
            : 'border-slate-200 bg-slate-50 text-slate-800'
      )}
    >
      <div className="text-[10px] font-medium uppercase tracking-wide opacity-75">{label}</div>
      <div className="mt-1 text-base font-bold tabular-nums">{value}</div>
    </div>
  );
}
