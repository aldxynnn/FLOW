import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import * as opsApi from '../api/ops';
import type { AiDispatchCommandResponse } from '../api/types';
import { AiDispatcherPalette } from '../features/ai/AiDispatcherPalette';
import { useAuthStore } from '../stores/authStore';
import { useOpsStore } from '../stores/opsStore';

vi.mock('../api/ops', async () => {
  const actual = await vi.importActual<typeof import('../api/ops')>('../api/ops');
  return {
    ...actual,
    executeAiDispatchCommand: vi.fn()
  };
});

const MOCK_RESPONSE: AiDispatchCommandResponse = {
  commandId: 'CMD-12345678',
  command: 'Banjir Cikampek, alihkan truk & draft notifikasi keterlambatan 15 menit',
  locale: 'id-ID',
  provider: 'LOCAL_FALLBACK',
  fallbackReason: 'GEMINI_API_KEY not configured; executed via deterministic local intent parser.',
  summary:
    'Created FLOOD zone Tol Cikampek KM 57 (HZ-ABCD1234). Rerouted 3 active trips via detour solver. Drafted 2 customer delay notifications.',
  totalDurationMs: 42,
  executionTrace: [
    {
      stepIndex: 1,
      toolName: 'create_hazard_zone',
      category: 'SPATIAL / HAZARD',
      arguments: {
        lat: -6.4025,
        lng: 107.443,
        radiusMeters: 12000,
        label: 'Flood Zone — Tol Cikampek KM 57'
      },
      durationMs: 8,
      status: 'SUCCESS',
      outcomeSummary: 'Created FLOOD zone Tol Cikampek KM 57 (HZ-ABCD1234); detected 3 intersecting vehicles.'
    },
    {
      stepIndex: 2,
      toolName: 'reroute_affected_trips',
      category: 'ROUTING / OSRM',
      arguments: { hazardId: 'HZ-ABCD1234' },
      durationMs: 26,
      status: 'SUCCESS',
      outcomeSummary: 'Rerouted 3 active trip(s) around Tol Cikampek KM 57.'
    },
    {
      stepIndex: 3,
      toolName: 'draft_delay_notifications',
      category: 'COMMS / SLA',
      arguments: { minDelayMinutes: 15 },
      durationMs: 6,
      status: 'SUCCESS',
      outcomeSummary: 'Drafted 1 customer-safe delay notification (zero driver PII).'
    }
  ],
  mapMutation: {
    focusLatitude: -6.4025,
    focusLongitude: 107.443,
    focusZoom: 10.0,
    focusLabel: 'Detour: Flood Zone — Tol Cikampek KM 57',
    highlightedVehicleIds: ['SIM-01', 'SIM-02', 'SIM-03'],
    highlightedHazardId: 'HZ-ABCD1234'
  },
  delayNotificationDrafts: [
    {
      tripCode: 'SIM-TRP-001',
      vehicleId: 'SIM-01',
      vehiclePlate: 'B 9200 FLW',
      destination: 'Bandung Central Warehouse',
      status: 'REROUTED',
      estimatedDelayMinutes: 27,
      channel: 'WHATSAPP / EMAIL',
      message: 'Shipment SIM-TRP-001 to Bandung Central Warehouse is estimated ~27 min delayed due to hazard detour.'
    }
  ],
  simulatorState: null,
  executedAt: '2026-12-08T15:00:00Z'
};

describe('Phase 4 — Voice-Controlled AI Dispatcher & Live Execution Trace', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useOpsStore.getState().resetOpsState();
    useAuthStore.setState({
      accessToken: 'test-token',
      refreshToken: 'test-refresh',
      user: {
        username: 'admin',
        role: 'ADMIN'
      }
    });
  });

  afterEach(() => {
    useOpsStore.getState().resetOpsState();
  });

  it('opens on Ctrl+K for ADMIN/DISPATCHER and blocks DRIVER role', () => {
    useAuthStore.setState({
      user: { username: 'driver1', role: 'DRIVER' }
    });
    const { rerender } = render(<AiDispatcherPalette />);
    fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
    expect(screen.queryByRole('dialog')).toBeNull();

    useAuthStore.setState({
      user: { username: 'dispatcher1', role: 'DISPATCHER' }
    });
    rerender(<AiDispatcherPalette />);
    fireEvent.keyDown(window, { key: 'k', ctrlKey: true });
    expect(screen.getByRole('dialog', { name: /AI Voice Dispatcher/i })).toBeInTheDocument();
  });

  it('executes one-click example chip, renders live trace & delay drafts, and mutates 3D map focus', async () => {
    vi.mocked(opsApi.executeAiDispatchCommand).mockResolvedValueOnce(MOCK_RESPONSE);
    useOpsStore.getState().setAiPaletteOpen(true);

    render(<AiDispatcherPalette />);

    const chip = screen.getByRole('button', {
      name: /Banjir Cikampek \+ Reroute \+ Draft Notifikasi/i
    });
    expect(chip).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Prioritize Cold-Chain Fleet/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Find Rescue Vehicle/i })).toBeInTheDocument();

    fireEvent.click(chip);

    await waitFor(() => {
      expect(opsApi.executeAiDispatchCommand).toHaveBeenCalledWith({
        command: 'Banjir Cikampek, alihkan truk & draft notifikasi keterlambatan 15 menit',
        locale: 'id-ID'
      });
    });

    // Live Agent Execution Trace steps rendered
    expect(await screen.findByText('Live Agent Execution Trace')).toBeInTheDocument();
    expect(screen.getByText('create_hazard_zone')).toBeInTheDocument();
    expect(screen.getByText('reroute_affected_trips')).toBeInTheDocument();
    expect(screen.getByText('draft_delay_notifications')).toBeInTheDocument();
    expect(screen.getByText(/SIM-TRP-001 • B 9200 FLW/)).toBeInTheDocument();

    // Automatic 3D map pan & highlights applied in opsStore
    const state = useOpsStore.getState();
    expect(state.highlightedHazardId).toBe('HZ-ABCD1234');
    expect(state.highlightedVehicleIds).toEqual(['SIM-01', 'SIM-02', 'SIM-03']);
    expect(state.mapFocusTarget?.latitude).toBe(-6.4025);
    expect(state.mapFocusTarget?.longitude).toBe(107.443);
  });

  it('shows graceful fallback notice when Web Speech API is unavailable', () => {
    useOpsStore.getState().setAiPaletteOpen(true);
    render(<AiDispatcherPalette />);

    const micBtn = screen.getByRole('button', { name: /Start voice input/i });
    fireEvent.click(micBtn);

    expect(
      screen.getByText(/Web Speech API is not supported in this browser/i)
    ).toBeInTheDocument();
  });
});
