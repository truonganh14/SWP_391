import { Info, ShieldUser, UsersRound } from "lucide-react";
import { useEffect, useEffectEvent, useState } from "react";
import { BranchApiError, branchErrorMessage, branchService } from "../branch";
import type { BranchManager } from "../branch";
import { useBranchDetail } from "../components/BranchDetailLayout";

export default function BranchStaffPage() {
  const { branch, token, onExpired } = useBranchDetail();
  const [managers, setManagers] = useState<BranchManager[]>();
  const [error, setError] = useState("");
  const [attempt, setAttempt] = useState(0);
  const expire = useEffectEvent(() => onExpired());

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    setManagers(undefined);
    setError("");
    void branchService.list(token, signal).then((branches) => {
      if (signal.aborted) return;
      const current = branches.find((item) => item.id === branch.id && item.restaurantId === branch.restaurantId);
      setManagers(current?.managerIds ?? []);
    }).catch((failure: unknown) => {
      if (signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setError(branchErrorMessage(failure));
    });
    return () => controller.abort();
  }, [token, branch.id, branch.restaurantId, attempt]);

  return (
    <div className="bd-settings-grid">
      <section className="surface bd-module-card" aria-labelledby="bd-staff-managers-title">
        <div className="bd-module-head">
          <div className="bd-module-title">
            <span className="branch-symbol"><ShieldUser size={20} aria-hidden="true" /></span>
            <div>
              <h2 id="bd-staff-managers-title">Quản lý được phân công</h2>
              <p>Danh sách Manager hiện đang được gắn với chi nhánh {branch.name} từ dữ liệu Backend.</p>
            </div>
          </div>
          <span className="bd-tag bd-tag-muted">Dữ liệu hiện có · ID 6</span>
        </div>

        {error ? (
          <div className="branch-empty">
            <p role="alert">{error}</p>
            <button type="button" className="button" onClick={() => setAttempt((value) => value + 1)}>Thử lại</button>
          </div>
        ) : !managers ? (
          <div className="branch-skeleton bd-skeleton-header" role="status" aria-label="Đang tải danh sách quản lý" />
        ) : managers.length ? (
          <ul className="bd-staff-list">
            {managers.map((manager) => (
              <li className="bd-staff-item" key={manager._id}>
                <span className="branch-symbol"><UsersRound size={18} aria-hidden="true" /></span>
                <div className="bd-staff-info">
                  <strong>{manager.name}</strong>
                  <span>{manager.role}{manager.phone ? ` · ${manager.phone}` : ""}</span>
                </div>
              </li>
            ))}
          </ul>
        ) : (
          <div className="bd-note">
            <Info size={17} aria-hidden="true" />
            <span>Chưa có Manager nào được phân công cho chi nhánh này.</span>
          </div>
        )}
      </section>

      <section className="surface bd-module-card" aria-labelledby="bd-staff-pending-title">
        <div className="bd-module-head">
          <div className="bd-module-title">
            <span className="branch-symbol"><UsersRound size={20} aria-hidden="true" /></span>
            <div>
              <h2 id="bd-staff-pending-title">Quản lý nhân sự chi nhánh</h2>
              <p>
                Các nghiệp vụ danh sách nhân sự đầy đủ, tìm kiếm, lọc theo vai trò, phân công/thu hồi
                Manager, Staff, KDS và cập nhật trạng thái đang chờ hoàn thiện API WF2-14 &amp; WF2-15.
              </p>
            </div>
          </div>
          <span className="bd-tag">Đang chờ API · WF2-14 / WF2-15</span>
        </div>

        <dl className="bd-contract-grid">
          <div>
            <dt>API hiện đã có trên Backend</dt>
            <dd>
              <ul className="bd-contract-list">
                <li><code>GET /api/branches/</code> — Trả danh sách Manager đang gán trên <code>Branch.managerIds</code></li>
                <li><code>POST /api/branches/managers</code> — Ghi nhận phân công Manager theo <code>branchId</code> và <code>managerId</code> (chỉ Owner)</li>
              </ul>
            </dd>
          </div>
          <div>
            <dt>API đang chờ WF2-14 &amp; WF2-15</dt>
            <dd>
              <ul className="bd-contract-list">
                <li>Danh sách nhân sự thuộc chi nhánh (<code>Branch.managerIds</code> &amp; <code>User.branchId</code>), tìm kiếm và lọc theo vai trò (MANAGER, STAFF, KDS)</li>
                <li>Tìm ứng viên đủ điều kiện cùng nhà hàng để gán Manager / Staff / KDS</li>
                <li>Thu hồi phân công và cập nhật trạng thái hoạt động tài khoản nhân sự</li>
              </ul>
            </dd>
          </div>
        </dl>

        <div className="bd-note">
          <Info size={17} aria-hidden="true" />
          <span>
            Quyền truy cập và phân công nhân sự luôn được xác minh phía Backend qua JWT, Role và
            Tenant Isolation — giao diện không tạo dữ liệu nhân sự giả hay thao tác cấp quyền phía Client.
          </span>
        </div>
      </section>
    </div>
  );
}
