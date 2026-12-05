import { ArrowLeft, UtensilsCrossed } from "lucide-react";
import { useLayoutEffect, useRef, useState } from "react";
import type { FormEvent } from "react";
import { Link } from "react-router-dom";
import { signIn } from "../auth";
import type { AdminSession } from "../auth";

interface Props {
  onLogin: (session: AdminSession) => void;
  message?: string;
}

export default function LoginPage({ onLogin, message }: Props) {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const pending = useRef<AbortController>(null);

  useLayoutEffect(() => {
    document.title = "Đăng nhập DineAura";
    return () => pending.current?.abort();
  }, []);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const values = new FormData(form);
    pending.current?.abort();
    const request = new AbortController();
    pending.current = request;
    const loginPath = window.location.pathname;
    // Browser history may change before the router commits and unmounts this page.
    const isCurrent = () => pending.current === request && !request.signal.aborted && window.location.pathname === loginPath;

    setLoading(true);
    setError("");
    try {
      const session = await signIn(String(values.get("email")), String(values.get("password")), request.signal);
      if (!isCurrent()) return;
      form.reset();
      onLogin(session);
    } catch (error) {
      if (!isCurrent()) return;
      setError(error instanceof TypeError || error instanceof DOMException
        ? "Không thể kết nối máy chủ. Kiểm tra backend và cấu hình CORS."
        : "Đăng nhập thất bại. Vui lòng kiểm tra tài khoản và thử lại.");
    } finally {
      if (pending.current === request) {
        if (isCurrent()) setLoading(false);
        pending.current = null;
      }
    }
  }

  return (
    <main className="login-page">
      <form onSubmit={submit} className="login-card surface" aria-busy={loading}>
        <span className="brand-icon"><UtensilsCrossed size={21} /></span>
        <h1>Đăng nhập DineAura</h1>
        {message && <p className="login-error" role="status">{message}</p>}
        <label>Email<input name="email" type="email" required autoComplete="username" /></label>
        <label>Mật khẩu<input name="password" type="password" required autoComplete="current-password" /></label>
        {error && <p className="login-error" role="alert">{error}</p>}
        <button className="button primary" type="submit">
          {loading ? "Đăng nhập lại" : "Đăng nhập"}
        </button>
        {loading && <p className="panel-note" role="status">Đang đăng nhập…</p>}
        <Link className="back-link" to="/dashboard"><ArrowLeft size={16} /> Về Dashboard</Link>
      </form>
    </main>
  );
}
