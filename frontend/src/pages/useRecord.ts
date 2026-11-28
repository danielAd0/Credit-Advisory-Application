import { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { ApiError } from '../api';

type Loaded<T> =
  { state: 'loading' } | { state: 'missing' } | { state: 'failed' } | { state: 'ok'; record: T };

/** Loads the record named by the route's :id for an edit page. */
export function useRecord<T>(load: (id: number) => Promise<T>): Loaded<T> & { id: number } {
  const { id: param = '' } = useParams();
  const id = Number(param);
  const valid = Number.isInteger(id) && id > 0;
  const [loaded, setLoaded] = useState<{ id: number; result: Loaded<T> } | null>(null);

  useEffect(() => {
    if (!valid) return;
    let live = true;
    load(id)
      .then((record) => live && setLoaded({ id, result: { state: 'ok', record } }))
      .catch(
        (err: unknown) =>
          live &&
          setLoaded({
            id,
            result: {
              state: err instanceof ApiError && err.status === 404 ? 'missing' : 'failed',
            },
          }),
      );
    return () => {
      live = false;
    };
    // `load` is a stable API function.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id, valid]);

  if (!valid) return { id, state: 'missing' };
  if (!loaded || loaded.id !== id) return { id, state: 'loading' };
  return { id, ...loaded.result };
}
