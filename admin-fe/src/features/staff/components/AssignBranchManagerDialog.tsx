import { AlertTriangle, Search, X } from "lucide-react";
import { useEffect, useState } from "react";
import {
  accountStatusLabel,
  BranchStaffApiError,
  branchStaffErrorMessage,
  branchStaffService,
  memberInitials,
} from "../api/branchStaffService";
import type { BranchStaffMember } from "../types";
import BranchDialog, { BusyLabel } from "../../branches/components/BranchDialog";

interface Props {
  token: string;
  branchId: string;
  branchName: string;
  mode: "assign" | "change";
  currentManager?: BranchStaffMember;
  busy: boolean;
  submitError: unknown;
  onExpired: () => void;
  onClose: () => void;
  onConfirm: (managerId: string, replaceOldManagerId?: string) => Promise<void>;
}

export default function AssignBranchManagerDialog({
  token,
  branchId,
  branchName,
  mode,
  currentManager,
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
  const [removePrevious, setRemovePrevious] = useState(false);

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
        role: "MANAGER",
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
  }, [token, branchId, debouncedSearch, attempt, onExpired]);

  const title = mode === "change" ? "Đổi quản lý chi nhánh" : "Gán quản lý chi nhánh";
  const selected = candidates?.find((item) => item.userId === selectedId);

  return (
    <BranchDialog title={title} busy={busy} onClose={onClose} className="bs-dialog-mobile">
      <div className="branch-dialog-body bs-form-grid">
        <p className="bs-muted">
          Chọn một tài khoản Quản lý đang hoạt động trong cùng nhà hàng để gán thêm vào{" "}
          <strong>{branchName}</strong> (không xóa các quản lý hiện có).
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
            aria-label="Tìm ứng viên quản lý"
            placeholder="Tìm quản lý theo tên hoặc email..."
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
          <div className="bs-form-grid" role="status" aria-label="Đang tải danh sách ứng viên quản lý">
            <div className="branch-skeleton bs-skel-row" aria-hidden="true" />
            <div className="branch-skeleton bs-skel-row" aria-hidden="true" />
          </div>
        ) : candidates.length === 0 ? (
          <div className="bs-empty">
            <p>
              {debouncedSearch
                ? "Không tìm thấy quản lý phù hợp."
                : "Không có tài khoản quản lý khả dụng chưa gán cho chi nhánh này."}
            </p>
          </div>
        ) : (
          <ul className="bs-candidate-list" role="listbox" aria-label="Danh sách quản lý khả dụng">
            {candidates.map((candidate) => {
              const isSelected = candidate.userId === selectedId;
              return (
                <li key={candidate.userId}>
                  <button
                    type="button"
                    role="option"
                    aria-selected={isSelected}
                    className={`bs-candidate-btn${isSelected ? " bs-candidate-selected" : ""}`}
                    disabled={busy}
                    onClick={() => setSelectedId(candidate.userId)}
                  >
                    <span className="bs-avatar bs-tone-amber">
                      {memberInitials(candidate.fullName)}
                      {candidate.avatar && (
                        <img
                          src={candidate.avatar}
                          alt=""
                          referrerPolicy="no-referrer"
                          onError={(event) => { event.currentTarget.hidden = true; }}
                        />
                      )}
                    </span>
                    <span className="bs-candidate-info">
                      <strong>{candidate.fullName}</strong>
                      <span>{candidate.email}</span>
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

        {mode === "change" && currentManager && (
          <div className="bs-warning-box">
            <div style={{ display: "flex", gap: "8px", alignItems: "flex-start" }}>
              <AlertTriangle size={17} aria-hidden="true" style={{ marginTop: "2px", flex: "none" }} />
              <span>
                Chi nhánh hiện đang có quản lý <strong>{currentManager.fullName}</strong>. API gán quản lý hỗ trợ nhiều quản lý cùng lúc và không tự động xóa quản lý cũ.
              </span>
            </div>
            <label className="branch-check">
              <input
                type="checkbox"
                checked={removePrevious}
                disabled={busy}
                onChange={(event) => setRemovePrevious(event.target.checked)}
              />
              <span>
                Đồng thời gỡ phân công của <strong>{currentManager.fullName}</strong> sau khi gán quản lý mới thành công
              </span>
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
          disabled={busy || !selected}
          onClick={() => {
            if (!selected || busy) return;
            void onConfirm(
              selected.userId,
              mode === "change" && removePrevious && currentManager ? currentManager.userId : undefined,
            );
          }}
        >
          <BusyLabel busy={busy}>
            {mode === "change" ? "Xác nhận đổi manager" : "Gán manager"}
          </BusyLabel>
        </button>
      </footer>
    </BranchDialog>
  );
}
