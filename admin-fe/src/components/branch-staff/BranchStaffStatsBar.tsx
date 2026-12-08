import { Monitor, Shield, UserCheck, Users } from "lucide-react";
import type { BranchStaffStats } from "../../types/branchStaff";

interface Props {
  stats: BranchStaffStats;
}

export default function BranchStaffStatsBar({ stats }: Props) {
  const managerNote = stats.managerCount === 0
    ? "Chưa gán quản lý"
    : stats.managerCount === 1
      ? stats.managers[0]?.fullName || "Đã có quản lý"
      : `${stats.managerCount} quản lý đang phụ trách`;

  const cards = [
    {
      key: "staff-total",
      label: "NHÂN VIÊN POS",
      value: stats.staffTotal,
      note: `${stats.staffActive} đang hoạt động`,
      icon: Users,
      tone: "bs-tone-orange",
    },
    {
      key: "staff-active",
      label: "ĐANG HOẠT ĐỘNG",
      value: stats.staffActive,
      note: "Tài khoản Staff",
      icon: UserCheck,
      tone: "bs-tone-green",
    },
    {
      key: "kds-total",
      label: "MÀN HÌNH KDS",
      value: stats.kdsTotal,
      note: `${stats.kdsActive} đang hoạt động`,
      icon: Monitor,
      tone: "bs-tone-violet",
    },
    {
      key: "manager-count",
      label: "QUẢN LÝ CHI NHÁNH",
      value: stats.managerCount,
      note: managerNote,
      icon: Shield,
      tone: "bs-tone-gray",
    },
  ];

  return (
    <div className="bs-stats-grid" aria-label="Thống kê nhân sự chi nhánh">
      {cards.map(({ key, label, value, note, icon: Icon, tone }) => (
        <section className="surface bs-stat-card" key={key}>
          <h3 className="bs-stat-label">{label}</h3>
          <span className={`bs-stat-icon ${tone}`} aria-hidden="true">
            <Icon size={20} />
          </span>
          <strong className="bs-stat-value">{value}</strong>
          <small className="bs-stat-note">{note}</small>
        </section>
      ))}
    </div>
  );
}
