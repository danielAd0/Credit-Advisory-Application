import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { catalogue, detailOf, isStale, type Product } from '../api';
import ProductFields from './ProductFields';
import RecordShell from './RecordShell';
import { productFields, toForm, type Form } from './productForm';
import { useRecord } from './useRecord';
import './addclient.css';
import './consultants.css';

const staleText = 'Someone else changed this product. Refresh the page and try again.';

function ProductForm({ product }: { product: Product }) {
  const [v, setV] = useState<Form>(toForm(product));
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [current, setCurrent] = useState<Product>(product);

  async function save(e: FormEvent) {
    e.preventDefault();
    if (busy) return;
    setError(null);
    setOk(null);
    const checked = productFields(v);
    if (checked.error !== undefined) return setError(checked.error);
    setBusy(true);
    try {
      const saved = await catalogue.updateProduct(current.id, {
        ...checked.fields,
        version: current.version,
      });
      setCurrent(saved);
      setV(toForm(saved));
      setOk('Saved.');
    } catch (err) {
      setError(isStale(err) ? staleText : (detailOf(err) ?? 'Could not save the product.'));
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
      const saved = await catalogue.setProductActive(current.id, !current.active, current.version);
      setCurrent(saved);
      setOk(saved.active ? 'The product is active.' : 'The product is deactivated.');
    } catch (err) {
      setError(isStale(err) ? staleText : (detailOf(err) ?? 'Could not change the product.'));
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
        <ProductFields v={v} onChange={setV} codeLocked />
        <div className="ac-actions">
          <button type="submit" className="btn primary" disabled={busy}>
            {busy ? 'Saving...' : 'Save changes'}
          </button>
          <button type="button" className="btn" onClick={toggleActive} disabled={busy}>
            {current.active ? 'Deactivate' : 'Activate'}
          </button>
          <Link className="btn" to="/products">
            Back to products
          </Link>
        </div>
      </form>
    </>
  );
}

export default function EditProductPage() {
  const loaded = useRecord(catalogue.getProduct);
  return (
    <RecordShell back="/products" backLabel="Back to products" noun="product" state={loaded.state}>
      {loaded.state === 'ok' && <ProductForm key={loaded.id} product={loaded.record} />}
    </RecordShell>
  );
}
