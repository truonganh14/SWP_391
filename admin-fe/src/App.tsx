import { ArrowLeft, Construction } from "lucide-react";
import { useState } from "react";
import { Link, Navigate, Route, Routes, useNavigate } from "react-router-dom";
import { signOut } from "./auth";
import type { AdminSession } from "./auth";
import AdminLayout from "./components/AdminLayout";
import { pages } from "./navigation";
import DashboardPage from "./pages/DashboardPage";
import LoginPage from "./pages/LoginPage";

function StatusPage({ title, message }: { title: string; message: string }) {
  return (
    <section className="surface status-page">
      <span className="tile-icon"><Construction size={23} /></span>
      <h1>{title}</h1>
      <p>{message}</p>
      <Link className="button" to="/dashboard"><ArrowLeft size={16} /> Về Dashboard</Link>
    </section>
  );
}

export default function App() {
  const [session, setSession] = useState<AdminSession>();
  const navigate = useNavigate();

  function logout() {
    if (!session) return;
    void signOut(session.accessToken).catch(() => {
      // The server endpoint has no token revocation. Local logout still completes.
    });
    setSession(undefined);
    navigate("/login", { replace: true });
  }

  return (
    <Routes>
      <Route path="/login" element={<LoginPage signedIn={Boolean(session)} onLogin={setSession} />} />
      <Route element={<AdminLayout profile={session?.profile} onLogout={logout} />}>
        <Route index element={<Navigate to="/dashboard" replace />} />
        <Route path="/dashboard" element={<DashboardPage name={session?.profile.name} />} />
        {pages.filter(({ path }) => path !== "/dashboard").map(({ path, label }) => (
          <Route key={path} path={path} element={
            <StatusPage title={label} message="Tính năng này sẽ được triển khai ở các nhiệm vụ tiếp theo." />
          } />
        ))}
        <Route path="*" element={<StatusPage title="Không tìm thấy trang" message="Đường dẫn này không có trong trang quản trị." />} />
      </Route>
    </Routes>
  );
}
