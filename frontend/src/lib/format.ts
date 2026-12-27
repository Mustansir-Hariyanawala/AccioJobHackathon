export function formatReason(reason?: string | null): string {
  switch (reason) {
    case 'CUSTOMER_NOT_REACHABLE':
      return 'Unreachable';
    case 'FUTURE_DELIVERY_REQUESTED':
      return 'Reschedule Req';
    case 'COD_NOT_READY':
      return 'COD Not Ready';
    case 'ADDRESS_ISSUE':
      return 'Address Issue';
    case 'CUSTOMER_REFUSED':
      return 'Refused';
    default:
      return reason ? reason.replaceAll('_', ' ') : 'Unknown';
  }
}

export function formatAction(action?: string | null): string {
  switch (action) {
    case 'SCHEDULE_REATTEMPT':
      return 'Reattempt Scheduled';
    case 'UPDATE_ADDRESS':
      return 'Address Updated';
    case 'SWITCH_TO_PREPAID':
      return 'Switched to Prepaid';
    case 'CONFIRM_RTO':
      return 'RTO Confirmed';
    case 'OPT_OUT':
      return 'Customer Opted Out';
    default:
      return action ? action.replaceAll('_', ' ') : '—';
  }
}

export function formatLanguage(lang?: string | null): string {
  switch ((lang ?? '').toLowerCase()) {
    case 'en':
      return 'English';
    case 'hinglish':
      return 'Hinglish';
    case 'hi':
      return 'Hindi';
    case 'ta':
      return 'Tamil';
    default:
      return lang ? lang : 'Unspecified';
  }
}

export function formatCurrency(amount?: number | null): string {
  if (amount === null || amount === undefined || Number.isNaN(Number(amount))) return '—';
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 0,
  }).format(Number(amount));
}

export function formatDateTime(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '—';
  return new Intl.DateTimeFormat('en-IN', {
    day: '2-digit',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
    hour12: true,
    timeZone: 'Asia/Kolkata',
  }).format(d);
}

export function formatTimeOnly(iso?: string | null): string {
  if (!iso) return '';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '';
  return new Intl.DateTimeFormat('en-IN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: true,
    timeZone: 'Asia/Kolkata',
  }).format(d);
}

export function formatRelative(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '—';
  const diffSec = Math.round((Date.now() - d.getTime()) / 1000);
  if (diffSec < 60) return 'just now';
  if (diffSec < 3600) return `${Math.floor(diffSec / 60)}m ago`;
  if (diffSec < 86400) return `${Math.floor(diffSec / 3600)}h ago`;
  return `${Math.floor(diffSec / 86400)}d ago`;
}

export function formatDurationMinutes(minutes?: number | null): string {
  if (minutes === null || minutes === undefined) return '—';
  if (minutes < 1) return `${Math.round(minutes * 60)}s`;
  if (minutes < 60) return `${minutes.toFixed(1)}m`;
  const h = Math.floor(minutes / 60);
  const m = Math.round(minutes % 60);
  return `${h}h ${m}m`;
}

export function getValidIstDeliveryDates(): Array<{ value: string; label: string }> {
  const out: Array<{ value: string; label: string }> = [];
  const nowIst = new Date(
    new Date().toLocaleString('en-US', { timeZone: 'Asia/Kolkata' })
  );
  for (let offset = 0; offset <= 3; offset++) {
    const d = new Date(nowIst);
    d.setDate(nowIst.getDate() + offset);
    if (d.getDay() === 0) continue; // No Sundays
    const yyyy = d.getFullYear();
    const mm = String(d.getMonth() + 1).padStart(2, '0');
    const dd = String(d.getDate()).padStart(2, '0');
    const value = `${yyyy}-${mm}-${dd}`;
    const label = d.toLocaleDateString('en-IN', {
      weekday: 'short',
      day: '2-digit',
      month: 'short',
    });
    out.push({
      value,
      label: offset === 0 ? `Today (${label})` : offset === 1 ? `Tomorrow (${label})` : label,
    });
  }
  return out;
}

export function reasonBadgeClass(reason?: string | null): string {
  switch (reason) {
    case 'CUSTOMER_NOT_REACHABLE':
      return 'bg-sky-50 text-sky-700 border-sky-200';
    case 'FUTURE_DELIVERY_REQUESTED':
      return 'bg-indigo-50 text-indigo-700 border-indigo-200';
    case 'COD_NOT_READY':
      return 'bg-amber-50 text-amber-800 border-amber-200';
    case 'ADDRESS_ISSUE':
      return 'bg-orange-50 text-orange-800 border-orange-200';
    case 'CUSTOMER_REFUSED':
      return 'bg-rose-50 text-rose-700 border-rose-200';
    default:
      return 'bg-slate-100 text-slate-700 border-slate-200';
  }
}

export function reminderTemplateForLanguage(lang?: string | null): string {
  switch ((lang ?? '').toLowerCase()) {
    case 'hinglish':
      return 'Reminder: aapka order pending hai. Reply kijiye taaki hum madad kar sakein.';
    case 'hi':
      return 'याद दिला रहे हैं: आपका ऑर्डर लंबित है। कृपया जवाब दें।';
    case 'ta':
      return 'நினைவூட்டல்: உங்கள் ஆர்டர் காத்திருக்கிறது. பதிலளியுங்கள்.';
    default:
      return 'Just a reminder: your order is waiting. Please reply so we can help.';
  }
}

export function cn(...classes: Array<string | false | null | undefined>): string {
  return classes.filter(Boolean).join(' ');
}
