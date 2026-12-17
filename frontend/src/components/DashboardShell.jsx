import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import axiosClient from '../api/axiosClient';
import { useAuth } from '../context/AuthContext';

export default function DashboardShell({ title, subtitle, endpoint }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [roleStatus, setRoleStatus] = useState(null);
  const [stats, setStats] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;

    async function load() {
      try {
        const [roleRes, statsRes] = await Promise.all([
          axiosClient.get(endpoint),
          axiosClient.get('/api/donations/statistics'),
        ]);
        if (active) {
          setRoleStatus(roleRes.data);
          setStats(statsRes.data);
        }
      } catch (err) {
        if (active) {
          setError(err.response?.data?.message || 'Failed to load dashboard data');
        }
      }
    }

    load();
    return () => {
      active = false;
    };
  }, [endpoint]);

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  return (
    <div className="min-h-screen bg-slate-50">
      <header className="border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-5xl items-center justify-between px-4 py-3">
          <div className="flex items-center gap-4">
            <span className="font-semibold text-emerald-700">Smart Food System</span>
            <nav className="flex gap-3 text-sm text-slate-600">
              <Link className="hover:text-emerald-700" to="/donor">Donor</Link>
              <Link className="hover:text-emerald-700" to="/ngo">NGO</Link>
              <Link className="hover:text-emerald-700" to="/admin">Admin</Link>
            </nav>
          </div>
          <div className="flex items-center gap-3 text-sm">
            <span className="rounded-full bg-emerald-50 px-2.5 py-0.5 font-medium text-emerald-700">
              {user?.name} ({user?.role})
            </span>
            <button
              type="button"
              onClick={handleLogout}
              className="rounded-md border border-slate-300 px-3 py-1 text-slate-700 hover:bg-slate-100"
            >
              Logout
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-5xl space-y-6 px-4 py-8">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">{title}</h1>
          <p className="text-sm text-slate-600">{subtitle}</p>
        </div>

        {error && (
          <div className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
            {error}
          </div>
        )}

        <div className="grid gap-4 md:grid-cols-2">
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-500">
              Protected Endpoint ({endpoint})
            </h2>
            <pre className="mt-3 overflow-x-auto rounded-lg bg-slate-900 p-3 text-xs text-slate-100">
              {roleStatus ? JSON.stringify(roleStatus, null, 2) : 'Loading...'}
            </pre>
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-500">
              Donation Statistics (/api/donations/statistics)
            </h2>
            <pre className="mt-3 overflow-x-auto rounded-lg bg-slate-900 p-3 text-xs text-slate-100">
              {stats ? JSON.stringify(stats, null, 2) : 'Loading...'}
            </pre>
          </section>
        </div>
      </main>
    </div>
  );
}
