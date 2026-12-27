import { useState } from 'react';
import {
  AlertTriangle,
  Bell,
  Bot,
  CheckCircle2,
  ChevronDown,
  ChevronRight,
  MessageSquare,
  ShieldAlert,
  User,
  Wrench,
} from 'lucide-react';
import { cn, formatDateTime } from '../lib/format';
import type { TimelineEventResponse } from '../types/api';

function eventIcon(type: string) {
  if (type.includes('FAILED')) return <AlertTriangle className="h-3.5 w-3.5 text-rose-600" />;
  if (type.includes('OPT_OUT') || type.includes('OPTED_OUT'))
    return <ShieldAlert className="h-3.5 w-3.5 text-rose-600" />;
  if (type.includes('TAKEOVER') || type.includes('HUMAN'))
    return <User className="h-3.5 w-3.5 text-amber-600" />;
  if (type.includes('REMINDER')) return <Bell className="h-3.5 w-3.5 text-indigo-600" />;
  if (
    type === 'SCHEDULE_REATTEMPT' ||
    type === 'UPDATE_ADDRESS' ||
    type === 'SWITCH_TO_PREPAID' ||
    type === 'CONFIRM_RTO' ||
    type === 'CONVERSATION_RESOLVED'
  ) {
    return <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600" />;
  }
  if (type.includes('AI')) return <Bot className="h-3.5 w-3.5 text-teal-600" />;
  if (type.includes('MESSAGE')) return <MessageSquare className="h-3.5 w-3.5 text-sky-600" />;
  return <Wrench className="h-3.5 w-3.5 text-slate-500" />;
}

export function TimelineView({ events }: { events: TimelineEventResponse[] }) {
  const [expanded, setExpanded] = useState<Record<string, boolean>>({});

  if (events.length === 0) {
    return (
      <div className="rounded-lg border border-dashed border-slate-200 p-6 text-center text-xs text-slate-500">
        No timeline events recorded for this shipment yet.
      </div>
    );
  }

  return (
    <ol className="relative ml-2 border-l border-slate-200 pl-4 space-y-4">
      {events.map((ev) => {
        const isOpen = !!expanded[ev.id];
        const hasMeta = ev.metadata && Object.keys(ev.metadata).length > 0;
        return (
          <li key={ev.id} className="relative">
            <span className="absolute -left-[25px] top-0.5 flex h-5 w-5 items-center justify-center rounded-full border border-slate-200 bg-white shadow-xs">
              {eventIcon(ev.eventType)}
            </span>
            <div className="rounded-md border border-slate-200/80 bg-white p-2.5">
              <div className="flex items-start justify-between gap-2">
                <p className="text-xs font-semibold text-slate-800 leading-snug">
                  {ev.eventType.replaceAll('_', ' ')}
                </p>
                <span
                  className={cn(
                    'shrink-0 rounded px-1.5 py-0.5 text-[10px] font-medium uppercase tracking-wide',
                    ev.actorType === 'HUMAN'
                      ? 'bg-amber-50 text-amber-800'
                      : ev.actorType === 'AI'
                        ? 'bg-teal-50 text-teal-700'
                        : ev.actorType === 'CUSTOMER'
                          ? 'bg-sky-50 text-sky-700'
                          : 'bg-slate-100 text-slate-600'
                  )}
                >
                  {ev.actorType}
                </span>
              </div>
              {ev.description && (
                <p className="mt-1 text-[11px] text-slate-600">{ev.description}</p>
              )}
              <div className="mt-1.5 flex items-center justify-between gap-2 text-[10px] text-slate-400">
                <span className="tabular-nums">{formatDateTime(ev.createdAt)}</span>
                {hasMeta && (
                  <button
                    type="button"
                    onClick={() => setExpanded((prev) => ({ ...prev, [ev.id]: !prev[ev.id] }))}
                    className="inline-flex items-center gap-0.5 font-medium text-slate-500 hover:text-slate-800 cursor-pointer"
                  >
                    {isOpen ? (
                      <ChevronDown className="h-3 w-3" />
                    ) : (
                      <ChevronRight className="h-3 w-3" />
                    )}
                    Metadata
                  </button>
                )}
              </div>
              {isOpen && hasMeta && (
                <pre className="mt-2 overflow-x-auto rounded bg-slate-900 p-2 font-mono text-[10px] text-slate-100">
                  {JSON.stringify(ev.metadata, null, 2)}
                </pre>
              )}
            </div>
          </li>
        );
      })}
    </ol>
  );
}
