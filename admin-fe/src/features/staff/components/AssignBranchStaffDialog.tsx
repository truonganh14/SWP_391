import { AlertTriangle, Search, X } from "lucide-react";
import { useEffect, useState } from "react";
import {
  accountStatusLabel,
  BranchStaffApiError,
  branchStaffErrorMessage,
  branchStaffService,
  memberInitials,
  roleLabel,
} from "../api/branchStaffService";
import type { BranchStaffMember } from "../types";
import BranchDialog, { BusyLabel } from "../../branches/components/BranchDialog";

interface Props {
  token: string;
  branchId: string;
  branchName: string;
  targetRole: "STAFF" | "KDS";
  busy: boolean;
  submitError: unknown;
  onExpired: () => void;
  onClose: () => void;
  onConfirm: (userId: string, role: "STAFF" | "KDS", transfer: boolean) => Promise<void>;
}

export default function AssignBranchStaffDialog({
  token,
  branchId,
  branchName,
  targetRole,
  busy,
  submitError,
  onExpired,
  onClose,
  onConfirm,
}: Props) {
  const [searchInput, setSearchInput] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [candidates, setCandidates] = useState<BranchStaffMember[]>();
  const [loadError, setLoadError] = useState("");
  const [attempt, setAttempt] = useState(0);
  const [selectedId, setSelectedId] = useState("");
  const [confirmTransfer, setConfirmTransfer] = useState(false);

  useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedSearch(searchInput.trim()), 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  useEffect(() => {
    const controller = new AbortController();
    setCandidates(undefined);
    setLoadError("");
    void branchStaffService
      .listCandidates(token, controller.signal, branchId, {
        role: targetRole,
        search: debouncedSearch || undefined,
        page: 1,
        limit: 50,
      })
      .then((result) => {
        if (controller.signal.aborted) return;
        setCandidates(result.items);
      })
      .catch((failure: unknown) => {
        if (controller.signal.aborted) return;
        if (failure instanceof BranchStaffApiError && failure.status === 401) {
          onExpired();
          return;
        }
        setLoadError(branchStaffErrorMessage(failure));
      });
    return () => controller.abort();
  }, [token, branchId, targetRole, debouncedSearch, attempt, onExpired]);

  const selected = candidates?.find((item) => item.userId === selectedId);
  const needsTransfer = Boolean(selected && selected.assignmentStatus === "ACTIVE" && selected.branchId);
  const title = targetRole === "KDS" ? "Gán màn hình KDS có sẵn" : "Gán tài khoản Staff có sẵn";

  return (
    <BranchDialog title={title} busy={busy} onClose={onClose} className="bs-dialog-mobile">
      <div className="branch-dialog-body bs-form-grid">
        <p className="bs-muted">
          Chọn tài khoản <strong>{roleLabel(targetRole)}</strong> đang hoạt động trong cùng nhà hàng để phân công vào{" "}
          <strong>{branchName}</strong>.
        </p>

        {Boolean(submitError) && (
          <div className="bs-error-box" role="alert">
            <span>{branchStaffErrorMessage(submitError)}</span>
          </div>
        )}

        <div className="branch-search" role="search">
          <Search size={17} aria-hidden="true" />
          <input
            type="search"
            aria-label="Tìm ứng viên nhân sự"
            placeholder="Tìm theo tên hoặc email..."
            value={searchInput}
            disabled={busy}
            onChange={(event) => setSearchInput(event.target.value)}
          />
          {searchInput && (
            <button
              type="button"
              className="branch-icon-button"
              aria-label="Xóa tìm kiếm"
              onClick={() => setSearchInput("")}
            >
              <X size={15} aria-hidden="true" />
            </button>
          )}
        </div>

        {loadError ? (
          <div className="bs-error-box" role="alert">
            <span>{loadError}</span>
            <button
              type="button"
              className="button button-small"
              onClick={() => setAttempt((prev) => prev + 1)}
            >
              Thử lại
            </button>
          </div>
        ) : !candidates ? (
          <div className="bs-form-grid" role="status" aria-label="Đang tải danh sách ứng viên">
            <div className="branch-skeleton bs-skel-row" aria-hidden="true" />
            <div className="branch-skeleton bs-skel-row" aria-hidden="true" />
          </div>
        ) : candidates.length === 0 ? (
          <div className="bs-empty">
            <p>
              {debouncedSearch
                ? "Không tìm thấy tài khoản phù hợp."
                : `Không có tài khoản ${roleLabel(targetRole)} khả dụng trong nhà hàng.`}
            </p>
          </div>
        ) : (
          <ul className="bs-candidate-list" role="listbox" aria-label="Danh sách tài khoản khả dụng">
            {candidates.map((candidate) => {
              const isSelected = candidate.userId === selectedId;
              const inOtherBranch = candidate.assignmentStatus === "ACTIVE" && Boolean(candidate.branchId);
              return (
                <li key={candidate.userId}>
                  <button
                    type="button"
                    role="option"
                    aria-selected={isSelected}
                    className={`bs-candidate-btn${isSelected ? " bs-candidate-selected" : ""}`}
                    disabled={busy}
                    onClick={() => {
                      setSelectedId(candidate.userId);
                      setConfirmTransfer(false);
                    }}
                  >
                    <span className={`bs-avatar ${targetRole === "KDS" ? "bs-tone-violet" : "bs-tone-orange"}`}>
                      {memberInitials(candidate.fullName)}
                    </span>
                    <span className="bs-candidate-info">
                      <strong>{candidate.fullName}</strong>
                      <span>
                        {candidate.email}
                        {inOtherBranch ? " · Đang thuộc chi nhánh khác" : " · Chưa gán chi nhánh"}
                      </span>
                    </span>
                    <span className="bs-badge bs-badge-active">
                      {accountStatusLabel(candidate.accountStatus)}
                    </span>
                  </button>
                </li>
              );
            })}
          </ul>
        )}

        {needsTransfer && selected && (
          <div className="bs-warning-box">
            <div style={{ display: "flex", gap: "8px", alignItems: "flex-start" }}>
              <AlertTriangle size={17} aria-hidden="true" style={{ marginTop: "2px", flex: "none" }} />
              <span>
                Tài khoản <strong>{selected.fullName}</strong> hiện đang được phân công tại một chi nhánh khác.
              </span>
            </div>
            <label className="branch-check">
              <input
                type="checkbox"
                checked={confirmTransfer}
                disabled={busy}
                onChange={(event) => setConfirmTransfer(event.target.checked)}
              />
              <span>Xác nhận chuyển phân công sang chi nhánh {branchName}</span>
            </label>
          </div>
        )}
      </div>

      <footer className="branch-dialog-footer">
        <button type="button" className="button" disabled={busy} onClick={onClose}>
          Hủy
        </button>
        <button
          type="button"
          className="button primary"
          disabled={busy || !selected || (needsTransfer && !confirmTransfer)}
          onClick={() => {
            if (!selected || busy) return;
            void onConfirm(selected.userId, targetRole, needsTransfer && confirmTransfer);
          }}
        >
          <BusyLabel busy={busy}>Phân công vào chi nhánh</BusyLabel>
        </button>
      </footer>
    </BranchDialog>
  );
}
