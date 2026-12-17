import { ArrowLeft, KeyRound } from "lucide-react";
import { useLayoutEffect, useState } from "react";
import type { FormEvent } from "react";
import { Link, useNavigate } from "react-router-dom";
import { apiJson, AuthError } from "@/shared/auth";
import { passwordHint, passwordProblem, useCooldown } from "./authForm";
import { CaptchaField, useCaptcha } from "./CaptchaField";

/** Buoc 1: nhap email de nhan OTP. Buoc 2: nhap OTP + mat khau moi. */
export default function ForgotPasswordPage() {
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [sent, setSent] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [cooldown, startCooldown] = useCooldown();
  const captcha = useCaptcha();

  useLayoutEffect(() => { document.title = "Quên mật khẩu | DineAura"; }, []);

  async function run(action: () => Promise<void>) {
    setBusy(true);
    setError("");
    try {
      await action();
    } catch (failure) {
      setError(failure instanceof AuthError ? failure.message : "Không thể kết nối máy chủ.");
      const code = failure instanceof AuthError ? failure.code : undefined;
      if (code === "OTP_TOO_MANY_ATTEMPTS" || code === "OTP_EXPIRED") captcha.reset();
      else if (captcha.challenge || code === "CAPTCHA_REQUIRED") void captcha.load();
    } finally {
      setBusy(false);
    }
  }

  const requestOtp = () => run(async () => {
    await apiJson("/auth/forgot-password", undefined, { body: { email } });
    setSent(true);
    captcha.reset();
    startCooldown();
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!sent) { void requestOtp(); return; }
    const values = new FormData(event.currentTarget);
    const newPassword = String(values.get("newPassword"));
    const problem = passwordProblem(newPassword, String(values.get("confirm")));
    if (problem) { setError(problem); return; }
    void run(async () => {
      await apiJson("/auth/reset-password", undefined,
        { body: { email, otp: String(values.get("otp")).trim(), newPassword,
          captchaId: captcha.challenge?.captchaId,
          captchaAnswer: captcha.challenge ? String(values.get("captcha") ?? "").trim() : undefined } });
      navigate("/login", { replace: true, state: { notice: "Đặt lại mật khẩu thành công. Hãy đăng nhập bằng mật khẩu mới." } });
    });
  }

  return (
    <main className="login-page">
      <form onSubmit={submit} className="login-card surface" aria-busy={busy}>
        <span className="brand-icon"><KeyRound size={21} /></span>
        <h1>Quên mật khẩu</h1>
        <label>Email<input name="email" type="email" required value={email} readOnly={sent}
          onChange={(event) => setEmail(event.target.value)} autoComplete="email" /></label>
        {sent && <>
          <p className="auth-notice" role="status">Nếu email tồn tại, mã OTP đặt lại mật khẩu đã được gửi.</p>
          <label>Mã OTP (6 chữ số)
            <input name="otp" required inputMode="numeric" pattern="[0-9]{6}" maxLength={6}
              autoComplete="one-time-code" className="otp-input" />
          </label>
          <label>Mật khẩu mới<input name="newPassword" type="password" required autoComplete="new-password" /></label>
          <label>Nhập lại mật khẩu mới<input name="confirm" type="password" required autoComplete="new-password" /></label>
          <p className="panel-note">{passwordHint}</p>
          {captcha.challenge && <CaptchaField challenge={captcha.challenge} loading={captcha.loading} onRefresh={() => void captcha.load()} />}
        </>}
        {error && <p className="login-error" role="alert">{error}</p>}
        <button className="button primary" type="submit" disabled={busy}>
          {busy ? "Đang xử lý…" : sent ? "Đặt lại mật khẩu" : "Gửi mã OTP"}
        </button>
        {sent && <button className="button" type="button" onClick={() => void requestOtp()} disabled={busy || cooldown > 0}>
          {cooldown > 0 ? `Gửi lại mã sau ${cooldown} giây` : "Gửi lại mã"}
        </button>}
        <Link className="back-link" to="/login"><ArrowLeft size={16} /> Về trang đăng nhập</Link>
      </form>
    </main>
  );
}
