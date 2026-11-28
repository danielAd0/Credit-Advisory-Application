import type { Role, UserAccount } from '../api';

export function accessLabel(u: UserAccount): string {
  return u.roles.includes('ADMIN') ? 'Manager + administrator' : 'Manager';
}

export const isAdmin = (u: UserAccount) => u.roles.includes('ADMIN');
export const isManager = (u: UserAccount) => u.roles.includes('MANAGER');

/** Made before the rule that a login is a manager or a consultant, never both. */
export const isMixed = (u: UserAccount) =>
  isManager(u) && (u.roles.includes('CONSULTANT') || u.consultant !== null);

export const signIn = (at: string | null) => (at ? new Date(at).toLocaleString('en-ZA') : 'Never');

/** Roles of a manager, with or without ADMIN. Any other roles they have are kept. */
export function rolesWith(user: UserAccount, admin: boolean): Role[] {
  const rest = user.roles.filter((r) => r !== 'ADMIN' && r !== 'MANAGER');
  return admin ? [...rest, 'MANAGER', 'ADMIN'] : [...rest, 'MANAGER'];
}
