import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { users, type PageResponse, type UserAccount } from '../api';
import { useSession } from '../auth/useAuth';
import ListPage from '../components/ListPage';
import { countOf } from '../components/countOf';
import Pager from '../components/Pager';
import ManagerStateBadge from './ManagerStateBadge';
import { accessLabel, isManager, isMixed, signIn } from './managerAccess';
import './addclient.css';
import './consultants.css';

const SIZE = 20;

export default function ManagersPage() {
  const session = useSession();
  const [search, setSearch] = useState('');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState<PageResponse<UserAccount> | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const t = setTimeout(() => {
      setQuery(search.trim());
      setPage(0);
    }, 300);
    return () => clearTimeout(t);
  }, [search]);

  useEffect(() => {
    let current = true;
    users
      .listUsers({ search: query, role: 'MANAGER', page, size: SIZE })
      .then((r) => {
        if (!current) return;
        setResult(r);
        setError(null);
      })
      .catch(() => current && setError('Could not load managers.'));
    return () => {
      current = false;
    };
  }, [query, page]);

  return (
    <ListPage
      title="Managers"
      description="Sign-ins for managers and administrators. Consultants are managed under Team."
      footer="Confidential staff information"
      action={
        <Link className="btn primary" to="/managers/new">
          Add manager
        </Link>
      }
    >
      <section className="lp-card" aria-labelledby="lp-title">
        <div className="lp-head">
          <h2 id="lp-title">Manager sign-ins</h2>
          {result && <span className="lp-count">{countOf(result.totalItems, 'manager')}</span>}
          <div className="lp-filters">
            <input
              type="search"
              placeholder="Search by email"
              aria-label="Search managers"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>
        </div>

        {error && (
          <p className="alert error" role="alert">
            {error}
          </p>
        )}
        {!error && result === null && <p className="lp-empty">Loading...</p>}
        {result && result.items.length === 0 && <p className="lp-empty">No managers found.</p>}
        {result && result.items.length > 0 && (
          <>
            <div className="lp-table">
              <table>
                <thead>
                  <tr>
                    <th>Email</th>
                    <th>Access</th>
                    <th>Status</th>
                    <th>Last sign-in</th>
                    <th>
                      <span className="sr-only">Actions</span>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {result.items.filter(isManager).map((u) => (
                    <tr key={u.id}>
                      <td className="lp-strong">
                        {u.email}
                        {u.id === session.id && <span className="lp-pill lp-you">You</span>}
                      </td>
                      <td>
                        <span className="lp-pill">{accessLabel(u)}</span>
                      </td>
                      <td>
                        <ManagerStateBadge user={u} />
                        {isMixed(u) && (
                          <>
                            {' '}
                            <span className="badge suspended">also a consultant</span>
                          </>
                        )}
                      </td>
                      <td>
                        {u.lastLoginAt ? (
                          signIn(u.lastLoginAt)
                        ) : (
                          <span className="lp-none">Never</span>
                        )}
                      </td>
                      <td>
                        <Link className="btn lp-row-btn" to={`/managers/${u.id}`}>
                          Manage
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pager
              page={result.page}
              size={result.size}
              totalItems={result.totalItems}
              totalPages={result.totalPages}
              onPage={setPage}
            />
          </>
        )}
      </section>
    </ListPage>
  );
}
