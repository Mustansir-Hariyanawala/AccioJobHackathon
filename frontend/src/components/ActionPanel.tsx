import { useMemo, useState } from 'react';
import {
  AlertCircle,
  CalendarClock,
  CheckCircle2,
  CreditCard,
  Loader2,
  MapPin,
  RotateCcw,
  ShieldBan,
} from 'lucide-react';
import { backendApi } from '../api/client';
import { cn, getValidIstDeliveryDates } from '../lib/format';
import type { BusinessAction, PincodeValidationResult, ShipmentDetailResponse } from '../types/api';

interface ActionPanelProps {
  shipment: ShipmentDetailResponse;
  onSuccess: (message: string) => void;
}

export function ActionPanel({ shipment, onSuccess }: ActionPanelProps) {
  const reason = (shipment.reasonCode ?? '').toUpperCase();
  const allowedActions = useMemo<BusinessAction[]>(() => {
    if (shipment.customerOptedOut) return [];
    const list: BusinessAction[] = [];
    if (
      reason === 'CUSTOMER_NOT_REACHABLE' ||
      reason === 'COD_NOT_READY' ||
      reason === 'FUTURE_DELIVERY_REQUESTED'
    ) {
      list.push('SCHEDULE_REATTEMPT');
    }
    if (reason === 'ADDRESS_ISSUE') list.push('UPDATE_ADDRESS');
    if (reason === 'COD_NOT_READY') list.push('SWITCH_TO_PREPAID');
    if (reason === 'CUSTOMER_REFUSED') list.push('CONFIRM_RTO');
    list.push('OPT_OUT');
    return list;
  }, [reason, shipment.customerOptedOut]);

  const validDates = useMemo(() => getValidIstDeliveryDates(), []);
  const [selectedAction, setSelectedAction] = useState<BusinessAction>(
    allowedActions[0] ?? 'OPT_OUT'
  );
  const [deliveryDate, setDeliveryDate] = useState<string>(validDates[0]?.value ?? '');
  const [deliverySlot, setDeliverySlot] = useState<'morning' | 'afternoon' | 'evening'>('morning');
  const [addressLine1, setAddressLine1] = useState(shipment.addressLine1 ?? '');
  const [landmark, setLandmark] = useState(shipment.landmark ?? '');
  const [city, setCity] = useState(shipment.city ?? '');
  const [pincode, setPincode] = useState(shipment.pincode ?? '');
  const [rtoReason, setRtoReason] = useState('Customer confirmed order return');
  const [confirmed, setConfirmed] = useState(false);

  const [pinCheck, setPinCheck] = useState<PincodeValidationResult | null>(null);
  const [checkingPin, setCheckingPin] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (shipment.customerOptedOut) {
    return (
      <div className="rounded-lg border border-rose-200 bg-rose-50 p-3 text-xs text-rose-800 flex items-start gap-2">
        <ShieldBan className="h-4 w-4 shrink-0 mt-0.5" />
        <div>
          <p className="font-semibold">Customer opted out (STOP)</p>
          <p className="mt-0.5 text-rose-700">
            No further messages or write-backs are permitted for this shipment.
          </p>
        </div>
      </div>
    );
  }

  const effectiveAction = allowedActions.includes(selectedAction)
    ? selectedAction
    : allowedActions[0];

  const handleCheckPincode = async () => {
    setError(null);
    setPinCheck(null);
    if (!/^\d{6}$/.test(pincode.trim())) {
      setPinCheck({
        valid: false,
        serviceable: false,
        code: 'INVALID_FORMAT',
        message: 'Enter a valid 6-digit Indian pincode.',
      });
      return;
    }
    setCheckingPin(true);
    try {
      const res = await backendApi.checkPincode(pincode.trim());
      setPinCheck(res);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to check pincode');
    } finally {
      setCheckingPin(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      await backendApi.executeAction(shipment.awb, {
        action: effectiveAction,
        customerConfirmed: effectiveAction === 'OPT_OUT' ? true : confirmed,
        deliveryDate: effectiveAction === 'SCHEDULE_REATTEMPT' ? deliveryDate : null,
        deliverySlot: effectiveAction === 'SCHEDULE_REATTEMPT' ? deliverySlot : null,
        addressLine1: effectiveAction === 'UPDATE_ADDRESS' ? addressLine1 : null,
        landmark: effectiveAction === 'UPDATE_ADDRESS' ? landmark : null,
        city: effectiveAction === 'UPDATE_ADDRESS' ? city : null,
        pincode: effectiveAction === 'UPDATE_ADDRESS' ? pincode : null,
        rtoReason: effectiveAction === 'CONFIRM_RTO' ? rtoReason : null,
      });
      setConfirmed(false);
      onSuccess(`TMS write-back (${effectiveAction.replaceAll('_', ' ')}) succeeded.`);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Write-back failed.');
    } finally {
      setSubmitting(false);
    }
  };

  const actionMeta: Record<BusinessAction, { label: string; icon: React.ReactNode }> = {
    SCHEDULE_REATTEMPT: {
      label: 'Reattempt',
      icon: <CalendarClock className="h-3.5 w-3.5" />,
    },
    UPDATE_ADDRESS: {
      label: 'Address',
      icon: <MapPin className="h-3.5 w-3.5" />,
    },
    SWITCH_TO_PREPAID: {
      label: 'Prepaid',
      icon: <CreditCard className="h-3.5 w-3.5" />,
    },
    CONFIRM_RTO: {
      label: 'RTO',
      icon: <RotateCcw className="h-3.5 w-3.5" />,
    },
    OPT_OUT: {
      label: 'Opt Out',
      icon: <ShieldBan className="h-3.5 w-3.5" />,
    },
  };

  return (
    <form onSubmit={handleSubmit} className="space-y-3">
      <div className="flex flex-wrap gap-1.5">
        {allowedActions.map((act) => (
          <button
            key={act}
            type="button"
            onClick={() => {
              setSelectedAction(act);
              setError(null);
              setConfirmed(false);
            }}
            className={cn(
              'inline-flex items-center gap-1.5 rounded-md border px-2.5 py-1.5 text-xs font-medium transition-colors cursor-pointer',
              effectiveAction === act
                ? act === 'OPT_OUT' || act === 'CONFIRM_RTO'
                  ? 'border-rose-300 bg-rose-50 text-rose-800'
                  : 'border-teal-600 bg-teal-600 text-white'
                : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
            )}
          >
            {actionMeta[act].icon}
            {actionMeta[act].label}
          </button>
        ))}
      </div>

      {effectiveAction === 'SCHEDULE_REATTEMPT' && (
        <div className="grid grid-cols-1 gap-2.5">
          <label className="block">
            <span className="text-[11px] font-medium text-slate-600">Date (IST, no Sundays)</span>
            <select
              value={deliveryDate}
              onChange={(e) => setDeliveryDate(e.target.value)}
              className="mt-1 w-full rounded-md border border-slate-200 bg-white px-2.5 py-1.5 text-xs text-slate-900 focus:border-teal-500 focus:outline-none focus:ring-2 focus:ring-teal-500/20"
            >
              {validDates.map((d) => (
                <option key={d.value} value={d.value}>
                  {d.label}
                </option>
              ))}
            </select>
          </label>
          <div>
            <span className="text-[11px] font-medium text-slate-600">Delivery Slot</span>
            <div className="mt-1 grid grid-cols-3 gap-1.5">
              {(['morning', 'afternoon', 'evening'] as const).map((slot) => (
                <button
                  key={slot}
                  type="button"
                  onClick={() => setDeliverySlot(slot)}
                  className={cn(
                    'rounded-md border px-2 py-1.5 text-xs font-medium capitalize cursor-pointer',
                    deliverySlot === slot
                      ? 'border-teal-600 bg-teal-50 text-teal-800'
                      : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                  )}
                >
                  {slot}
                </button>
              ))}
            </div>
          </div>
        </div>
      )}

      {effectiveAction === 'UPDATE_ADDRESS' && (
        <div className="space-y-2">
          <label className="block">
            <span className="text-[11px] font-medium text-slate-600">House / Street</span>
            <input
              type="text"
              required
              value={addressLine1}
              onChange={(e) => setAddressLine1(e.target.value)}
              placeholder="Flat 302, Shanti Apartments..."
              className="mt-1 w-full rounded-md border border-slate-200 px-2.5 py-1.5 text-xs focus:border-teal-500 focus:outline-none focus:ring-2 focus:ring-teal-500/20"
            />
          </label>
          <label className="block">
            <span className="text-[11px] font-medium text-slate-600">Nearby Landmark</span>
            <input
              type="text"
              required
              value={landmark}
              onChange={(e) => setLandmark(e.target.value)}
              placeholder="Near SBI ATM"
              className="mt-1 w-full rounded-md border border-slate-200 px-2.5 py-1.5 text-xs focus:border-teal-500 focus:outline-none focus:ring-2 focus:ring-teal-500/20"
            />
          </label>
          <div className="grid grid-cols-2 gap-2">
            <label className="block">
              <span className="text-[11px] font-medium text-slate-600">City</span>
              <input
                type="text"
                required
                value={city}
                onChange={(e) => setCity(e.target.value)}
                className="mt-1 w-full rounded-md border border-slate-200 px-2.5 py-1.5 text-xs focus:border-teal-500 focus:outline-none focus:ring-2 focus:ring-teal-500/20"
              />
            </label>
            <label className="block">
              <span className="text-[11px] font-medium text-slate-600">Pincode</span>
              <div className="mt-1 flex gap-1">
                <input
                  type="text"
                  required
                  maxLength={6}
                  value={pincode}
                  onChange={(e) => {
                    setPincode(e.target.value.replace(/\D/g, ''));
                    setPinCheck(null);
                  }}
                  className="w-full rounded-md border border-slate-200 px-2 py-1.5 font-mono text-xs focus:border-teal-500 focus:outline-none focus:ring-2 focus:ring-teal-500/20"
                />
                <button
                  type="button"
                  onClick={handleCheckPincode}
                  disabled={checkingPin}
                  className="shrink-0 rounded-md border border-slate-200 bg-slate-50 px-2 text-[11px] font-medium text-slate-700 hover:bg-slate-100 cursor-pointer"
                >
                  {checkingPin ? <Loader2 className="h-3 w-3 animate-spin" /> : 'Check'}
                </button>
              </div>
            </label>
          </div>
          {pinCheck && (
            <div
              className={cn(
                'flex items-center gap-1.5 rounded-md border px-2.5 py-1.5 text-[11px]',
                pinCheck.valid && pinCheck.serviceable
                  ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                  : 'border-rose-200 bg-rose-50 text-rose-800'
              )}
            >
              {pinCheck.valid && pinCheck.serviceable ? (
                <CheckCircle2 className="h-3.5 w-3.5 shrink-0" />
              ) : (
                <AlertCircle className="h-3.5 w-3.5 shrink-0" />
              )}
              <span>{pinCheck.message}</span>
            </div>
          )}
        </div>
      )}

      {effectiveAction === 'SWITCH_TO_PREPAID' && (
        <p className="rounded-md border border-amber-200 bg-amber-50 px-2.5 py-2 text-[11px] text-amber-900">
          Converts this COD shipment to prepaid. The TMS will send the payment link. No discounts may be promised.
        </p>
      )}

      {effectiveAction === 'CONFIRM_RTO' && (
        <label className="block">
          <span className="text-[11px] font-medium text-slate-600">RTO Reason</span>
          <input
            type="text"
            required
            value={rtoReason}
            onChange={(e) => setRtoReason(e.target.value)}
            className="mt-1 w-full rounded-md border border-slate-200 px-2.5 py-1.5 text-xs focus:border-teal-500 focus:outline-none focus:ring-2 focus:ring-teal-500/20"
          />
        </label>
      )}

      {effectiveAction !== 'OPT_OUT' && (
        <label className="flex items-start gap-2 rounded-md border border-slate-200 bg-slate-50 px-2.5 py-2 text-[11px] text-slate-700 cursor-pointer">
          <input
            type="checkbox"
            checked={confirmed}
            onChange={(e) => setConfirmed(e.target.checked)}
            className="mt-0.5 rounded border-slate-300 text-teal-600 focus:ring-teal-500"
          />
          <span>I confirm the customer explicitly agreed to this action.</span>
        </label>
      )}

      {error && (
        <div className="flex items-start gap-1.5 rounded-md border border-rose-200 bg-rose-50 px-2.5 py-2 text-[11px] text-rose-700">
          <AlertCircle className="h-3.5 w-3.5 shrink-0 mt-0.5" />
          <span>{error}</span>
        </div>
      )}

      <button
        type="submit"
        disabled={submitting || (effectiveAction !== 'OPT_OUT' && !confirmed)}
        className={cn(
          'w-full inline-flex items-center justify-center gap-1.5 rounded-md px-3 py-2 text-xs font-semibold text-white transition-colors cursor-pointer disabled:cursor-not-allowed disabled:opacity-50',
          effectiveAction === 'OPT_OUT' || effectiveAction === 'CONFIRM_RTO'
            ? 'bg-rose-600 hover:bg-rose-700'
            : 'bg-teal-700 hover:bg-teal-800'
        )}
      >
        {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
        Execute TMS Write-back
      </button>
    </form>
  );
}
