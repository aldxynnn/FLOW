import { type FormEvent, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { UserPlus } from 'lucide-react';
import { createUser, listUsers, setUserEnabled } from '../../api/users';
import type { Role } from '../../api/types';
import { canManageUsers } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

export function UsersPage() {
  const currentUser = useAuthStore((s) => s.user);
  const queryClient = useQueryClient();
  const addToast = useOpsStore((s) => s.addToast);

  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [role, setRole] = useState<Role>('DISPATCHER');

  const allowed = canManageUsers(currentUser?.role);

  const usersQuery = useQuery({
    queryKey: ['users'],
    queryFn: listUsers,
    enabled: allowed
  });

  const createMutation = useMutation({
    mutationFn: createUser,
    onSuccess: (created) => {
      void queryClient.invalidateQueries({ queryKey: ['users'] });
      void queryClient.invalidateQueries({ queryKey: ['drivers'] });
      addToast(`User ${created.username} created`, 'success');
      setUsername('');
      setPassword('');
    },
    onError: (err: Error) => addToast(err.message || 'Failed to create user', 'error')
  });

  const toggleMutation = useMutation({
    mutationFn: ({ id, enabled }: { id: number; enabled: boolean }) =>
      setUserEnabled(id, enabled),
    onSuccess: (updated) => {
      void queryClient.invalidateQueries({ queryKey: ['users'] });
      void queryClient.invalidateQueries({ queryKey: ['drivers'] });
      addToast(
        `${updated.username} ${updated.enabled ? 'enabled' : 'disabled'}`,
        'success'
      );
    },
    onError: (err: Error) => addToast(err.message || 'Failed to update user', 'error')
  });

  if (!allowed) {
    return (
      <div className="rounded-2xl border border-red-200 bg-red-50 p-6 text-center text-xs text-red-800">
        User management is restricted to ADMIN accounts.
      </div>
    );
  }

  const users = usersQuery.data ?? [];

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    createMutation.mutate({
      username: username.trim(),
      password,
      role,
      enabled: true
    });
  };

  return (
    <div className="space-y-4">
      <form
        onSubmit={handleSubmit}
        className="rounded-2xl border border-flow-border bg-white p-4 shadow-xs"
      >
        <div className="flex items-center gap-2 text-sm font-bold text-flow-ink">
          <UserPlus className="h-4 w-4 text-flow-signal" />
          Create Account
        </div>
        <div className="mt-3 grid gap-3 text-xs sm:grid-cols-4">
          <input
            type="text"
            required
            placeholder="Username"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            className="rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
          />
          <input
            type="password"
            required
            minLength={8}
            placeholder="Password (min 8 chars)"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            className="rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
          />
          <select
            value={role}
            onChange={(e) => setRole(e.target.value as Role)}
            aria-label="User role"
            className="rounded-xl border border-flow-border bg-flow-surface px-3 py-2"
          >
            <option value="FLEET_MANAGER">FLEET_MANAGER</option>
            <option value="DISPATCHER">DISPATCHER</option>
            <option value="DRIVER">DRIVER</option>
            <option value="ADMIN">ADMIN</option>
          </select>
          <button
            type="submit"
            disabled={createMutation.isPending}
            className="rounded-xl bg-flow-signal px-4 py-2 font-semibold text-white hover:bg-flow-signal-dark disabled:opacity-50"
          >
            {createMutation.isPending ? 'Creating...' : 'Create User'}
          </button>
        </div>
      </form>

      {usersQuery.isError && (
        <div
          role="alert"
          className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-2.5 text-xs text-red-800"
        >
          <span>
            {usersQuery.error instanceof Error
              ? usersQuery.error.message
              : 'Unable to load accounts.'}
          </span>
          <button
            type="button"
            onClick={() => void usersQuery.refetch()}
            className="rounded-md border border-red-300 bg-white px-2.5 py-1 font-semibold text-red-900 hover:bg-red-100"
          >
            Retry
          </button>
        </div>
      )}

      <div className="overflow-hidden rounded-2xl border border-flow-border bg-white shadow-xs">
        <div className="fleet-table people-table overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-flow-border bg-flow-surface text-[11px] font-bold uppercase tracking-wider text-flow-muted">
              <tr>
                <th className="px-4 py-3">Username</th>
                <th className="px-4 py-3">Role</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-flow-border-soft">
              {usersQuery.isLoading ? (
                <tr>
                  <td colSpan={4} className="px-4 py-8 text-center text-flow-muted">
                    Loading user accounts...
                  </td>
                </tr>
              ) : usersQuery.isError ? (
                <tr>
                  <td colSpan={4} className="px-4 py-8 text-center text-red-700">
                    Failed to load user accounts.
                  </td>
                </tr>
              ) : users.length === 0 ? (
                <tr>
                  <td colSpan={4} className="px-4 py-8 text-center text-flow-muted">
                    No user accounts found.
                  </td>
                </tr>
              ) : (
                users.map((u) => (
                  <tr key={u.id} className="hover:bg-flow-surface/70">
                    <td data-label="Username" className="px-4 py-3 font-bold text-flow-ink">{u.username}</td>
                    <td data-label="Role" className="px-4 py-3 font-medium text-flow-ink-soft">{u.role}</td>
                    <td data-label="Status" className="px-4 py-3">
                      <span
                        className={`rounded-full px-2.5 py-0.5 text-[11px] font-semibold ${
                          u.enabled
                            ? 'bg-flow-signal-pale text-flow-signal-dark'
                            : 'bg-slate-100 text-slate-600'
                        }`}
                      >
                        {u.enabled ? 'Active' : 'Disabled'}
                      </span>
                    </td>
                    <td data-label="Action" className="px-4 py-3 text-right">
                      <button
                        type="button"
                        disabled={u.username === currentUser?.username || toggleMutation.isPending}
                        onClick={() =>
                          toggleMutation.mutate({ id: u.id, enabled: !u.enabled })
                        }
                        className="rounded-lg border border-flow-border bg-white px-2.5 py-1 font-semibold text-flow-ink hover:bg-flow-surface disabled:opacity-40"
                      >
                        {u.enabled ? 'Disable' : 'Enable'}
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
