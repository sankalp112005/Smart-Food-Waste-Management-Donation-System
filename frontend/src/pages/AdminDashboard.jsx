import { BarChart3, Building2, Leaf, Package, Recycle, Trash2, Users, Utensils } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import axiosClient from '../api/axiosClient';
import Navbar from '../components/Navbar';
import { useAuth } from '../context/AuthContext';
import { statusBadgeClass } from '../utils/formatters';

export default function AdminDashboard() {
  const { socket } = useAuth();
  const [overview, setOverview] = useState(null);
  const [donors, setDonors] = useState([]);
  const [ngos, setNgos] = useState([]);
  const [donations, setDonations] = useState([]);
  const [view, setView] = useState('donors');
  const [feedback, setFeedback] = useState('');
  const [error, setError] = useState('');

  const loadAll = useCallback(async () => {
    try {
      const [overviewRes, donorsRes, ngosRes, donationsRes] = await Promise.all([
        axiosClient.get('/api/admin/overview'),
        axiosClient.get('/api/admin/donors'),
        axiosClient.get('/api/admin/ngos'),
        axiosClient.get('/api/admin/donations'),
      ]);
      setOverview(overviewRes.data);
      setDonors(donorsRes.data);
      setNgos(ngosRes.data);
      setDonations(donationsRes.data);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load admin data');
    }
  }, []);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  useEffect(() => {
    if (!socket) return;
    const handleUpdate = () => {
      loadAll();
    };
    const events = ['donations:changed', 'claims:changed', 'trust:changed', 'biogas:changed', 'stats:changed', 'admin:changed'];
    events.forEach((evt) => socket.on(evt, handleUpdate));
    return () => {
      events.forEach((evt) => socket.off(evt, handleUpdate));
    };
  }, [socket, loadAll]);

  const handleDelete = async (type, id, label) => {
    setError('');
    setFeedback('');
    try {
      await axiosClient.delete(`/api/admin/${type}/${id}`);
      setFeedback(`Removed ${label}.`);
      await loadAll();
    } catch (err) {
      setError(err.response?.data?.message || `Failed to remove ${label}`);
    }
  };

  const stats = overview?.statistics;
  const estMealsSaved = Math.round(stats?.totalCollected ?? 0);
  const estCo2Saved = (
    (stats?.totalCollected ?? 0) * 2.5 +
    (stats?.totalBiogasDiverted ?? 0) * 1.8
  ).toFixed(1);

  const statCards = [
    { label: 'Total Donations', value: stats?.totalDonations ?? 0, icon: Package },
    { label: 'Servings Listed', value: stats?.totalServingsListed ?? 0, icon: BarChart3 },
    { label: 'Total Claimed', value: stats?.totalClaimed ?? 0, icon: Utensils },
    { label: 'Collected (Verified)', value: stats?.totalCollected ?? 0, icon: Utensils },
    { label: 'Biogas Diverted', value: stats?.totalBiogasDiverted ?? 0, icon: Recycle },
    { label: 'Est. Meals / CO2 Saved', value: `${estMealsSaved} / ${estCo2Saved} kg`, icon: Leaf },
  ];

  const tabs = [
    { id: 'donors', label: `Donors (${donors.length})`, icon: Users },
    { id: 'ngos', label: `NGOs (${ngos.length})`, icon: Building2 },
    { id: 'donations', label: `Donations (${donations.length})`, icon: Package },
    { id: 'requests', label: `Requests (${overview?.requests?.length ?? 0})`, icon: Utensils },
    { id: 'biogas', label: `Biogas (${overview?.biogasDisposals?.length ?? 0})`, icon: Recycle },
  ];

  return (
    <div className="min-h-screen bg-slate-50">
      <Navbar />

      <main className="mx-auto max-w-6xl space-y-6 px-4 py-7">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Admin Impact &amp; Oversight</h1>
          <p className="text-sm text-slate-600">
            Single-admin platform console: live impact metrics and management of Donors, NGOs, and Donations
          </p>
        </div>

        {feedback && (
          <div className="rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
            {feedback}
          </div>
        )}
        {error && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
            {error}
          </div>
        )}

        {/* Impact & Statistics Cards */}
        <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {statCards.map(({ label, value, icon: Icon }) => (
            <div key={label} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
              <div className="flex items-center justify-between">
                <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">{label}</span>
                <Icon className="h-4 w-4 text-emerald-600" />
              </div>
              <div className="mt-2 text-2xl font-bold text-slate-900">{value}</div>
            </div>
          ))}
        </section>

        {/* Admin Management Tabs */}
        <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 pb-4">
            <h2 className="text-lg font-semibold text-slate-900">Platform Management</h2>
            <div className="flex flex-wrap gap-1 rounded-xl bg-slate-100 p-1 text-sm font-medium">
              {tabs.map(({ id, label, icon: Icon }) => (
                <button
                  key={id}
                  type="button"
                  onClick={() => setView(id)}
                  className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1 transition ${
                    view === id ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600'
                  }`}
                >
                  <Icon className="h-3.5 w-3.5" />
                  {label}
                </button>
              ))}
            </div>
          </div>

          <div className="mt-4 overflow-x-auto">
            {view === 'donors' && (
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="py-2 pr-4">Donor</th>
                    <th className="py-2 pr-4">Email</th>
                    <th className="py-2 pr-4">Badge / Trust</th>
                    <th className="py-2 pr-4">Donations</th>
                    <th className="py-2 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {donors.map((d) => (
                    <tr key={d.userId}>
                      <td className="py-2.5 pr-4 font-medium text-slate-900">{d.organizationName}</td>
                      <td className="py-2.5 pr-4 text-slate-600">{d.email}</td>
                      <td className="py-2.5 pr-4 text-slate-700">
                        {d.badge} ({(d.trustScore ?? 5.0).toFixed(2)})
                      </td>
                      <td className="py-2.5 pr-4 text-slate-600">{d.donationCount}</td>
                      <td className="py-2.5 text-right">
                        <button
                          type="button"
                          onClick={() => handleDelete('donors', d.userId, `donor ${d.email}`)}
                          className="inline-flex items-center gap-1 rounded-lg border border-rose-200 px-2.5 py-1 text-xs font-semibold text-rose-700 hover:bg-rose-50"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                          Delete
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}

            {view === 'ngos' && (
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="py-2 pr-4">NGO</th>
                    <th className="py-2 pr-4">Email</th>
                    <th className="py-2 pr-4">Reg No / Area</th>
                    <th className="py-2 pr-4">Claims</th>
                    <th className="py-2 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {ngos.map((n) => (
                    <tr key={n.userId}>
                      <td className="py-2.5 pr-4 font-medium text-slate-900">{n.organizationName}</td>
                      <td className="py-2.5 pr-4 text-slate-600">{n.email}</td>
                      <td className="py-2.5 pr-4 text-slate-700">{n.registrationNo} • {n.serviceArea}</td>
                      <td className="py-2.5 pr-4 text-slate-600">{n.requestCount}</td>
                      <td className="py-2.5 text-right">
                        <button
                          type="button"
                          onClick={() => handleDelete('ngos', n.userId, `NGO ${n.email}`)}
                          className="inline-flex items-center gap-1 rounded-lg border border-rose-200 px-2.5 py-1 text-xs font-semibold text-rose-700 hover:bg-rose-50"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                          Delete
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}

            {view === 'donations' && (
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="py-2 pr-4">Food</th>
                    <th className="py-2 pr-4">Donor</th>
                    <th className="py-2 pr-4">Remaining / Total</th>
                    <th className="py-2 pr-4">Status</th>
                    <th className="py-2 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {donations.map((d) => (
                    <tr key={d.id}>
                      <td className="py-2.5 pr-4 font-medium text-slate-900">{d.foodType}</td>
                      <td className="py-2.5 pr-4 text-slate-600">{d.donorName}</td>
                      <td className="py-2.5 pr-4 text-slate-700">{d.remainingQuantity} / {d.totalQuantity} {d.unit}</td>
                      <td className="py-2.5 pr-4">
                        <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${statusBadgeClass(d.status)}`}>
                          {d.status}
                        </span>
                      </td>
                      <td className="py-2.5 text-right">
                        <button
                          type="button"
                          onClick={() => handleDelete('donations', d.id, `donation #${d.id}`)}
                          className="inline-flex items-center gap-1 rounded-lg border border-rose-200 px-2.5 py-1 text-xs font-semibold text-rose-700 hover:bg-rose-50"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                          Delete
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}

            {view === 'requests' && (
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="py-2 pr-4">Req #</th>
                    <th className="py-2 pr-4">Food</th>
                    <th className="py-2 pr-4">NGO</th>
                    <th className="py-2 pr-4">Qty</th>
                    <th className="py-2 pr-4">OTP Verified</th>
                    <th className="py-2">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {(overview?.requests || []).map((r) => (
                    <tr key={r.id}>
                      <td className="py-2.5 pr-4 text-slate-600">#{r.id}</td>
                      <td className="py-2.5 pr-4 font-medium text-slate-900">{r.foodType}</td>
                      <td className="py-2.5 pr-4 text-slate-600">{r.ngoName}</td>
                      <td className="py-2.5 pr-4 text-slate-700">{r.requestedQuantity} {r.unit}</td>
                      <td className="py-2.5 pr-4 text-slate-600">{r.otpVerified ? 'Yes' : 'No'}</td>
                      <td className="py-2.5">
                        <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${statusBadgeClass(r.status)}`}>
                          {r.status}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}

            {view === 'biogas' && (
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="py-2 pr-4">Disposal #</th>
                    <th className="py-2 pr-4">Donation #</th>
                    <th className="py-2 pr-4">Partner</th>
                    <th className="py-2 pr-4">Diverted Qty</th>
                    <th className="py-2">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {(overview?.biogasDisposals || []).map((b) => (
                    <tr key={b.id}>
                      <td className="py-2.5 pr-4 text-slate-600">#{b.id}</td>
                      <td className="py-2.5 pr-4 text-slate-600">#{b.donationId}</td>
                      <td className="py-2.5 pr-4 font-medium text-slate-900">{b.partnerName}</td>
                      <td className="py-2.5 pr-4 text-slate-700">{b.divertedQuantity}</td>
                      <td className="py-2.5">
                        <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${statusBadgeClass(b.donationStatus)}`}>
                          {b.donationStatus}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </section>
      </main>
    </div>
  );
}
