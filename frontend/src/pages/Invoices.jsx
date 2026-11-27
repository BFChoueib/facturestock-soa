import { useEffect, useState } from "react";
import { getClients, getProducts, getInvoices, createInvoice } from "../api";
import { downloadInvoicePdf } from "../pdf";

export default function Invoices() {
  const [clients, setClients] = useState([]);
  const [products, setProducts] = useState([]);
  const [invoices, setInvoices] = useState([]);

  const [clientId, setClientId] = useState("");
  const [productId, setProductId] = useState("");
  const [quantity, setQuantity] = useState(1);
  const [lines, setLines] = useState([]);
  const [error, setError] = useState("");

  async function load() {
    const [c, p, i] = await Promise.all([getClients(), getProducts(), getInvoices()]);
    setClients(c);
    setProducts(p);
    setInvoices(i);
  }

  useEffect(() => {
    load();
  }, []);

  function findProduct(id) {
    return products.find((p) => p.id === Number(id));
  }

  function handleAddLine() {
    const qty = Number(quantity);
    if (productId === "" || qty <= 0) return;

    const existing = lines.find((l) => l.productId === productId);
    if (existing) {
      setLines(
        lines.map((l) =>
          l.productId === productId ? { ...l, quantity: l.quantity + qty } : l
        )
      );
    } else {
      setLines([...lines, { productId, quantity: qty }]);
    }
    setProductId("");
    setQuantity(1);
  }

  function handleRemoveLine(id) {
    setLines(lines.filter((l) => l.productId !== id));
  }

  const total = lines.reduce((sum, l) => {
    const p = findProduct(l.productId);
    return sum + (p ? p.price * l.quantity : 0);
  }, 0);

  async function handleCreate() {
    setError("");
    if (clientId === "") {
      setError("Choose a client first.");
      return;
    }
    if (lines.length === 0) {
      setError("Add at least one line.");
      return;
    }
    try {
      await createInvoice({
        clientId: Number(clientId),
        lines: lines.map((l) => ({
          productId: Number(l.productId),
          quantity: l.quantity,
        })),
      });
      setClientId("");
      setLines([]);
      load();
    } catch (e) {
      setError(e.message);
    }
  }

  return (
    <div>
      <h2>New invoice</h2>

      <div className="form">
        <select value={clientId} onChange={(e) => setClientId(e.target.value)}>
          <option value="">Choose a client</option>
          {clients.map((c) => (
            <option key={c.id} value={c.id}>
              {c.name}
            </option>
          ))}
        </select>
      </div>

      <div className="form">
        <select value={productId} onChange={(e) => setProductId(e.target.value)}>
          <option value="">Choose a product</option>
          {products.map((p) => (
            <option key={p.id} value={p.id}>
              {p.name} ({p.price} DT, stock {p.stock})
            </option>
          ))}
        </select>
        <input
          type="number"
          min="1"
          value={quantity}
          onChange={(e) => setQuantity(e.target.value)}
        />
        <button onClick={handleAddLine}>Add line</button>
      </div>

      {lines.length > 0 && (
        <table>
          <thead>
            <tr>
              <th>Product</th>
              <th>Quantity</th>
              <th>Unit price</th>
              <th>Line total</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {lines.map((l) => {
              const p = findProduct(l.productId);
              return (
                <tr key={l.productId}>
                  <td>{p ? p.name : l.productId}</td>
                  <td>{l.quantity}</td>
                  <td>{p ? p.price : ""}</td>
                  <td>{p ? (p.price * l.quantity).toFixed(2) : ""}</td>
                  <td>
                    <button onClick={() => handleRemoveLine(l.productId)}>Remove</button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      )}

      <p>
        <strong>Total: {total.toFixed(2)} DT</strong>
      </p>
      <button onClick={handleCreate}>Create invoice</button>
      {error && <p className="error">{error}</p>}

      <h2>All invoices</h2>
      <table>
        <thead>
          <tr>
            <th>Number</th>
            <th>Date</th>
            <th>Client</th>
            <th>Lines</th>
            <th>Total</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          {[...invoices].reverse().map((inv) => (
            <tr key={inv.id}>
              <td>{inv.number}</td>
              <td>{inv.date}</td>
              <td>{inv.client ? inv.client.name : ""}</td>
              <td>{inv.lines.length}</td>
              <td>{inv.total} DT</td>
              <td>
                <button onClick={() => downloadInvoicePdf(inv)}>PDF</button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}