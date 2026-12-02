import { describe, expect, it } from 'vitest';
import {
  canCreateTrip,
  canDispatch,
  canManageUsers,
  canManageVehicles,
  canViewAuditLogs,
  canViewReports
} from '../lib/rbac';

describe('RBAC permissions', () => {
  it('allows ADMIN full access', () => {
    expect(canCreateTrip('ADMIN')).toBe(true);
    expect(canDispatch('ADMIN')).toBe(true);
    expect(canManageVehicles('ADMIN')).toBe(true);
    expect(canViewReports('ADMIN')).toBe(true);
    expect(canViewAuditLogs('ADMIN')).toBe(true);
    expect(canManageUsers('ADMIN')).toBe(true);
  });

  it('allows FLEET_MANAGER operational and audit access without user management', () => {
    expect(canCreateTrip('FLEET_MANAGER')).toBe(true);
    expect(canManageVehicles('FLEET_MANAGER')).toBe(true);
    expect(canViewAuditLogs('FLEET_MANAGER')).toBe(true);
    expect(canManageUsers('FLEET_MANAGER')).toBe(false);
  });

  it('restricts DISPATCHER from audit logs and vehicle mutations', () => {
    expect(canDispatch('DISPATCHER')).toBe(true);
    expect(canViewReports('DISPATCHER')).toBe(true);
    expect(canCreateTrip('DISPATCHER')).toBe(false);
    expect(canManageVehicles('DISPATCHER')).toBe(false);
    expect(canViewAuditLogs('DISPATCHER')).toBe(false);
  });

  it('restricts DRIVER from console dispatch/management actions', () => {
    expect(canDispatch('DRIVER')).toBe(false);
    expect(canViewReports('DRIVER')).toBe(false);
    expect(canViewAuditLogs('DRIVER')).toBe(false);
    expect(canManageUsers('DRIVER')).toBe(false);
  });
});
