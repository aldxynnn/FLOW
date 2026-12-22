import { type FormEvent, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, UserPlus } from 'lucide-react';
import { createUser, listUsers, setUserEnabled } from '../../api/users';
import type { Role } from '../../api/types';
import { canManageUsers } from '../../lib/rbac';
import { useAuthStore } from '../../stores/authStore';
import { useOpsStore } from '../../stores/opsStore';

export function UsersPage() {
  const currentUser = useAuthStore((s) => s.user);
  const queryClient = useQueryClient();
  const addToast = useOpsStore((s) => s.addToast);

  const [showCreate, setShowCreate] = useState(false);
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
      setShowCreate(false);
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
  const activeCount = users.filter((u) => u.enabled).length;
  const driverCount = users.filter((u) => u.role === 'DRIVER').length;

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
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-diorama-border pb-4">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight text-diorama-ink">
            People &amp; Access
          </h1>
          <p className="diorama-mono mt-0.5 text-xs text-diorama-muted">
            {users.length} accounts · {activeCount} active · {driverCount} drivers
          </p>
        </div>

        <button
          type="button"
          onClick={() => setShowCreate((v) => !v)}
          className="diorama-dark-pill inline-flex items-center gap-1.5 px-4 py-2 text-xs font-bold hover:bg-diorama-ink-soft"
        >
          <Plus className="h-3.5 w-3.5 text-diorama-coral" />
          <span>Add Account</span>
        </button>
      </div>

      {showCreate && (
        <form onSubmit={handleSubmit} className="diorama-card p-5">
          <div className="flex items-center gap-2 text-sm font-extrabold text-diorama-ink">
            <UserPlus className="h-4 w-4 text-diorama-coral" />
            <span>Create Account</span>
          </div>
          <div className="mt-4 grid gap-3 text-xs sm:grid-cols-4">
            <label className="block font-bold text-diorama-ink-soft">
              Username
              <input
                type="text"
                required
                aria-label="New account username"
                placeholder="e.g. driver_budi"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 font-normal text-diorama-ink"
              />
            </label>
            <label className="block font-bold text-diorama-ink-soft">
              Password
              <input
                type="password"
                required
                minLength={8}
                aria-label="New account password"
                placeholder="Minimum 8 characters"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 font-normal text-diorama-ink"
              />
            </label>
            <label className="block font-bold text-diorama-ink-soft">
              Role
              <select
                value={role}
                onChange={(e) => setRole(e.target.value as Role)}
                aria-label="User role"
                className="diorama-control mt-1 w-full border border-diorama-border bg-diorama-canvas px-3 py-2 font-semibold text-diorama-ink"
              >
                <option value="DISPATCHER">Dispatcher</option>
                <option value="DRIVER">Driver</option>
                <option value="FLEET_MANAGER">Fleet Manager</option>
                <option value="ADMIN">Admin</option>
              </select>
            </label>
            <div className="flex items-end">
              <button
                type="submit"
                disabled={createMutation.isPending}
                className="diorama-dark-pill h-9 w-full px-4 font-bold hover:bg-diorama-ink-soft disabled:opacity-50"
              >
                {createMutation.isPending ? 'Creating...' : 'Create User'}
              </button>
            </div>
          </div>
        </form>
      )}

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
                <th className="px-4 py-3">Account</th>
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
                users.map((u) => {
                  const isSelf = u.username === currentUser?.username;
                  return (
                    <tr key={u.id} className="hover:bg-diorama-canvas/70">
                      <td className="px-4 py-3.5">
                        <div className="flex items-center gap-3">
                          <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-diorama-canvas text-xs font-extrabold uppercase tracking-wide text-diorama-ink">
                            {u.username.slice(0, 2)}
                          </span>
                          <div>
                            <span className="font-extrabold text-diorama-ink">
                              {u.username}
                            </span>
                            {isSelf && (
                              <span className="ml-2 rounded-full border border-diorama-border bg-diorama-canvas px-2 py-0.5 text-xs font-semibold text-diorama-muted">
                                You
                              </span>
                            )}
                          </div>
                        </div>
                      </td>
                      <td className="diorama-mono px-4 py-3.5 font-semibold text-diorama-ink-soft">
                        {u.role.replace('_', ' ')}
                      </td>
                      <td className="px-4 py-3.5">
                        <span
                          className={`inline-flex whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-bold ${
                            u.enabled
                              ? 'border-diorama-mint/30 bg-diorama-mint-soft text-diorama-mint-ink'
                              : 'border-diorama-border bg-diorama-canvas text-diorama-muted'
                          }`}
                        >
                          {u.enabled ? 'Active' : 'Disabled'}
                        </span>
                      </td>
                      <td className="px-4 py-3.5 text-right">
                        <button
                          type="button"
                          disabled={isSelf || toggleMutation.isPending}
                          title={isSelf ? 'You cannot disable your own account' : undefined}
                          onClick={() =>
                            toggleMutation.mutate({ id: u.id, enabled: !u.enabled })
                          }
                          className="diorama-control border border-diorama-border bg-diorama-surface px-3 py-1 font-bold text-diorama-ink hover:bg-diorama-canvas disabled:cursor-not-allowed disabled:opacity-40"
                        >
                          {u.enabled ? 'Disable' : 'Enable'}
                        </button>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
