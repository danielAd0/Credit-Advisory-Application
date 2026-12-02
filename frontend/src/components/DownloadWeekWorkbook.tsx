import { useEffect, useRef, useState, type FormEvent } from 'react';
import { ApiError, detailOf, downloadWeekWorkbook, idReveal } from '../api';
import './reveal.css';

/**
 * "Download as Excel workbook" (admin only, Reports page, week view). The file
 * holds clients' full ID numbers, so the admin always enters their password
 * first; the server checks it too, and records the download in the audit log.
 * Render it with key={weekStarting}, so choosing another week starts it afresh.
 */
export default function DownloadWeekWorkbook({ weekStarting }: { weekStarting: string }) {
  const [asking, setAsking] = useState(false);
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [savedAs, setSavedAs] = useState<string | null>(null);
  const passwordInput = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (asking) passwordInput.current?.focus();
  }, [asking]);

  function open() {
    setError(null);
    setSavedAs(null);
    setAsking(true);
  }

  function cancel() {
    setPassword('');
    setError(null);
    setAsking(false);
  }

  async function confirm(e: FormEvent) {
    e.preventDefault();
    if (busy) return;
    if (!password) {
      setError('Enter your password.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await idReveal.confirmPassword(password);
    } catch (err) {
      setPassword('');
      setError(detailOf(err) ?? 'Could not check your password. Try again.');
      setBusy(false);
      passwordInput.current?.focus();
      return;
    }
    setPassword('');
    try {
      setSavedAs(await downloadWeekWorkbook(weekStarting));
      setAsking(false);
    } catch (err) {
      setAsking(false);
      setError(
        detailOf(err) ??
          (err instanceof ApiError && err.status === 404
            ? 'That week has no sales to export.'
            : 'Could not download the workbook. Try again.'),
      );
    }
    setBusy(false);
  }

  return (
    <div className="rv rp-workbook">
      {!asking && (
        <button type="button" className="btn rp-download" onClick={open}>
          Download as Excel workbook
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
            <path d="M12 4v14M6 12l6 6 6-6" strokeLinecap="round" strokeLinejoin="round" />
          </svg>
        </button>
      )}

      {asking && (
        <form className="rv-box" onSubmit={confirm} noValidate>
          <label htmlFor="rp-workbook-password">Enter your password to download the workbook</label>
          <p className="rv-note">
            The workbook holds clients&apos; full ID numbers. Keep it on this computer: never email it
            or put it in a shared folder, and delete it when you are done. The download is recorded in
            the audit log.
          </p>
          <div className="rv-row">
            <input
              id="rp-workbook-password"
              ref={passwordInput}
              type="password"
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
            />
            <button type="submit" className="btn primary" disabled={busy}>
              {busy ? 'Preparing the file...' : 'Download'}
            </button>
            <button type="button" className="btn" onClick={cancel} disabled={busy}>
              Cancel
            </button>
          </div>
        </form>
      )}

      {savedAs && (
        <p className="rv-note" role="status">
          Saved as {savedAs}. Delete it when you are done.
        </p>
      )}

      {error && (
        <p className="alert error rv-error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}
