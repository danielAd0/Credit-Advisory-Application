import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';

/** The back link, and what an edit page shows until its record is ready. */
export default function RecordShell({
  back,
  backLabel,
  noun,
  state,
  children,
}: {
  back: string;
  backLabel: string;
  noun: string;
  state: 'loading' | 'missing' | 'failed' | 'ok';
  children?: ReactNode;
}) {
  return (
    <div className="ac">
      <Link className="cd-back" to={back}>
        &larr; {backLabel}
      </Link>
      {state === 'missing' && (
        <>
          <h1>{noun[0].toUpperCase() + noun.slice(1)} not found</h1>
          <p className="muted">This {noun} does not exist.</p>
        </>
      )}
      {state === 'failed' && (
        <p className="alert error" role="alert">
          Could not load this {noun}. Refresh and try again.
        </p>
      )}
      {state === 'loading' && <p className="muted">Loading...</p>}
      {state === 'ok' && children}
    </div>
  );
}
