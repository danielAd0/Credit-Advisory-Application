import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { catalogue, detailOf, isStale, type ProductQuotation } from '../api';
import RecordShell from './RecordShell';
import { useRecord } from './useRecord';
import './addclient.css';
import './consultants.css';

const staleText = 'Someone else changed this branch. Refresh the page and try again.';

function BranchForm({ branch }: { branch: ProductQuotation }) {
  const [name, setName] = useState(branch.name);
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [current, setCurrent] = useState<ProductQuotation>(branch);

  async function save(e: FormEvent) {
    e.preventDefault();
    if (busy) return;
    setError(null);
    setOk(null);
    if (!name.trim()) return setError('Enter the branch name.');
    setBusy(true);
    try {
      const saved = await catalogue.updateProductQuotation(current.id, {
        name: name.trim(),
        version: current.version,
      });
      setCurrent(saved);
      setName(saved.name);
      setOk('Saved.');
    } catch (err) {
      setError(isStale(err) ? staleText : (detailOf(err) ?? 'Could not save the branch.'));
    } finally {
      setBusy(false);
    }
  }

  async function toggleActive() {
    if (busy) return;
    setBusy(true);
    setError(null);
    setOk(null);
    try {
      const saved = await catalogue.setProductQuotationActive(
        current.id,
        !current.active,
        current.version,
      );
      setCurrent(saved);
      setOk(
        saved.active
          ? 'The branch is active.'
          : 'The branch is deactivated. Clients that have it keep it, but it can no longer be chosen.',
      );
    } catch (err) {
      setError(isStale(err) ? staleText : (detailOf(err) ?? 'Could not change the branch.'));
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <h1>Edit {current.name}</h1>
      <p className="muted">
        <span className={`badge ${current.active ? 'active' : 'inactive'}`}>
          {current.active ? 'active' : 'inactive'}
        </span>
      </p>
      <form className="ac-card" onSubmit={save} noValidate>
        {error && (
          <p className="alert error" role="alert">
            {error}
          </p>
        )}
        {ok && (
          <p className="alert ok" role="status">
            {ok}
          </p>
        )}
        <div className="ac-field">
          <label htmlFor="pq-name">Name</label>
          <input
            id="pq-name"
            value={name}
            maxLength={100}
            onChange={(e) => setName(e.target.value)}
            autoComplete="off"
          />
          <p className="ac-hint">
            Names must be unique, ignoring capitals and extra spaces. A rename shows on every client
            that has it.
          </p>
        </div>
        <div className="ac-actions">
          <button type="submit" className="btn primary" disabled={busy}>
            {busy ? 'Saving...' : 'Save changes'}
          </button>
          <button type="button" className="btn" onClick={toggleActive} disabled={busy}>
            {current.active ? 'Deactivate' : 'Activate'}
          </button>
          <Link className="btn" to="/branches">
            Back to branches
          </Link>
        </div>
      </form>
    </>
  );
}

export default function EditBranchPage() {
  const loaded = useRecord(catalogue.getProductQuotation);
  return (
    <RecordShell back="/branches" backLabel="Back to branches" noun="branch" state={loaded.state}>
      {loaded.state === 'ok' && <BranchForm key={loaded.id} branch={loaded.record} />}
    </RecordShell>
  );
}
