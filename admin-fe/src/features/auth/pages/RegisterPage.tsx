import { ArrowLeft, UtensilsCrossed } from "lucide-react";
import { useLayoutEffect, useState } from "react";
import type { FormEvent } from "react";
import { Link, useNavigate } from "react-router-dom";
import { apiJson, AuthError } from "../../../shared/api/auth";
import { passwordHint, passwordProblem } from "../authForm";

export default function RegisterPage() {
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  useLayoutEffect(() => { document.title = "Đăng ký DineAura"; }, []);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    const name = String(values.get("name")).trim();
    const email = String(values.get("email")).trim();
    const password = String(values.get("password"));
    const problem = passwordProblem(password, String(values.get("confirm")));
    if (problem) { setError(problem); return; }

    setBusy(true);
    setError("");
    try {
      await apiJson("/auth/signup", undefined, { body: { name, email, password } });
      navigate("/verify-email", { state: { email, notice: "Đăng ký thành công. Mã OTP đã được gửi tới email của bạn." } });
    } catch (failure) {
      if (failure instanceof AuthError && failure.code === "EMAIL_NOT_VERIFIED") {
        navigate("/verify-email", { state: { email, notice: failure.message } });
        return;
      }
      setError(failure instanceof AuthError ? failure.message : "Không thể kết nối máy chủ.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <main className="login-page">
      <form onSubmit={submit} className="login-card surface" aria-busy={busy}>
        <span className="brand-icon"><UtensilsCrossed size={21} /></span>
        <h1>Đăng ký chủ nhà hàng</h1>
        <label>Họ tên<input name="name" required maxLength={100} autoComplete="name" /></label>
        <label>Email<input name="email" type="email" required autoComplete="email" /></label>
        <label>Mật khẩu<input name="password" type="password" required autoComplete="new-password" /></label>
        <label>Nhập lại mật khẩu<input name="confirm" type="password" required autoComplete="new-password" /></label>
        <p className="panel-note">{passwordHint}</p>
        {error && <p className="login-error" role="alert">{error}</p>}
        <button className="button primary" type="submit" disabled={busy}>{busy ? "Đang đăng ký…" : "Đăng ký"}</button>
        <p className="auth-switch">Đã có tài khoản? <Link to="/login">Đăng nhập</Link></p>
        <Link className="back-link" to="/login"><ArrowLeft size={16} /> Về trang đăng nhập</Link>
      </form>
    </main>
  );
}
