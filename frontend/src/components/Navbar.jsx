import { Leaf, LogOut } from 'lucide-react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

const ROLE_LINKS = {
  DONOR: [{ to: '/donor', label: 'Donor Dashboard' }],
  NGO: [{ to: '/ngo', label: 'NGO & Biogas Hub' }],
  ADMIN: [{ to: '/admin', label: 'Admin Analytics' }],
};

export default function Navbar() {
  const { user, socketConnected, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  const links = ROLE_LINKS[user?.role] || [];

  const handleLogout = () => {
    logout();
    navigate('/login', { replace: true });
  };

  return (
    <header className="sticky top-0 z-20 border-b border-slate-200 bg-white/95 backdrop-blur">
      <div className="mx-auto flex max-w-6xl items-center justify-between px-4 py-3">
        <div className="flex items-center gap-6">
          <Link to={links[0]?.to || '/login'} className="flex items-center gap-2 font-bold text-emerald-700">
            <Leaf className="h-5 w-5" />
            <span>Smart Food System</span>
          </Link>
          <nav className="flex items-center gap-2 text-sm font-medium">
            {links.map((item) => {
              const active = location.pathname === item.to;
              return (
                <Link
                  key={item.to}
                  to={item.to}
                  className={`rounded-lg px-3 py-1.5 transition ${
                    active ? 'bg-emerald-50 text-emerald-700' : 'text-slate-600 hover:bg-slate-100'
                  }`}
                >
                  {item.label}
                </Link>
              );
            })}
          </nav>
        </div>

        <div className="flex items-center gap-3 text-sm">
          <span
            title={socketConnected ? 'Real-time Socket.IO connected' : 'Connecting to real-time updates...'}
            className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-0.5 text-xs font-medium ${
              socketConnected
                ? 'bg-emerald-50 text-emerald-700 ring-1 ring-emerald-200'
                : 'bg-amber-50 text-amber-700 ring-1 ring-amber-200'
            }`}
          >
            <span className={`h-2 w-2 rounded-full ${socketConnected ? 'bg-emerald-500' : 'bg-amber-500'}`} />
            {socketConnected ? 'Live' : 'Offline'}
          </span>
          <span className="hidden text-slate-600 sm:inline">{user?.name}</span>
          <span className="rounded-full bg-emerald-100 px-2.5 py-0.5 text-xs font-semibold text-emerald-800">
            {user?.role}
          </span>
          <button
            type="button"
            onClick={handleLogout}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100"
          >
            <LogOut className="h-3.5 w-3.5" />
            Logout
          </button>
        </div>
      </div>
    </header>
  );
}
