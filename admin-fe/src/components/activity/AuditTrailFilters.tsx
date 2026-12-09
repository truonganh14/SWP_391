import { RotateCcw, Search, X } from "lucide-react";
import {
  AUDIT_TIME_PRESETS,
  getCategoryMeta,
  getRoleMeta,
} from "../../services/activityService";
import type { AuditTimePreset } from "../../types/activity";

interface Props {
  searchInput: string;
  category: string;
  role: string;
  timePreset: AuditTimePreset;
  customFrom: string;
  customTo: string;
  dateError?: string;
  supportedCategories: string[];
  supportedRoles: string[];
  totalUnfiltered: number;
  filteredTotal: number;
  hasActiveFilters: boolean;
  disabled?: boolean;
  onSearchChange: (value: string) => void;
  onCategoryChange: (value: string) => void;
  onRoleChange: (value: string) => void;
  onTimePresetChange: (preset: AuditTimePreset) => void;
  onCustomFromChange: (value: string) => void;
  onCustomToChange: (value: string) => void;
  onResetFilters: () => void;
}

const DEFAULT_ROLE_OPTIONS = ["OWNER", "MANAGER", "STAFF"] as const;

export default function AuditTrailFilters({
  searchInput,
  category,
  role,
  timePreset,
  customFrom,
  customTo,
  dateError,
  supportedCategories,
  supportedRoles,
  totalUnfiltered,
  filteredTotal,
  hasActiveFilters,
  disabled = false,
  onSearchChange,
  onCategoryChange,
  onRoleChange,
  onTimePresetChange,
  onCustomFromChange,
  onCustomToChange,
  onResetFilters,
}: Props) {
  const roleOptions = supportedRoles.length > 0 ? supportedRoles : [...DEFAULT_ROLE_OPTIONS];

  return (
    <section className="act-filter-card" aria-label="Tìm kiếm và lọc lịch sử hoạt động">
      <div className="act-filter-row">
        <div className="act-field">
          <label htmlFor="act-search">Tìm kiếm</label>
          <div className="act-search-wrap">
            <Search size={15} className="act-search-icon" aria-hidden="true" />
            <input
              id="act-search"
              type="search"
              className="act-input act-search-input"
              placeholder="Tìm theo hành động, tài khoản..."
              value={searchInput}
              disabled={disabled}
              onChange={(event) => onSearchChange(event.target.value)}
            />
            {searchInput && !disabled && (
              <button
                type="button"
                className="act-search-clear"
                aria-label="Xóa từ khóa tìm kiếm"
                onClick={() => onSearchChange("")}
              >
                <X size={14} aria-hidden="true" />
              </button>
            )}
          </div>
        </div>

        <div className="act-field">
          <label htmlFor="act-category">Danh mục</label>
          <select
            id="act-category"
            className="act-select"
            value={category}
            disabled={disabled}
            onChange={(event) => onCategoryChange(event.target.value)}
          >
            <option value="ALL">Tất cả danh mục</option>
            {supportedCategories.map((cat) => {
              const meta = getCategoryMeta(cat);
              return (
                <option key={cat} value={cat}>
                  {meta.label}
                </option>
              );
            })}
          </select>
        </div>

        <div className="act-field">
          <label htmlFor="act-role">Vai trò</label>
          <select
            id="act-role"
            className="act-select"
            value={role}
            disabled={disabled}
            onChange={(event) => onRoleChange(event.target.value)}
          >
            <option value="ALL">Tất cả vai trò</option>
            {roleOptions.map((item) => {
              const meta = getRoleMeta(item);
              return (
                <option key={item} value={item}>
                  {meta.label}
                </option>
              );
            })}
          </select>
        </div>

        <div className="act-field">
          <label htmlFor="act-time">Thời gian</label>
          <select
            id="act-time"
            className="act-select"
            value={timePreset}
            disabled={disabled}
            onChange={(event) => onTimePresetChange(event.target.value as AuditTimePreset)}
          >
            {AUDIT_TIME_PRESETS.map((preset) => (
              <option key={preset.value} value={preset.value}>
                {preset.label}
              </option>
            ))}
          </select>
        </div>
      </div>

      {timePreset === "custom" && (
        <div className="act-custom-dates">
          <div className="act-field act-date-field">
            <label htmlFor="act-date-from">Từ ngày</label>
            <input
              id="act-date-from"
              type="date"
              className="act-input"
              value={customFrom}
              disabled={disabled}
              onChange={(event) => onCustomFromChange(event.target.value)}
            />
          </div>
          <div className="act-field act-date-field">
            <label htmlFor="act-date-to">Đến ngày</label>
            <input
              id="act-date-to"
              type="date"
              className="act-input"
              value={customTo}
              disabled={disabled}
              onChange={(event) => onCustomToChange(event.target.value)}
            />
          </div>
          {dateError && (
            <p className="act-date-error" role="alert">
              {dateError}
            </p>
          )}
        </div>
      )}

      <div className="act-filter-footer">
        <div className="act-counts" aria-live="polite">
          <span>
            Tổng bản ghi: <strong>{totalUnfiltered}</strong>
          </span>
          <span>
            Sau bộ lọc: <strong>{filteredTotal}</strong>
          </span>
        </div>

        {hasActiveFilters && (
          <div className="act-filter-actions">
            <button
              type="button"
              className="button button-small"
              disabled={disabled}
              onClick={onResetFilters}
            >
              <RotateCcw size={14} aria-hidden="true" /> Xóa bộ lọc
            </button>
          </div>
        )}
      </div>
    </section>
  );
}
