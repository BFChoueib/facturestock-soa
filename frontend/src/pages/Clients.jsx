import { useEffect, useState } from "react";
import { getClients, addClient, deleteClient } from "../api";

export default function Clients() {
  const [clients, setClients] = useState([]);
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [phone, setPhone] = useState("");

  async function load() {
    setClients(await getClients());
  }

  useEffect(() => {
    load();
  }, []);

  async function handleAdd() {
    if (name.trim() === "") return;
    await addClient({ name, email, phone });
    setName("");
    setEmail("");
    setPhone("");
    load();
  }

  async function handleDelete(id) {
    try {
      await deleteClient(id);
      load();
    } catch (e) {
      alert("Cannot delete this client. It is probably used in an invoice.");
    }
  }

  return (
    <div>
      <h2>Clients</h2>

      <div className="form">
        <input placeholder="Name" value={name} onChange={(e) => setName(e.target.value)} />
        <input placeholder="Email" value={email} onChange={(e) => setEmail(e.target.value)} />
        <input placeholder="Phone" value={phone} onChange={(e) => setPhone(e.target.value)} />
        <button onClick={handleAdd}>Add client</button>
      </div>

      <table>
        <thead>
          <tr>
            <th>ID</th>
            <th>Name</th>
            <th>Email</th>
            <th>Phone</th>
            <th></th>
          </tr>
        </thead>
        <tbody>
          {clients.map((c) => (
            <tr key={c.id}>
              <td>{c.id}</td>
              <td>{c.name}</td>
              <td>{c.email}</td>
              <td>{c.phone}</td>
              <td>
                <button onClick={() => handleDelete(c.id)}>Delete</button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}