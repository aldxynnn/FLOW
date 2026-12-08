import { useCallback, useEffect, useRef, useState } from 'react';
import {
  CheckCircle2,
  Clock,
  Command,
  Copy,
  Crosshair,
  Loader2,
  MessageSquare,
  Mic,
  MicOff,
  Send,
  Sparkles,
  Terminal,
  X
} from 'lucide-react';
import { executeAiDispatchCommand } from '../../api/ops';
import type { AiDispatchCommandResponse, ExecutionTraceStep } from '../../api/types';
import { canOperateSimulator } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

interface BrowserSpeechRecognitionEvent {
  resultIndex: number;
  results: {
    length: number;
    [index: number]: {
      isFinal: boolean;
      [altIndex: number]: {
        transcript: string;
      };
    };
  };
}

interface BrowserSpeechRecognition {
  lang: string;
  continuous: boolean;
  interimResults: boolean;
  onresult: ((event: BrowserSpeechRecognitionEvent) => void) | null;
  onerror: ((event: { error?: string }) => void) | null;
  onend: (() => void) | null;
  start: () => void;
  stop: () => void;
}

type SpeechRecognitionCtor = new () => BrowserSpeechRecognition;

function getSpeechRecognitionCtor(): SpeechRecognitionCtor | null {
  if (typeof window === 'undefined') return null;
  const win = window as unknown as {
    SpeechRecognition?: SpeechRecognitionCtor;
    webkitSpeechRecognition?: SpeechRecognitionCtor;
  };
  return win.SpeechRecognition ?? win.webkitSpeechRecognition ?? null;
}

interface ExampleCommandChip {
  label: string;
  command: string;
  locale: 'id-ID' | 'en-US';
  tag: string;
}

const EXAMPLE_COMMANDS: ExampleCommandChip[] = [
  {
    label: 'Banjir Cikampek + Reroute + Draft Notifikasi',
    command: 'Banjir Cikampek, alihkan truk & draft notifikasi keterlambatan 15 menit',
    locale: 'id-ID',
    tag: 'ID • Multi-Tool'
  },
  {
    label: 'Prioritize Cold-Chain Fleet',
    command: 'Prioritize cold-chain fleet and check cold-chain status',
    locale: 'en-US',
    tag: 'EN • Cold-Chain'
  },
  {
    label: 'Find Rescue Vehicle (SIM-01)',
    command: 'Find rescue vehicle for SIM-01',
    locale: 'en-US',
    tag: 'EN • Rescue'
  }
];

function getCategoryStyle(category: string): string {
  const upper = category.toUpperCase();
  if (upper.includes('HAZARD') || upper.includes('SPATIAL')) {
    return 'border-red-200 bg-red-50 text-red-700';
  }
  if (upper.includes('ROUTING') || upper.includes('OSRM')) {
    return 'border-amber-200 bg-amber-50 text-amber-800';
  }
  if (upper.includes('COLD')) {
    return 'border-sky-200 bg-sky-50 text-sky-800';
  }
  if (upper.includes('RESCUE')) {
    return 'border-blue-200 bg-blue-50 text-blue-700';
  }
  if (upper.includes('COMMS') || upper.includes('SLA')) {
    return 'border-slate-200 bg-slate-100 text-slate-700';
  }
  return 'border-emerald-200 bg-emerald-50 text-emerald-800';
}

function formatArgsInline(args: Record<string, unknown>): string {
  const entries = Object.entries(args ?? {});
  if (entries.length === 0) return '()';
  return (
    '(' +
    entries
      .map(([k, v]) => `${k}: ${typeof v === 'string' ? `"${v}"` : String(v)}`)
      .join(', ') +
    ')'
  );
}

