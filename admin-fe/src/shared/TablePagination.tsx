import { ChevronLeft, ChevronRight } from "lucide-react";
import "./TablePagination.css";

export interface TablePaginationState {
  page: number;
  limit: number;
  total: number;
  totalPages: number;
}

interface Props {
  pagination: TablePaginationState;
  itemLabel?: string;
  loading?: boolean;
  onPageChange: (page: number) => void;
  onLimitChange: (limit: number) => void;
}

const pageSizeOptions = [10, 20, 50] as const;

export default function TablePagination({
  pagination,
  itemLabel = "nhân viên",
  loading = false,
  onPageChange,
  onLimitChange,
}: Props) {
  const { page, limit, total } = pagination;
  const totalPages = Math.max(1, pagination.totalPages || Math.ceil(total / limit));
  const start = total === 0 ? 0 : (page - 1) * limit + 1;
  const end = Math.min(page * limit, total);

  return (
    <div className="bs-pagination" aria-label="Phân trang danh sách">
      <span>
        Hiển thị {start}–{end} / {total} {itemLabel}
      </span>

      <div className="bs-pagination-controls">
        <label className="bs-page-size">
          <span>Mỗi trang</span>
          <select
            aria-label="Số dòng mỗi trang"
            value={limit}
            disabled={loading}
            onChange={(event) => onLimitChange(Number(event.target.value))}
          >
            {pageSizeOptions.map((size) => (
              <option key={size} value={size}>{size}</option>
            ))}
          </select>
        </label>

        <button
          type="button"
          className="button button-small"
          disabled={loading || page <= 1}
          onClick={() => onPageChange(page - 1)}
        >
          <ChevronLeft size={15} aria-hidden="true" /> Trước
        </button>

        <span>Trang {page}/{totalPages}</span>

        <button
          type="button"
          className="button button-small"
          disabled={loading || page >= totalPages}
          onClick={() => onPageChange(page + 1)}
        >
          Sau <ChevronRight size={15} aria-hidden="true" />
        </button>
      </div>
    </div>
  );
}
