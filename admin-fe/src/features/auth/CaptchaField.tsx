import { RefreshCw } from "lucide-react";
import { useCallback, useState } from "react";
import { apiJson } from "@/shared/auth";

export interface CaptchaChallenge { captchaId: string; image: string }

/** Captcha cua backend (GET /auth/captcha): dung 1 lan, nen sau MOI lan gui phai lay anh moi. */
export function useCaptcha() {
  const [challenge, setChallenge] = useState<CaptchaChallenge | null>(null);
  const [loading, setLoading] = useState(false);
  const load = useCallback(async () => {
    setLoading(true);
    try {
      const response = await apiJson<{ data: CaptchaChallenge }>("/auth/captcha");
      setChallenge(response.data);
    } catch {
      setChallenge(null);
    } finally {
      setLoading(false);
    }
  }, []);
  const reset = useCallback(() => setChallenge(null), []);
  return { challenge, loading, load, reset };
}

export function CaptchaField({ challenge, loading, onRefresh }: {
  challenge: CaptchaChallenge; loading: boolean; onRefresh: () => void;
}) {
  return (
    <div className="captcha-field">
      <div className="captcha-row">
        <img src={challenge.image} alt="Ảnh captcha" width={170} height={56} />
        <button className="button button-small" type="button" onClick={onRefresh} disabled={loading}>
          <RefreshCw size={14} aria-hidden="true" /> Đổi ảnh
        </button>
      </div>
      <label>Nhập ký tự trong ảnh
        <input key={challenge.captchaId} name="captcha" required maxLength={8} autoComplete="off"
          autoCapitalize="characters" spellCheck={false} className="captcha-input" />
      </label>
    </div>
  );
}
