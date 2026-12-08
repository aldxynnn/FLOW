import type { Role, VehicleStatus } from '../api/types';

export function canCreateTrip(role?: Role | null): boolean {
  return role === 'ADMIN' || role === 'FLEET_MANAGER';
}

export function canDispatch(role?: Role | null): boolean {
  return role === 'ADMIN' || role === 'FLEET_MANAGER' || role === 'DISPATCHER';
}

export function canManageVehicles(role?: Role | null): boolean {
  return role === 'ADMIN' || role === 'FLEET_MANAGER';
}

export function canViewVehicles(role?: Role | null): boolean {
  return role === 'ADMIN' || role === 'FLEET_MANAGER' || role === 'DISPATCHER';
}

export function canViewReports(role?: Role | null): boolean {
  return role === 'ADMIN' || role === 'FLEET_MANAGER' || role === 'DISPATCHER';
}

export function canViewAuditLogs(role?: Role | null): boolean {
  return role === 'ADMIN' || role === 'FLEET_MANAGER';
}

export function canManageUsers(role?: Role | null): boolean {
  return role === 'ADMIN';
}

export function canOperateSimulator(role?: Role | null): boolean {
  return role === 'ADMIN' || role === 'DISPATCHER';
}

export function canManageGeofences(role?: Role | null): boolean {
  return role === 'ADMIN' || role === 'FLEET_MANAGER';
}

export function canViewXray(role?: Role | null): boolean {
  return role === 'ADMIN';
}

export const VEHICLE_STATUS_LABELS: Record<VehicleStatus, string> = {
  AVAILABLE: 'Available',
  ON_TRIP: 'On Trip (In Use)',
  MAINTENANCE: 'Maintenance'
};
