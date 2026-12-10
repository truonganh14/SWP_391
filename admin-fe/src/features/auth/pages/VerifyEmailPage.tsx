import { ArrowLeft, MailCheck } from "lucide-react";
import { useLayoutEffect, useState } from "react";
import type { FormEvent } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { apiJson, AuthError } from "../../../shared/api/auth";
import { useCooldown } from "../authForm";

export default function VerifyEmailPage() {
  const navigate = useNavigate();
  const { state } = useLocation();
  const [email, setEmail] = useState<string>(typeof state?.email === "string" ? state.email : "");
  const [notice, setNotice] = useState<string>(typeof state?.notice === "string" ? state.notice : "");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  // Vua dang ky / vua duoc gui ma thi doi 60 giay moi cho gui lai.
  const [cooldown, startCooldown] = useCooldown(state?.notice ? 60 : 0);

  useLayoutEffect(() => { document.title = "Xác thực email | DineAura"; }, []);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const otp = String(new FormData(event.currentTarget).get("otp")).trim();
    setBusy(true);
    setError("");
    try {
      await apiJson("/auth/verify-email", undefined, { body: { email, otp } });
      navigate("/login", { replace: true, state: { notice: "Xác thực email thành công. Hãy đăng nhập." } });
    } catch (failure) {
      setError(failure instanceof AuthError ? failure.message : "Không thể kết nối máy chủ.");
    } finally {
      setBusy(false);
    }
  }

  async function resend() {
    if (!email) { setError("Hãy nhập email."); return; }
    setError("");
    try {
      await apiJson("/auth/resend-verify-email", undefined, { body: { email } });
      setNotice("Nếu email chưa xác thực, mã OTP mới đã được gửi.");
      startCooldown();
    } catch (failure) {
      setError(failure instanceof AuthError ? failure.message : "Không thể kết nối máy chủ.");
    }
  }

  return (
    <main className="login-page">
      <form onSubmit={submit} className="login-card surface" aria-busy={busy}>
        <span className="brand-icon"><MailCheck size={21} /></span>
        <h1>Xác thực email</h1>
        {notice && <p className="auth-notice" role="status">{notice}</p>}
        <label>Email<input name="email" type="email" required value={email}
          onChange={(event) => setEmail(event.target.value)} autoComplete="email" /></label>
        <label>Mã OTP (6 chữ số)
          <input name="otp" required inputMode="numeric" pattern="[0-9]{6}" maxLength={6}
            autoComplete="one-time-code" className="otp-input" />
        </label>
        <p className="panel-note">Mã có hiệu lực 10 phút. Kiểm tra cả mục Spam.</p>
        {error && <p className="login-error" role="alert">{error}</p>}
        <button className="button primary" type="submit" disabled={busy}>{busy ? "Đang xác thực…" : "Xác thực"}</button>
        <button className="button" type="button" onClick={resend} disabled={cooldown > 0}>
          {cooldown > 0 ? `Gửi lại mã sau ${cooldown} giây` : "Gửi lại mã"}
        </button>
        <Link className="back-link" to="/login"><ArrowLeft size={16} /> Về trang đăng nhập</Link>
      </form>
    </main>
  );
}
