import { useState } from "react";
import { useNavigate } from "react-router-dom";
import { login, saveSession } from "../api";

export default function Login() {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const navigate = useNavigate();

  async function handleLogin(e) {
    e.preventDefault();
    setError("");
    try {
      const data = await login(username, password);
      saveSession(data.token, data.username);
      navigate("/clients");
    } catch (err) {
      setError(err.message);
    }
  }

  return (
    <div className="container login">
      <h1>Facture & Stock</h1>
      <h2>Log in</h2>
      <form onSubmit={handleLogin} className="login-form">
        <input
          placeholder="Username"
          value={username}
          onChange={(e) => setUsername(e.target.value)}
        />
        <input
          type="password"
          placeholder="Password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
        />
        <button type="submit">Log in</button>
      </form>
      {error && <p className="error">{error}</p>}
    </div>
  );
}