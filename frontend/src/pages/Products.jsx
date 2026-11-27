import { useEffect, useState } from "react";
import { getProducts, addProduct, deleteProduct } from "../api";

export default function Products() {
  const [products, setProducts] = useState([]);
  const [name, setName] = useState("");
  const [price, setPrice] = useState("");
  const [stock, setStock] = useState("");

  async function load() {
    setProducts(await getProducts());
  }

  useEffect(() => {
    load();
  }, []);

  async function handleAdd() {
    if (name.trim() === "" || price === "" || stock === "") return;
    await addProduct({ name, price: Number(price), stock: Number(stock) });
    setName("");
    setPrice("");
    setStock("");
    load();
  }

  async function handleDelete(id) {
    try {
      await deleteProduct(id);
      load();
    } catch (e) {
      alert("Cannot delete this product. It is probably used in an invoice.");
    }
  }

  return (
    <div>
      <h2>Products</h2>

      <div className="form">
        <input placeholder="Name" value={name} onChange={(e) => setName(e.target.value)} />
        <input
          type="number"
          min="0"
          step="0.01"
          placeholder="Price"
          value={price}
          onChange={(e) => setPrice(e.target.value)}
        />
        <input
          type="number"
          min="0"
          placeholder="Stock"
          value={stock}
          onChange={(e) => setStock(e.target.value)}
        />
        <button onClick={handleAdd}>Add product</button>
      </div>

      <table>
        <thead>
          <tr>
            <th>ID</th>
            <th>Name</th>
            <th>Price</th>
            <th>Stock</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          {products.map((p) => (
            <tr key={p.id}>
              <td>{p.id}</td>
              <td>{p.name}</td>
              <td>{p.price}</td>
              <td>{p.stock}</td>
              <td>
                <button onClick={() => handleDelete(p.id)}>Delete</button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}