import { ArrowLeft, ShieldAlert } from "lucide-react";
import { Link } from "react-router-dom";
import { canAccessAnalytics } from "./analytics";
import AnalyticsWorkspace from "./components/AnalyticsWorkspace";
import { useBranchDetail } from "@/features/branches/components/BranchDetailLayout";

export default function BranchAnalyticsPage() {
  const { branch, token, role, restaurant, dashboardPath, onExpired, onNotice } = useBranchDetail();
  const allowed = canAccessAnalytics(role, "branch");

  if (!allowed) {
    return (
      <section className="surface status-page" role="alert">
        <span className="tile-icon"><ShieldAlert size={23} /></span>
        <h2>Không có quyền truy cập</h2>
        <p>Tài khoản của bạn không có quyền xem báo cáo chi nhánh (manage_report).</p>
        <Link className="button" to={dashboardPath}><ArrowLeft size={16} /> Về Dashboard</Link>
      </section>
    );
  }

  return (
    <AnalyticsWorkspace
      scope="branch"
      token={token}
      canExport={allowed}
      restaurant={restaurant}
      fixedBranch={branch}
      onExpired={() => onExpired()}
      onNotice={onNotice}
    />
  );
}
