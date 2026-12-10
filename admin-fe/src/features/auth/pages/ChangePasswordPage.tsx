import { KeyRound } from "lucide-react";
import { useState } from "react";
import type { FormEvent } from "react";
import { apiJson, AuthError } from "../../../shared/api/auth";
import { passwordHint, passwordProblem } from "../authForm";

interface Props {
  token: string;
  /** Doi mat khau xong backend thu hoi token cu va tra token moi: App luu lai token moi. */
  onTokenChanged: (accessToken: string) => void;
  onExpired: () => void;
}

export default function ChangePasswordPage({ token, onTokenChanged, onExpired }: Props) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [done, setDone] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const values = new FormData(form);
    const newPassword = String(values.get("newPassword"));
    const problem = passwordProblem(newPassword, String(values.get("confirm")));
    if (problem) { setError(problem); return; }
    setBusy(true);
    setError("");
    setDone(false);
    try {
      const body = await apiJson<{ accessToken: string }>("/api/users/me/password", token, {
        method: "PUT", body: { currentPassword: String(values.get("currentPassword")), newPassword },
      });
      form.reset();
      setDone(true);
      onTokenChanged(body.accessToken);
    } catch (failure) {
      if (failure instanceof AuthError && failure.status === 401) { onExpired(); return; }
      setError(failure instanceof AuthError ? failure.message : "Không thể kết nối máy chủ.");
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="wf1-page">
      <header className="wf1-header"><h1>Đổi mật khẩu</h1>
        <p>Sau khi đổi, các thiết bị khác đang đăng nhập tài khoản này sẽ bị đăng xuất.</p></header>
      <form className="surface wf1-form" onSubmit={submit} aria-busy={busy}>
        <label>Mật khẩu hiện tại<input name="currentPassword" type="password" required autoComplete="current-password" /></label>
        <label>Mật khẩu mới<input name="newPassword" type="password" required autoComplete="new-password" /></label>
        <label>Nhập lại mật khẩu mới<input name="confirm" type="password" required autoComplete="new-password" /></label>
        <p className="panel-note">{passwordHint}</p>
        {error && <p className="login-error" role="alert">{error}</p>}
        {done && <p className="auth-notice" role="status">Đã đổi mật khẩu.</p>}
        <button className="button primary" type="submit" disabled={busy}><KeyRound size={16} /> {busy ? "Đang lưu…" : "Đổi mật khẩu"}</button>
      </form>
    </section>
  );
}