export function AiDispatcherPalette() {
  const user = useAuthStore((s) => s.user);
  const open = useOpsStore((s) => s.aiPaletteOpen);
  const setOpen = useOpsStore((s) => s.setAiPaletteOpen);
  const history = useOpsStore((s) => s.aiDispatchHistory);
  const pushAiDispatchResult = useOpsStore((s) => s.pushAiDispatchResult);
  const applySimulatorTick = useOpsStore((s) => s.applySimulatorTick);
  const setMapHighlights = useOpsStore((s) => s.setMapHighlights);
  const clearMapHighlights = useOpsStore((s) => s.clearMapHighlights);
  const focusMapOn = useOpsStore((s) => s.focusMapOn);
  const setActiveView = useOpsStore((s) => s.setActiveView);
  const addToast = useOpsStore((s) => s.addToast);

  const [input, setInput] = useState('');
  const [locale, setLocale] = useState<'id-ID' | 'en-US'>('id-ID');
  const [listening, setListening] = useState(false);
  const [speechError, setSpeechError] = useState<string | null>(null);
  const [running, setRunning] = useState(false);
  const [activeResult, setActiveResult] = useState<AiDispatchCommandResponse | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const recognitionRef = useRef<BrowserSpeechRecognition | null>(null);
  const inputRef = useRef<HTMLInputElement | null>(null);

  const allowed = canOperateSimulator(user?.role);
  const speechSupported = getSpeechRecognitionCtor() !== null;

  // Global Ctrl+K / Cmd+K shortcut + Escape close
  useEffect(() => {
    if (!allowed) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
        event.preventDefault();
        setOpen(!useOpsStore.getState().aiPaletteOpen);
      } else if (event.key === 'Escape' && useOpsStore.getState().aiPaletteOpen) {
        setOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [allowed, setOpen]);

  // Autofocus input when palette opens
  useEffect(() => {
    if (open) {
      setTimeout(() => inputRef.current?.focus(), 40);
    } else if (recognitionRef.current) {
      try {
        recognitionRef.current.stop();
      } catch {
        // Ignore stop errors
      }
      setListening(false);
    }
  }, [open]);

  const applyMapMutation = useCallback(
    (result: AiDispatchCommandResponse, switchToOverview = true) => {
      if (result.simulatorState) {
        applySimulatorTick(result.simulatorState);
      }
      const mutation = result.mapMutation;
      if (mutation) {
        setMapHighlights(
          mutation.highlightedVehicleIds ?? [],
          mutation.highlightedHazardId ?? null
        );
        if (
          typeof mutation.focusLatitude === 'number' &&
          typeof mutation.focusLongitude === 'number'
        ) {
          if (switchToOverview) {
            setActiveView('overview');
          }
          focusMapOn(
            mutation.focusLatitude,
            mutation.focusLongitude,
            mutation.focusLabel ?? 'AI Dispatch Focus',
            mutation.focusZoom ?? 10.5
          );
        }
      }
    },
    [applySimulatorTick, focusMapOn, setActiveView, setMapHighlights]
  );

  const runCommand = useCallback(
    async (rawCommand: string, commandLocale: 'id-ID' | 'en-US' = locale) => {
      const trimmed = rawCommand.trim();
      if (!trimmed || running) return;
      setRunning(true);
      setErrorMessage(null);
      setInput(trimmed);
      setLocale(commandLocale);

      try {
        const result = await executeAiDispatchCommand({
          command: trimmed,
          locale: commandLocale
        });
        setActiveResult(result);
        pushAiDispatchResult(result);
        applyMapMutation(result, true);
        addToast(
          `AI Dispatcher executed ${result.executionTrace.length} tool(s) in ${result.totalDurationMs}ms`,
          'success'
        );
      } catch (err) {
        const msg =
          err instanceof Error ? err.message : 'Unable to execute AI dispatch command';
        setErrorMessage(msg);
        addToast(msg, 'error');
      } finally {
        setRunning(false);
      }
    },
    [addToast, applyMapMutation, locale, pushAiDispatchResult, running]
  );

  const toggleVoiceInput = () => {
    setSpeechError(null);
    if (listening) {
      try {
        recognitionRef.current?.stop();
      } catch {
        // Ignore stop errors
      }
      setListening(false);
      return;
    }

    const Ctor = getSpeechRecognitionCtor();
    if (!Ctor) {
      setSpeechError(
        'Web Speech API is not supported in this browser. Use text input or one-click command chips below.'
      );
      return;
    }

    const recognition = new Ctor();
    recognition.lang = locale;
    recognition.continuous = false;
    recognition.interimResults = true;

    let finalTranscript = '';

    recognition.onresult = (event: BrowserSpeechRecognitionEvent) => {
      let interim = '';
      for (let i = event.resultIndex; i < event.results.length; i++) {
        const res = event.results[i];
        const transcript = res?.[0]?.transcript ?? '';
        if (res?.isFinal) {
          finalTranscript += transcript;
        } else {
          interim += transcript;
        }
      }
      const combined = (finalTranscript || interim).trim();
      if (combined) {
        setInput(combined);
      }
      if (finalTranscript.trim()) {
        setListening(false);
        void runCommand(finalTranscript.trim(), locale);
      }
    };

    recognition.onerror = (event) => {
      setListening(false);
      setSpeechError(
        event?.error === 'not-allowed'
          ? 'Microphone permission denied. Allow microphone access or type your command.'
          : `Voice recognition stopped (${event?.error ?? 'unavailable'}).`
      );
    };

    recognition.onend = () => {
      setListening(false);
    };

    recognitionRef.current = recognition;
    try {
      recognition.start();
      setListening(true);
    } catch {
      setListening(false);
      setSpeechError('Unable to start microphone capture.');
    }
  };

  if (!allowed || !open) return null;

  const displayedResult = activeResult ?? history[0] ?? null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center bg-slate-900/40 px-4 pt-14 backdrop-blur-[2px]"
      role="dialog"
      aria-modal="true"
      aria-label="AI Voice Dispatcher Command Palette"
      onClick={(e) => {
        if (e.target === e.currentTarget) setOpen(false);
      }}
    >
      <div className="flex max-h-[82vh] w-full max-w-2xl flex-col overflow-hidden rounded-2xl border border-flow-border bg-white shadow-2xl">
        {/* Header */}
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-flow-border bg-flow-surface px-4 py-3">
          <div className="flex items-center gap-2">
            <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-flow-green text-white">
              <Sparkles className="h-4 w-4" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <h2 className="text-sm font-bold text-flow-ink">
                  AI Operations Dispatcher
                </h2>
                <span className="rounded border border-flow-border bg-white px-1.5 py-0.5 text-[10px] font-semibold text-flow-muted">
                  Ctrl+K
                </span>
              </div>
              <p className="text-[11px] text-flow-muted">
                Voice &amp; natural-language tool calling across PostGIS, OSRM detouring, Cold-Chain, and Rescue
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <div className="inline-flex rounded-lg border border-flow-border bg-white p-0.5 text-[11px] font-semibold">
              <button
                type="button"
                onClick={() => setLocale('id-ID')}
                className={`rounded-md px-2 py-0.5 transition ${
                  locale === 'id-ID'
                    ? 'bg-flow-green text-white'
                    : 'text-flow-muted hover:text-flow-ink'
                }`}
              >
                ID
              </button>
              <button
                type="button"
                onClick={() => setLocale('en-US')}
                className={`rounded-md px-2 py-0.5 transition ${
                  locale === 'en-US'
                    ? 'bg-flow-green text-white'
                    : 'text-flow-muted hover:text-flow-ink'
                }`}
              >
                EN
              </button>
            </div>

            <button
              type="button"
              onClick={() => setOpen(false)}
              aria-label="Close AI Dispatcher"
              className="rounded-lg border border-flow-border bg-white p-1.5 text-flow-muted hover:bg-slate-50 hover:text-flow-ink"
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        {/* Command Input Bar */}
        <form
          onSubmit={(e) => {
            e.preventDefault();
            void runCommand(input, locale);
          }}
          className="border-b border-flow-border px-4 py-3"
        >
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={toggleVoiceInput}
              disabled={running}
              title={
                speechSupported
                  ? listening
                    ? 'Stop listening'
                    : `Start voice command (${locale})`
                  : 'Web Speech API unavailable in this browser'
              }
              aria-label={listening ? 'Stop voice input' : 'Start voice input'}
              className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl border transition ${
                listening
                  ? 'border-red-300 bg-red-600 text-white'
                  : 'border-flow-border bg-flow-surface text-flow-ink hover:border-flow-green hover:text-flow-green'
              }`}
            >
              {listening ? <MicOff className="h-4 w-4" /> : <Mic className="h-4 w-4" />}
            </button>

            <input
              ref={inputRef}
              type="text"
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder={
                locale === 'id-ID'
                  ? 'Contoh: "Banjir Cikampek, alihkan truk" atau "Prioritas cold chain"...'
                  : 'Example: "Flood near Cikampek, reroute trucks" or "Find rescue vehicle for SIM-01"...'
              }
              className="h-10 min-w-0 flex-1 rounded-xl border border-flow-border bg-white px-3 text-sm text-flow-ink placeholder:text-flow-muted focus:border-flow-green focus:outline-none"
              maxLength={500}
            />

            <button
              type="submit"
              disabled={running || !input.trim()}
              className="inline-flex h-10 items-center gap-1.5 rounded-xl bg-flow-green px-4 text-xs font-semibold text-white transition hover:bg-flow-green-dark disabled:cursor-not-allowed disabled:opacity-50"
            >
              {running ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                <Send className="h-3.5 w-3.5" />
              )}
              <span>{running ? 'Running' : 'Dispatch'}</span>
            </button>
          </div>

          {listening && (
            <div className="mt-2 flex items-center gap-2 rounded-lg border border-red-200 bg-red-50 px-2.5 py-1.5 text-xs font-medium text-red-700">
              <span className="h-2 w-2 rounded-full bg-red-600" />
              Listening ({locale}) — speak an operational command...
            </div>
          )}

          {speechError && (
            <div className="mt-2 rounded-lg border border-amber-200 bg-amber-50 px-2.5 py-1.5 text-xs text-amber-800">
              {speechError}
            </div>
          )}

          {/* 3 One-Click Recruiter Example Chips */}
          <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
            <span className="text-[11px] font-semibold text-flow-muted">Try now:</span>
            {EXAMPLE_COMMANDS.map((chip) => (
              <button
                key={chip.label}
                type="button"
                disabled={running}
                onClick={() => void runCommand(chip.command, chip.locale)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-flow-border bg-flow-surface px-2.5 py-1 text-[11px] font-medium text-flow-ink transition hover:border-flow-green hover:bg-flow-green-soft hover:text-flow-green-dark disabled:opacity-50"
              >
                <span className="rounded bg-white px-1 py-0.5 text-[9px] font-bold text-flow-muted">
                  {chip.tag}
                </span>
                <span>{chip.label}</span>
              </button>
            ))}
          </div>
        </form>

        {/* Live Agent Execution Trace Body */}
        <div className="flex-1 space-y-4 overflow-y-auto px-4 py-4">
          {errorMessage && (
            <div
              role="alert"
              className="rounded-xl border border-red-200 bg-red-50 px-3 py-2.5 text-xs text-red-800"
            >
              {errorMessage}
            </div>
          )}

          {running && (
            <div className="flex items-center gap-3 rounded-xl border border-flow-border bg-flow-surface p-3.5 text-xs text-flow-ink">
              <Loader2 className="h-4 w-4 animate-spin text-flow-green" />
              <div>
                <div className="font-semibold">
                  Agent executing RBAC-validated backend tools…
                </div>
                <div className="text-[11px] text-flow-muted">
                  Evaluating spatial corridors, detour routes, and live fleet state
                </div>
              </div>
            </div>
          )}

          {!running && !displayedResult && (
            <div className="rounded-xl border border-dashed border-flow-border bg-flow-surface/50 p-6 text-center">
              <Command className="mx-auto h-6 w-6 text-flow-muted" />
              <div className="mt-2 text-xs font-semibold text-flow-ink">
                Ready for Voice or Text Dispatch
              </div>
              <p className="mt-1 text-[11px] text-flow-muted">
                Every command executes real backend logic (PostGIS/hazard zones, OSRM detouring, cold-chain prioritization, rescue optimization) and logs a step-by-step trace.
              </p>
            </div>
          )}

          {displayedResult && (
            <div className="space-y-3.5">
              {/* Summary & Provider Banner */}
              <div className="rounded-xl border border-flow-border bg-flow-surface p-3.5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <CheckCircle2 className="h-4 w-4 text-flow-green" />
                    <span className="text-xs font-bold text-flow-ink">
                      Live Agent Execution Trace
                    </span>
                    <span
                      className={`rounded-full border px-2 py-0.5 text-[10px] font-semibold ${
                        displayedResult.provider === 'GEMINI_FUNCTION_CALLING'
                          ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                          : 'border-slate-200 bg-white text-slate-700'
                      }`}
                    >
                      {displayedResult.provider === 'GEMINI_FUNCTION_CALLING'
                        ? 'Gemini Function Calling'
                        : 'Deterministic Local Fallback'}
                    </span>
                  </div>

                  <div className="flex items-center gap-2 text-[11px] text-flow-muted tabular-nums">
                    <span className="inline-flex items-center gap-1">
                      <Clock className="h-3 w-3" />
                      {displayedResult.totalDurationMs} ms
                    </span>
                    <span>•</span>
                    <span>
                      {displayedResult.executionTrace.length} tool
                      {displayedResult.executionTrace.length === 1 ? '' : 's'}
                    </span>
                  </div>
                </div>

                <p className="mt-2 text-xs leading-relaxed text-flow-ink">
                  {displayedResult.summary}
                </p>

                {displayedResult.fallbackReason && (
                  <p className="mt-1.5 text-[11px] text-flow-muted">
                    Mode note: {displayedResult.fallbackReason}
                  </p>
                )}

                {/* Map Mutation Controls */}
                {(displayedResult.mapMutation.highlightedVehicleIds.length > 0 ||
                  displayedResult.mapMutation.highlightedHazardId) && (
                  <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2 border-t border-flow-border-soft pt-2.5">
                    <div className="flex flex-wrap items-center gap-1.5 text-[11px] text-flow-ink-soft">
                      <span className="font-semibold text-flow-ink">3D Map Updated:</span>
                      {displayedResult.mapMutation.highlightedHazardId && (
                        <span className="rounded bg-red-50 px-1.5 py-0.5 font-mono text-[10px] font-semibold text-red-700">
                          Hazard {displayedResult.mapMutation.highlightedHazardId}
                        </span>
                      )}
                      {displayedResult.mapMutation.highlightedVehicleIds.length > 0 && (
                        <span className="rounded bg-emerald-50 px-1.5 py-0.5 text-[10px] font-semibold text-emerald-800 tabular-nums">
                          {displayedResult.mapMutation.highlightedVehicleIds.length} vehicle(s) highlighted
                        </span>
                      )}
                    </div>

                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => {
                          clearMapHighlights();
                          addToast('Cleared AI map highlights', 'info');
                        }}
                        className="rounded-md border border-flow-border bg-white px-2 py-1 text-[11px] font-medium text-flow-muted hover:text-flow-ink"
                      >
                        Clear highlight
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          applyMapMutation(displayedResult, true);
                          setOpen(false);
                        }}
                        className="inline-flex items-center gap-1 rounded-md border border-flow-green bg-flow-green-soft px-2.5 py-1 text-[11px] font-semibold text-flow-green-dark hover:bg-flow-green hover:text-white"
                      >
                        <Crosshair className="h-3 w-3" />
                        View on 3D Map
                      </button>
                    </div>
                  </div>
                )}
              </div>

              {/* Step-by-Step Trace Cards */}
              <div className="space-y-2">
                {displayedResult.executionTrace.map((step: ExecutionTraceStep) => (
                  <div
                    key={`${displayedResult.commandId}-${step.stepIndex}-${step.toolName}`}
                    className="rounded-xl border border-flow-border bg-white p-3"
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-2">
                        <span className="flex h-5 w-5 items-center justify-center rounded-full bg-slate-900 text-[10px] font-bold text-white tabular-nums">
                          {step.stepIndex}
                        </span>
                        <Terminal className="h-3.5 w-3.5 text-flow-muted" />
                        <code className="text-xs font-bold text-flow-ink">
                          {step.toolName}
                        </code>
                        <span
                          className={`rounded border px-1.5 py-0.5 text-[10px] font-semibold ${getCategoryStyle(
                            step.category
                          )}`}
                        >
                          {step.category}
                        </span>
                      </div>

                      <span className="text-[11px] font-medium text-flow-muted tabular-nums">
                        {step.durationMs} ms
                      </span>
                    </div>

                    <div className="mt-1.5 truncate font-mono text-[11px] text-flow-muted">
                      {formatArgsInline(step.arguments)}
                    </div>

                    <div className="mt-1.5 text-xs text-flow-ink-soft">
                      {step.outcomeSummary}
                    </div>
                  </div>
                ))}
              </div>

              {/* Drafted Customer Delay Notifications */}
              {displayedResult.delayNotificationDrafts.length > 0 && (
                <div className="space-y-2 rounded-xl border border-flow-border bg-flow-surface p-3.5">
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-1.5 text-xs font-bold text-flow-ink tabular-nums">
                      <MessageSquare className="h-3.5 w-3.5 text-flow-green" />
                      Drafted Customer SLA Notifications (
                      {displayedResult.delayNotificationDrafts.length})
                    </div>
                    <span className="text-[10px] font-semibold text-flow-muted">
                      Zero driver PII
                    </span>
                  </div>
                  <div className="space-y-2">
                    {displayedResult.delayNotificationDrafts.map((draft) => (
                      <div
                        key={`${draft.tripCode}-${draft.vehicleId}`}
                        className="rounded-lg border border-flow-border bg-white p-2.5 text-xs"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="font-semibold text-flow-ink">
                            {draft.tripCode} • {draft.vehiclePlate}
                          </span>
                          <div className="flex items-center gap-2">
                            <span className="rounded bg-amber-50 px-1.5 py-0.5 text-[10px] font-semibold text-amber-800 tabular-nums">
                              +{draft.estimatedDelayMinutes}m SLA
                            </span>
                            <button
                              type="button"
                              onClick={() => {
                                void navigator.clipboard?.writeText(draft.message);
                                addToast(`Copied draft for ${draft.tripCode}`, 'success');
                              }}
                              className="inline-flex items-center gap-1 rounded border border-flow-border px-1.5 py-0.5 text-[10px] font-medium text-flow-muted hover:text-flow-ink"
                            >
                              <Copy className="h-3 w-3" />
                              Copy
                            </button>
                          </div>
                        </div>
                        <p className="mt-1 text-[11px] leading-relaxed text-flow-ink-soft">
                          {draft.message}
                        </p>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
