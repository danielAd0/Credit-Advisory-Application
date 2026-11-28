import type { UserAccount } from '../api';

export default function ManagerStateBadge({ user }: { user: UserAccount }) {
  if (!user.enabled) return <span className="badge suspended">disabled</span>;
  if (user.locked) return <span className="badge suspended">locked</span>;
  return <span className="badge active">active</span>;
}
