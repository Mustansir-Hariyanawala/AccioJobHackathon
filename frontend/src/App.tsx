import { useCallback, useEffect, useState } from 'react';
import {
  BarChart3,
  ChevronDown,
  ChevronUp,
  Headset,
  Inbox,
  MessageCircle,
  RefreshCw,
  Store,
  Terminal,
  Truck,
  WifiOff,
} from 'lucide-react';
import { agentApi, backendApi } from './api/client';
import type { BrandResponse } from './types/api';
import { cn } from './lib/format';
import { OpsConsole } from './components/OpsConsole';
import { CustomerChat } from './components/CustomerChat';
import { NdrQueueView } from './components/NdrQueueView';
import { MetricsView } from './components/MetricsView';
import { BrandsView } from './components/BrandsView';

type TabKey = 'ops' | 'chat' | 'metrics' | 'queue' | 'brands';

interface ChatTarget {
  awb: string;
  conversationId?: string | null;
  autoStart?: boolean;
}

const TABS: Array<{ key: TabKey; label: string; icon: React.ComponentType<{ className?: string }> }> = [
  { key: 'ops', label: 'Ops Console', icon: Headset },
  { key: 'chat', label: 'Customer Chat', icon: MessageCircle },
  { key: 'queue', label: 'NDR Queue', icon: Inbox },
  { key: 'metrics', label: 'Metrics', icon: BarChart3 },
  { key: 'brands', label: 'Brands', icon: Store },
];

