import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { catalogue, type PageResponse, type Product } from '../api';
import { hasAnyRole, useSession } from '../auth/useAuth';
import ListPage from '../components/ListPage';
import { countOf } from '../components/countOf';
import Pager from '../components/Pager';
import './addclient.css';
import './consultants.css';

const SIZE = 25;

const money = (n: number | null) =>
  n === null ? 'Negotiated' : `R ${n.toLocaleString('en-ZA', { minimumFractionDigits: 2 })}`;

export default function ProductsPage() {
  const session = useSession();
  const isAdmin = hasAnyRole(session, ['ADMIN']);
  const canAdd = isAdmin; // only an admin adds products
  const [search, setSearch] = useState('');
  const [query, setQuery] = useState('');
  const [state, setState] = useState<'all' | 'active' | 'inactive'>('all');
  const [pageNo, setPageNo] = useState(0);
  const [result, setResult] = useState<PageResponse<Product> | null>(null);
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
      .listProducts({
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
      .catch(() => live && setError('Could not load products.'));
    return () => {
      live = false;
    };
  }, [query, state, pageNo]);

  return (
    <ListPage
      title="Products"
      description="The columns of the weekly register. Products are never deleted, only deactivated."
      action={
        canAdd && (
          <Link className="btn primary" to="/products/new">
            Add product
          </Link>
        )
      }
    >
      <section className="lp-card" aria-labelledby="lp-title">
        <div className="lp-head">
          <h2 id="lp-title">Product catalogue</h2>
          {result && <span className="lp-count">{countOf(result.totalItems, 'product')}</span>}
          <div className="lp-filters">
            <input
              type="search"
              placeholder="Search by name or code"
              aria-label="Search products"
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
              <option value="all">All products</option>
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
            {!query && state === 'all'
              ? 'No products yet. The first weekly import adds them from the sheet’s columns; add any the sheet does not have with the button above.'
              : 'No products found.'}
          </p>
        )}
        {result && result.items.length > 0 && (
          <>
            <div className="lp-table">
              <table>
                <thead>
                  <tr>
                    <th>Code</th>
                    <th>Name</th>
                    <th className="num">Standard price</th>
                    <th>Counts toward</th>
                    <th>Status</th>
                    <th>
                      <span className="sr-only">Actions</span>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {result.items.map((p) => (
                    <tr key={p.id}>
                      <td className="lp-code">{p.code}</td>
                      <td className="lp-strong">{p.name}</td>
                      <td className={p.standardPrice === null ? 'num lp-none' : 'num'}>
                        {money(p.standardPrice)}
                      </td>
                      <td>
                        {p.countsTowardQuotation && <span className="lp-pill">Quotation</span>}
                        {p.countsTowardBanked && <span className="lp-pill">Banked</span>}
                        {!p.countsTowardQuotation && !p.countsTowardBanked && (
                          <span className="lp-none">Neither</span>
                        )}
                      </td>
                      <td>
                        <span className={`badge ${p.active ? 'active' : 'inactive'}`}>
                          {p.active ? 'active' : 'inactive'}
                        </span>
                      </td>
                      <td>
                        {isAdmin && (
                          <Link className="btn lp-row-btn" to={`/products/${p.id}/edit`}>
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
