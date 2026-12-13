import { useEffect, useRef } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import type { OpsWebSocketEvent, TripResponse } from '../api/types';
import { useAuthStore } from '../stores/authStore';
import { useOpsStore } from '../stores/opsStore';
import { OpsWebSocketClient } from './wsClient';

export function useOpsWebSocket(): { reconnectNow: () => void } {
  const queryClient = useQueryClient();
  const accessToken = useAuthStore((s) => s.accessToken);
  const user = useAuthStore((s) => s.user);
  const clientRef = useRef<OpsWebSocketClient | null>(null);

  useEffect(() => {
    if (!accessToken || !user) {
      clientRef.current?.disconnect();
      clientRef.current = null;
      return;
    }

    const handleEvent = (event: OpsWebSocketEvent) => {
      if (!event || typeof event.type !== 'string') return;
      const ops = useOpsStore.getState();
      ops.markEventReceived();

      switch (event.type) {
        case 'trip.created':
        case 'trip.assigned':
        case 'trip.started':
        case 'trip.completed':
        case 'trip.cancelled':
        case 'trip.location': {
          const updated = event.data;
          if (!updated || typeof updated.id !== 'number') return;
          queryClient.setQueryData<TripResponse[]>(['trips'], (prev) => {
            if (!Array.isArray(prev)) return [updated];
            const exists = prev.some((t) => t.id === updated.id);
            return exists
              ? prev.map((t) => (t.id === updated.id ? updated : t))
              : [updated, ...prev];
          });
          queryClient.setQueryData<TripResponse>(['trip', updated.id], updated);
          if (event.type === 'trip.location' || event.type === 'trip.completed') {
            void queryClient.invalidateQueries({ queryKey: ['trip-route', updated.id] });
          }
          if (event.type !== 'trip.location') {
            void queryClient.invalidateQueries({ queryKey: ['dashboard', 'summary'] });
          }
          break;
        }
        case 'trip.pod': {
          if (!event.data || typeof event.data.tripId !== 'number') return;
          void queryClient.invalidateQueries({ queryKey: ['trip-pod', event.data.tripId] });
          ops.addToast(`POD submitted for trip #${event.data.tripId}`, 'success');
          break;
        }
        case 'trip.issue.reported': {
          if (!event.data || typeof event.data.tripId !== 'number') return;
          void queryClient.invalidateQueries({ queryKey: ['trip-issues', event.data.tripId] });
          ops.pushIssueAlert(event.data);
          ops.addToast(
            `Issue reported on ${event.data.tripCode ?? `#${event.data.tripId}`} (${event.data.severity ?? 'INFO'})`,
            event.data.severity === 'CRITICAL' || event.data.severity === 'HIGH'
              ? 'error'
              : 'warning'
          );
          break;
        }
        case 'trip.issue.updated': {
          if (!event.data || typeof event.data.tripId !== 'number') return;
          void queryClient.invalidateQueries({ queryKey: ['trip-issues', event.data.tripId] });
          ops.syncIssueAlert(event.data);
          break;
        }
        case 'vehicle.status':
        case 'vehicle.maintenance': {
          void queryClient.invalidateQueries({ queryKey: ['vehicles'] });
          void queryClient.invalidateQueries({ queryKey: ['dashboard', 'summary'] });
          if (
            event.type === 'vehicle.maintenance' &&
            event.data &&
            typeof event.data.vehicleId === 'number'
          ) {
            void queryClient.invalidateQueries({
              queryKey: ['vehicle-maintenance', event.data.vehicleId]
            });
          }
          break;
        }
        case 'POD_AUDITED': {
          if (!event.data || typeof event.data.id !== 'number') return;
          if (typeof event.data.tripId === 'number') {
            void queryClient.invalidateQueries({ queryKey: ['trip-pod', event.data.tripId] });
          }
          const tone =
            event.data.aiStatus === 'VERIFIED' && event.data.geoLockStatus !== 'OUT_OF_GEOFENCE'
              ? 'success'
              : event.data.aiStatus === 'REJECTED' || event.data.geoLockStatus === 'OUT_OF_GEOFENCE'
                ? 'error'
                : 'warning';
          ops.addToast(
            `POD Audited (${event.data.aiStatus} • Geo: ${event.data.geoLockStatus})`,
            tone
          );
          break;
        }
        case 'GEOFENCE_ENTER':
        case 'GEOFENCE_EXIT': {
          if (!event.data || !event.data.geofenceName) return;
          ops.pushGeofenceEvent(event.data);
          const dwellLabel =
            event.type === 'GEOFENCE_EXIT' && typeof event.data.dwellSeconds === 'number'
              ? ` (dwell ${event.data.dwellSeconds}s)`
              : '';
          ops.addToast(
            `${event.data.vehiclePlate ?? event.data.subjectId} ${
              event.type === 'GEOFENCE_ENTER' ? 'entered' : 'exited'
            } ${event.data.geofenceName}${dwellLabel}`,
            event.data.zoneType === 'RESTRICTED' ? 'warning' : 'info'
          );
          break;
        }
        case 'THERMAL_EXCURSION': {
          if (!event.data || !event.data.id) return;
          ops.pushColdChainAlert(event.data);
          ops.addToast(
            `Thermal Excursion on ${event.data.vehiclePlate} (${event.data.cargoTempCelsius ?? '—'}°C • Spoilage ~${event.data.timeToSpoilageMinutes ?? '—'}m)`,
            event.data.severity === 'CRITICAL' ? 'error' : 'warning'
          );
          break;
        }
        case 'CARGO_THEFT_RISK': {
          if (!event.data || !event.data.id) return;
          ops.pushColdChainAlert(event.data);
          ops.addToast(
            `CRITICAL Cargo Theft Risk: Unauthorized door open on ${event.data.vehiclePlate}`,
            'error'
          );
          break;
        }
        case 'driver.safety.updated': {
          void queryClient.invalidateQueries({ queryKey: ['driver-safety-scores'] });
          void queryClient.invalidateQueries({ queryKey: ['drivers'] });
          break;
        }
      }
    };

    const client = new OpsWebSocketClient({
      onStatusChange: (status, retryCount) => {
        useOpsStore.getState().setWsStatus(status, retryCount);
      },
      onEvent: handleEvent
    });

    clientRef.current = client;
    void client.connect();

    return () => {
      client.disconnect();
      if (clientRef.current === client) {
        clientRef.current = null;
      }
    };
  }, [accessToken, user, queryClient]);

  return {
    reconnectNow: () => clientRef.current?.reconnectNow()
  };
}
