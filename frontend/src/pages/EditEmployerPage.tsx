import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { catalogue, detailOf, isStale, type Employer } from '../api';
import EmployerFields from './EmployerFields';
import RecordShell from './RecordShell';
import { employerFields, toForm, type Form } from './employerForm';
import { useRecord } from './useRecord';
import './addclient.css';
import './consultants.css';

const staleText = 'Someone else changed this employer. Refresh the page and try again.';

function EmployerForm({ employer }: { employer: Employer }) {
  const [v, setV] = useState<Form>(toForm(employer));
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [current, setCurrent] = useState<Employer>(employer);

  async function save(e: FormEvent) {
    e.preventDefault();
    if (busy) return;
    setError(null);
    setOk(null);
    if (!v.name.trim()) return setError('Enter the employer name.');
    setBusy(true);
    try {
      const saved = await catalogue.updateEmployer(current.id, {
        ...employerFields(v),
        version: current.version,
      });
      setCurrent(saved);
      setV(toForm(saved));
      setOk('Saved.');
    } catch (err) {
      setError(isStale(err) ? staleText : (detailOf(err) ?? 'Could not save the employer.'));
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
      const saved = await catalogue.setEmployerActive(current.id, !current.active, current.version);
      setCurrent(saved);
      setOk(saved.active ? 'The employer is active.' : 'The employer is deactivated.');
    } catch (err) {
      setError(isStale(err) ? staleText : (detailOf(err) ?? 'Could not change the employer.'));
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
        {current.needsReview && (
          <>
            {' '}
            <span className="badge review">needs review</span>
          </>
        )}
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
        <EmployerFields v={v} onChange={setV} />
        <div className="ac-actions">
          <button type="submit" className="btn primary" disabled={busy}>
            {busy ? 'Saving...' : 'Save changes'}
          </button>
          <button type="button" className="btn" onClick={toggleActive} disabled={busy}>
            {current.active ? 'Deactivate' : 'Activate'}
          </button>
          <Link className="btn" to="/employers">
            Back to employers
          </Link>
        </div>
      </form>
    </>
  );
}

export default function EditEmployerPage() {
  const loaded = useRecord(catalogue.getEmployer);
  return (
    <RecordShell
      back="/employers"
      backLabel="Back to employers"
      noun="employer"
      state={loaded.state}
    >
      {loaded.state === 'ok' && <EmployerForm key={loaded.id} employer={loaded.record} />}
    </RecordShell>
  );
}
