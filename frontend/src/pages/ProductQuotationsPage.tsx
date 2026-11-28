import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { catalogue, type PageResponse, type ProductQuotation } from '../api';
import { hasAnyRole, useSession } from '../auth/useAuth';
import ListPage from '../components/ListPage';
import { countOf } from '../components/countOf';
import Pager from '../components/Pager';
import './addclient.css';
import './consultants.css';

const SIZE = 25;

/** The branch list (C_BRANCHNAME in the old spreadsheets). Admins manage it. */
export default function ProductQuotationsPage() {
  const session = useSession();
  const isAdmin = hasAnyRole(session, ['ADMIN']);
  const [search, setSearch] = useState('');
  const [query, setQuery] = useState('');
  const [state, setState] = useState<'all' | 'active' | 'inactive'>('all');
  const [pageNo, setPageNo] = useState(0);
  const [result, setResult] = useState<PageResponse<ProductQuotation> | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const t = setTimeout(() => {
      setQuery(search.trim());
      setPageNo(0);
    }, 300);
    return () => clearTimeout(t);
  }, [search]);

  useEffect(() => {
    let live = true;
    catalogue
      .listProductQuotations({
        search: query,
        active: state === 'all' ? undefined : state === 'active',
        page: pageNo,
        size: SIZE,
      })
      .then((r) => {
        if (!live) return;
        setResult(r);
        setError(null);
      })
      .catch(() => live && setError('Could not load branches.'));
    return () => {
      live = false;
    };
  }, [query, state, pageNo]);

  return (
    <ListPage
      title="Branches"
      description="The list consultants choose from on a client. Branches are deactivated, not deleted."
      action={
        isAdmin && (
          <Link className="btn primary" to="/branches/new">
            Add branch
          </Link>
        )
      }
    >
      <section className="lp-card" aria-labelledby="lp-title">
        <div className="lp-head">
          <h2 id="lp-title">Branch list</h2>
          {result && (
            <span className="lp-count">{countOf(result.totalItems, 'branch', 'branches')}</span>
          )}
          <div className="lp-filters">
            <input
              type="search"
              placeholder="Search by name"
              aria-label="Search branches"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
            <select
              aria-label="Filter by state"
              value={state}
              onChange={(e) => {
                setState(e.target.value as 'all' | 'active' | 'inactive');
                setPageNo(0);
              }}
            >
              <option value="all">All branches</option>
              <option value="active">Active</option>
              <option value="inactive">Inactive</option>
            </select>
          </div>
        </div>
        {error && (
          <p className="alert error" role="alert">
            {error}
          </p>
        )}
        {!error && result === null && <p className="lp-empty">Loading...</p>}
        {result && result.items.length === 0 && (
          <p className="lp-empty">
            {query || state !== 'all' ? 'No branches found.' : 'No branches yet.'}
            {isAdmin && !query && state === 'all' && ' Add the first one with the button above.'}
          </p>
        )}
        {result && result.items.length > 0 && (
          <>
            <div className="lp-table">
              <table>
                <thead>
                  <tr>
                    <th>Name</th>
                    <th>Status</th>
                    <th>
                      <span className="sr-only">Actions</span>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {result.items.map((q) => (
                    <tr key={q.id}>
                      <td className="lp-strong">{q.name}</td>
                      <td>
                        <span className={`badge ${q.active ? 'active' : 'inactive'}`}>
                          {q.active ? 'active' : 'inactive'}
                        </span>
                      </td>
                      <td>
                        {isAdmin && (
                          <Link className="btn lp-row-btn" to={`/branches/${q.id}/edit`}>
                            Edit
                          </Link>
                        )}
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
              onPage={setPageNo}
            />
          </>
        )}
      </section>
    </ListPage>
  );
}
