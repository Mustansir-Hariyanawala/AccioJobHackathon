import { Bot, CheckCircle2, ShieldAlert, User, Clock } from 'lucide-react';
import {
  cn,
  formatAction,
  formatLanguage,
  formatReason,
  reasonBadgeClass,
} from '../lib/format';

export function ReasonBadge({ reason }: { reason?: string | null }) {
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-md border px-2 py-0.5 text-[11px] font-medium whitespace-nowrap',
        reasonBadgeClass(reason)
      )}
    >
      {formatReason(reason)}
    </span>
  );
}

export function StatusBadge({ status, optedOut }: { status?: string | null; optedOut?: boolean }) {
  if (optedOut) {
    return (
      <span className="inline-flex items-center gap-1 rounded-full border border-rose-200 bg-rose-50 px-2 py-0.5 text-[11px] font-semibold text-rose-700">
        <ShieldAlert className="h-3 w-3" />
        Opted Out
      </span>
    );
  }
  const s = (status ?? '').toUpperCase();
  if (s === 'ACTIVE') {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-full border border-teal-200 bg-teal-50 px-2 py-0.5 text-[11px] font-semibold text-teal-700">
        <span className="h-1.5 w-1.5 rounded-full bg-teal-500 animate-pulse" />
        Active
      </span>
    );
  }
  if (s === 'RESOLVED') {
    return (
      <span className="inline-flex items-center gap-1 rounded-full border border-emerald-200 bg-emerald-50 px-2 py-0.5 text-[11px] font-semibold text-emerald-700">
        <CheckCircle2 className="h-3 w-3" />
        Resolved
      </span>
    );
  }
  return (
    <span className="inline-flex items-center gap-1 rounded-full border border-slate-200 bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
      <Clock className="h-3 w-3" />
      {status || 'Pending'}
    </span>
  );
}

export function OwnerBadge({ ownerType }: { ownerType?: string | null }) {
  const isHuman = (ownerType ?? '').toUpperCase() === 'HUMAN';
  return (
    <span
      className={cn(
        'inline-flex items-center gap-1 rounded-md border px-1.5 py-0.5 text-[11px] font-medium',
        isHuman
          ? 'border-amber-200 bg-amber-50 text-amber-800'
          : 'border-teal-200 bg-teal-50 text-teal-700'
      )}
    >
      {isHuman ? <User className="h-3 w-3" /> : <Bot className="h-3 w-3" />}
      {isHuman ? 'Human' : 'AI'}
    </span>
  );
}

export function LanguagePill({ language }: { language?: string | null }) {
  return (
    <span className="inline-flex items-center rounded border border-slate-200 bg-slate-50 px-1.5 py-0.5 text-[10px] font-medium uppercase tracking-wide text-slate-600">
      {formatLanguage(language)}
    </span>
  );
}

export function OutcomeBadge({
  action,
  status,
}: {
  action?: string | null;
  status?: string | null;
}) {
  if (!action) return null;
  const s = (status ?? '').toUpperCase();
  const isFailed = s === 'FAILED';
  const isRto = action === 'CONFIRM_RTO' || action === 'OPT_OUT';
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-md border px-2 py-0.5 text-[11px] font-medium',
        isFailed
          ? 'border-rose-200 bg-rose-50 text-rose-700'
          : isRto
            ? 'border-slate-300 bg-slate-100 text-slate-700'
            : 'border-emerald-200 bg-emerald-50 text-emerald-700'
      )}
    >
      {formatAction(action)}
      {isFailed ? ' (Failed)' : ''}
    </span>
  );
}

export function ShipmentStatusPill({ status }: { status?: string | null }) {
  const s = (status ?? 'UNKNOWN').toUpperCase();
  const styles =
    s === 'REATTEMPT_SCHEDULED'
      ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
      : s === 'RTO_CONFIRMED'
        ? 'bg-rose-50 text-rose-700 border-rose-200'
        : s === 'NDR' || s === 'OPEN'
          ? 'bg-amber-50 text-amber-800 border-amber-200'
          : 'bg-slate-100 text-slate-700 border-slate-200';
  return (
    <span className={cn('inline-flex items-center rounded border px-2 py-0.5 text-[11px] font-medium', styles)}>
      {s.replaceAll('_', ' ')}
    </span>
  );
}
