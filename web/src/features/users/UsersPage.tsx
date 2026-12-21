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
      <div className="diorama-card border-diorama-danger/30 bg-diorama-danger-soft p-6 text-center text-xs font-semibold text-diorama-danger">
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
    <div className="space-y-5">
      <form onSubmit={handleSubmit} className="diorama-card p-5">
        <div className="flex items-center gap-2 text-base font-extrabold text-diorama-ink">
          <UserPlus className="h-4 w-4 text-diorama-coral" />
          Create Account
        </div>
        <div className="mt-3.5 grid gap-3 text-xs sm:grid-cols-4">
          <input
            type="text"
            required
            aria-label="New account username"
            placeholder="Username"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            className="diorama-control border border-diorama-border bg-diorama-canvas px-3 py-2 text-diorama-ink"
          />
          <input
            type="password"
            required
            minLength={8}
            aria-label="New account password"
            placeholder="Password (min 8 chars)"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            className="diorama-control border border-diorama-border bg-diorama-canvas px-3 py-2 text-diorama-ink"
          />
          <select
            value={role}
            onChange={(e) => setRole(e.target.value as Role)}
            aria-label="User role"
            className="diorama-control border border-diorama-border bg-diorama-canvas px-3 py-2 font-semibold text-diorama-ink"
          >
            <option value="FLEET_MANAGER">FLEET_MANAGER</option>
            <option value="DISPATCHER">DISPATCHER</option>
            <option value="DRIVER">DRIVER</option>
            <option value="ADMIN">ADMIN</option>
          </select>
          <button
            type="submit"
            disabled={createMutation.isPending}
            className="diorama-dark-pill px-4 py-2 font-bold hover:bg-diorama-ink-soft disabled:opacity-50"
          >
            {createMutation.isPending ? 'Creating...' : 'Create User'}
          </button>
        </div>
      </form>

      {usersQuery.isError && (
        <div
          role="alert"
          className="diorama-tile flex flex-wrap items-center justify-between gap-2 border border-diorama-danger/30 bg-diorama-danger-soft px-4 py-3 text-xs text-diorama-danger"
        >
          <span className="font-semibold">
            {usersQuery.error instanceof Error
              ? usersQuery.error.message
              : 'Unable to load accounts.'}
          </span>
          <button
            type="button"
            onClick={() => void usersQuery.refetch()}
            className="rounded-full bg-diorama-danger px-3 py-1 font-bold text-diorama-surface"
          >
            Retry
          </button>
        </div>
      )}

      <div className="diorama-card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full border-collapse text-left text-xs">
            <thead className="border-b border-diorama-border bg-diorama-canvas font-bold uppercase tracking-wider text-diorama-muted">
              <tr>
                <th className="px-4 py-3">Username</th>
                <th className="px-4 py-3">Role</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Action</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-diorama-divider">
              {usersQuery.isLoading ? (
                <tr>
                  <td colSpan={4} className="px-4 py-8 text-center text-diorama-muted">
                    Loading user accounts…
                  </td>
                </tr>
              ) : usersQuery.isError ? (
                <tr>
                  <td colSpan={4} className="px-4 py-8 text-center text-diorama-danger">
                    Failed to load user accounts.
                  </td>
                </tr>
              ) : users.length === 0 ? (
                <tr>
                  <td colSpan={4} className="px-4 py-8 text-center text-diorama-muted">
                    No user accounts found.
                  </td>
                </tr>
              ) : (
                users.map((u) => (
                  <tr key={u.id} className="hover:bg-diorama-canvas">
                    <td className="px-4 py-3 font-extrabold text-diorama-ink">
                      {u.username}
                    </td>
                    <td className="diorama-mono px-4 py-3 font-semibold text-diorama-ink-soft">
                      {u.role}
                    </td>
                    <td className="px-4 py-3">
                      <span
                        className={`rounded-full px-2.5 py-0.5 text-xs font-bold ${
                          u.enabled
                            ? 'bg-diorama-mint-soft text-diorama-mint-ink'
                            : 'bg-diorama-canvas text-diorama-muted'
                        }`}
                      >
                        {u.enabled ? 'Active' : 'Disabled'}
                      </span>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <button
                        type="button"
                        disabled={
                          u.username === currentUser?.username ||
                          toggleMutation.isPending
                        }
                        onClick={() =>
                          toggleMutation.mutate({ id: u.id, enabled: !u.enabled })
                        }
                        className="rounded-full border border-diorama-border bg-diorama-surface px-3 py-1 font-bold text-diorama-ink hover:bg-diorama-canvas disabled:opacity-40"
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
