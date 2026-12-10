import { useEffect, useRef } from "react";

export default function UnsavedSettingsDialog({ logout, onStay, onLeave }: {
  logout: boolean; onStay: () => void; onLeave: () => void;
}) {
  const dialog = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const current = dialog.current;
    current?.showModal();
    return () => current?.close();
  }, []);

  return (
    <dialog ref={dialog} className="surface restaurant-flow restaurant-leave-dialog" role="alertdialog"
      aria-labelledby="unsaved-settings-title" aria-describedby="unsaved-settings-description"
      onCancel={(event) => { event.preventDefault(); onStay(); }}>
      <h2 id="unsaved-settings-title">Có thay đổi chưa lưu</h2>
      <p id="unsaved-settings-description">Bạn sẽ mất các chỉnh sửa nếu {logout ? "đăng xuất" : "rời trang"} lúc này.</p>
      <div>
        <button className="button" type="button" autoFocus onClick={onStay}>Ở lại</button>
        <button className="button restaurant-primary" type="button" onClick={onLeave}>
          {logout ? "Đăng xuất" : "Rời trang"}
        </button>
      </div>
    </dialog>
  );
}