export function App() {
  const [tab, setTab] = useState<TabKey>('ops');
  const [backendOnline, setBackendOnline] = useState(false);
  const [agentOnline, setAgentOnline] = useState(false);
  const [checkingHealth, setCheckingHealth] = useState(true);
  const [showCommands, setShowCommands] = useState(false);

  const [brands, setBrands] = useState<BrandResponse[]>([]);
  const [selectedOpsConvId, setSelectedOpsConvId] = useState<string | null>(null);
  const [chatTarget, setChatTarget] = useState<ChatTarget | null>(null);

  const refreshBrands = useCallback(async () => {
    try {
      const list = await backendApi.listBrands();
      setBrands(list);
    } catch {
      // backend may be offline
    }
  }, []);

  const checkHealth = useCallback(async () => {
    setCheckingHealth(true);
    const [bRes, aRes] = await Promise.allSettled([
      backendApi.getStatus(),
      agentApi.getHealth(),
    ]);
    const backendStatus =
      bRes.status === 'fulfilled' ? String(bRes.value?.status ?? '').toLowerCase() : '';
    const agentStatus =
      aRes.status === 'fulfilled' ? String(aRes.value?.status ?? '').toLowerCase() : '';
    const bOk = ['running', 'up', 'ok'].includes(backendStatus);
    const aOk = ['ok', 'up', 'running'].includes(agentStatus);
    setBackendOnline(bOk);
    setAgentOnline(aOk);
    setCheckingHealth(false);
    if (bOk) {
      void refreshBrands();
    }
  }, [refreshBrands]);

  useEffect(() => {
    void checkHealth();
    const t = setInterval(() => void checkHealth(), 15000);
    return () => clearInterval(t);
  }, [checkHealth]);

  const handleOpenCustomerChat = useCallback((awb: string, conversationId?: string | null) => {
    setChatTarget({ awb, conversationId: conversationId ?? null, autoStart: !conversationId });
    setTab('chat');
  }, []);

  const handleOpenInOps = useCallback((conversationId: string) => {
    setSelectedOpsConvId(conversationId);
    setTab('ops');
  }, []);

  const handleChatTargetConsumed = useCallback(() => {
    setChatTarget(null);
  }, []);

  const anyOffline = !checkingHealth && (!backendOnline || !agentOnline);

  return (
    <div className="min-h-screen flex flex-col bg-[#F6F7F9] text-slate-900">
      {/* Top Navigation Bar */}
      <header className="sticky top-0 z-30 border-b border-slate-200 bg-white/95 backdrop-blur">
        <div className="mx-auto flex max-w-[1600px] items-center justify-between gap-4 px-4 py-2.5">
          {/* Brand Mark */}
          <div className="flex items-center gap-2.5 shrink-0">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-teal-700 text-white shadow-xs">
              <Truck className="h-4 w-4" />
            </div>
            <div className="leading-tight">
              <div className="text-sm font-bold tracking-tight text-slate-900">
                Dellivery NDR Rescue
              </div>
              <div className="text-[10px] font-medium text-slate-500">
                AI Orchestrator · Ops Command Center
              </div>
            </div>
          </div>

          {/* Primary Tabs */}
          <nav className="flex items-center gap-1 overflow-x-auto slim-scroll">
            {TABS.map(({ key, label, icon: Icon }) => {
              const active = tab === key;
              return (
                <button
                  key={key}
                  type="button"
                  onClick={() => setTab(key)}
                  className={cn(
                    'inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors whitespace-nowrap',
                    active
                      ? 'bg-teal-50 text-teal-800 border border-teal-200'
                      : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900 border border-transparent'
                  )}
                >
                  <Icon className="h-3.5 w-3.5" />
                  {label}
                </button>
              );
            })}
          </nav>

          {/* Service Health Pills */}
          <div className="flex items-center gap-2 shrink-0">
            <HealthPill label="Backend" port=":8080" online={backendOnline} checking={checkingHealth} />
            <HealthPill label="Agent" port=":8000" online={agentOnline} checking={checkingHealth} />
            <button
              type="button"
              onClick={() => void checkHealth()}
              className="rounded-lg border border-slate-200 bg-white p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-800"
              title="Re-check service health"
            >
              <RefreshCw className={cn('h-3.5 w-3.5', checkingHealth && 'animate-spin')} />
            </button>
          </div>
        </div>

        {/* Offline Service Helper Banner */}
        {anyOffline && (
          <div className="border-t border-amber-200 bg-amber-50">
            <div className="mx-auto max-w-[1600px] px-4 py-2">
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-amber-900">
                <div className="flex items-center gap-2">
                  <WifiOff className="h-4 w-4 text-amber-700 shrink-0" />
                  <span>
                    {!backendOnline && !agentOnline
                      ? 'Backend (:8080) and Agent service (:8000) are currently unreachable.'
                      : !backendOnline
                        ? 'Spring Boot Backend (:8080) is unreachable.'
                        : 'LangGraph Agent service (:8000) is unreachable.'}{' '}
                    Start missing services to load live data.
                  </span>
                </div>
                <button
                  type="button"
                  onClick={() => setShowCommands((v) => !v)}
                  className="inline-flex items-center gap-1 rounded-md border border-amber-300 bg-white/80 px-2.5 py-1 text-[11px] font-semibold text-amber-900 hover:bg-white"
                >
                  <Terminal className="h-3 w-3" />
                  {showCommands ? 'Hide commands' : 'Startup commands'}
                  {showCommands ? <ChevronUp className="h-3 w-3" /> : <ChevronDown className="h-3 w-3" />}
                </button>
              </div>
              {showCommands && (
                <div className="mt-2 grid grid-cols-1 gap-2 md:grid-cols-2 pb-1">
                  <div className="rounded-lg border border-amber-200 bg-white p-2.5 font-mono text-[11px] text-slate-800">
                    <div className="font-sans text-[10px] font-semibold uppercase tracking-wide text-slate-500 mb-1">
                      Backend (PowerShell)
                    </div>
                    <code>
                      cd backend; $env:JAVA_TOOL_OPTIONS="-Duser.timezone=Asia/Kolkata"; .\mvnw.cmd spring-boot:run
                    </code>
                  </div>
                  <div className="rounded-lg border border-amber-200 bg-white p-2.5 font-mono text-[11px] text-slate-800">
                    <div className="font-sans text-[10px] font-semibold uppercase tracking-wide text-slate-500 mb-1">
                      Agent Service (PowerShell)
                    </div>
                    <code>
                      cd agent_service; uvicorn app.main:app --port 8000 --workers 1
                    </code>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}
      </header>

      {/* Main Content Area */}
      <main className="mx-auto w-full max-w-[1600px] flex-1 p-4">
        {tab === 'ops' && (
          <OpsConsole
            backendOnline={backendOnline}
            initialConversationId={selectedOpsConvId}
            onOpenCustomerChat={(awb, convId) => handleOpenCustomerChat(awb, convId)}
            onGoToQueue={() => setTab('queue')}
            brands={brands.map((b) => b.name)}
          />
        )}

        {tab === 'chat' && (
          <CustomerChat
            initialTarget={chatTarget}
            onTargetConsumed={handleChatTargetConsumed}
            onOpenInOps={handleOpenInOps}
            agentOnline={agentOnline}
            backendOnline={backendOnline}
          />
        )}

        {tab === 'queue' && (
          <NdrQueueView
            brands={brands}
            backendOnline={backendOnline}
            onStartChat={handleOpenCustomerChat}
            onOpenInOps={handleOpenInOps}
          />
        )}

        {tab === 'metrics' && <MetricsView backendOnline={backendOnline} />}

        {tab === 'brands' && (
          <BrandsView
            brands={brands}
            backendOnline={backendOnline}
            onRefresh={refreshBrands}
          />
        )}
      </main>
    </div>
  );
}

function HealthPill({
  label,
  port,
  online,
  checking,
}: {
  label: string;
  port: string;
  online: boolean;
  checking: boolean;
}) {
  return (
    <span
      className={cn(
        'hidden sm:inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-medium',
        online
          ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
          : checking
            ? 'border-slate-200 bg-slate-50 text-slate-500'
            : 'border-rose-200 bg-rose-50 text-rose-700'
      )}
    >
      <span
        className={cn(
          'h-1.5 w-1.5 rounded-full',
          online ? 'bg-emerald-500' : checking ? 'bg-slate-400 animate-pulse' : 'bg-rose-500'
        )}
      />
      <span>{label}</span>
      <span className="font-mono text-[10px] opacity-70">{port}</span>
    </span>
  );
}

export default App;
