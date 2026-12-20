import { AlertTriangle, Award, Clock, PlusCircle, QrCode, ShieldCheck, X } from 'lucide-react';
import { QRCodeSVG } from 'qrcode.react';
import { useCallback, useEffect, useState } from 'react';
import axiosClient from '../api/axiosClient';
import Navbar from '../components/Navbar';
import { useAuth } from '../context/AuthContext';
import { formatCountdown, isClaimExpired, isWithinClaimCutoff, statusBadgeClass } from '../utils/formatters';

function defaultExpiryInput() {
  const dt = new Date(Date.now() + 4 * 60 * 60 * 1000);
  const pad = (n) => String(n).padStart(2, '0');
  return `${dt.getFullYear()}-${pad(dt.getMonth() + 1)}-${pad(dt.getDate())}T${pad(dt.getHours())}:${pad(dt.getMinutes())}`;
}

export default function DonorDashboard() {
  const { user, socket } = useAuth();
  const [donations, setDonations] = useState([]);
  const [trust, setTrust] = useState(null);
  const [selectedDonation, setSelectedDonation] = useState(null);
  const [claims, setClaims] = useState([]);
  const [claimsLoading, setClaimsLoading] = useState(false);
  const [nowMs, setNowMs] = useState(() => Date.now());

  const [foodType, setFoodType] = useState('');
  const [totalQuantity, setTotalQuantity] = useState('');
  const [unit, setUnit] = useState('SERVINGS');
  const [pickupLocation, setPickupLocation] = useState('');
  const [expiryTime, setExpiryTime] = useState(defaultExpiryInput);
  const [submitting, setSubmitting] = useState(false);
  const [feedback, setFeedback] = useState('');
  const [error, setError] = useState('');

  const loadData = useCallback(async () => {
    try {
      const [donationsRes, trustRes] = await Promise.all([
        axiosClient.get('/api/donations/my'),
        axiosClient.get(`/api/donors/${user.id}/trust`),
      ]);
      setDonations(donationsRes.data);
      setTrust(trustRes.data);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load donor dashboard');
    }
  }, [user.id]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  useEffect(() => {
    if (!socket) return;
    const handleUpdate = async (payload) => {
      await loadData();
      if (selectedDonation && (!payload?.donationId || payload.donationId === selectedDonation.id)) {
        try {
          const { data } = await axiosClient.get(`/api/donations/${selectedDonation.id}/requests`);
          setClaims(data);
        } catch {
          // Ignore if donation was deleted
        }
      }
    };
    const events = ['donations:changed', 'claims:changed', 'trust:changed', 'biogas:changed'];
    events.forEach((evt) => socket.on(evt, handleUpdate));
    return () => {
      events.forEach((evt) => socket.off(evt, handleUpdate));
    };
  }, [socket, loadData, selectedDonation]);

  useEffect(() => {
    const timer = setInterval(() => setNowMs(Date.now()), 1000);
    return () => clearInterval(timer);
  }, []);

  const loadClaimsForDonation = async (donation) => {
    setSelectedDonation(donation);
    setClaimsLoading(true);
    setError('');
    try {
      const { data } = await axiosClient.get(`/api/donations/${donation.id}/requests`);
      setClaims(data);
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load claims');
    } finally {
      setClaimsLoading(false);
    }
  };

  const handleCreateDonation = async (e) => {
    e.preventDefault();
    setSubmitting(true);
    setError('');
    setFeedback('');
    try {
      await axiosClient.post('/api/donations', {
        foodType,
        totalQuantity: Number(totalQuantity),
        unit,
        pickupLocation,
        expiryTime: expiryTime.length === 16 ? `${expiryTime}:00` : expiryTime,
      });
      setFoodType('');
      setTotalQuantity('');
      setPickupLocation('');
      setExpiryTime(defaultExpiryInput());
      setFeedback('Surplus donation listed and visible to NGOs.');
      await loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Could not create donation');
    } finally {
      setSubmitting(false);
    }
  };

  const handleCancelClaim = async (donationId, requestId) => {
    setError('');
    try {
      await axiosClient.put(`/api/donations/${donationId}/status`, {
        requestId,
        requestStatus: 'CANCELLED',
      });
      setFeedback('Claim cancelled and remaining quantity restored.');
      await loadData();
      if (selectedDonation) {
        await loadClaimsForDonation(selectedDonation);
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Could not cancel claim');
    }
  };

  const handleDisposeBiogas = async (donationId) => {
    setError('');
    try {
      await axiosClient.put(`/api/donations/${donationId}/biogas-dispose`);
      setFeedback('Donation marked disposed to biogas.');
      await loadData();
    } catch (err) {
      setError(err.response?.data?.message || 'Could not mark disposed');
    }
  };

  return (
    <div className="min-h-screen bg-slate-50">
      <Navbar />

      <main className="mx-auto max-w-6xl space-y-6 px-4 py-7">
        {/* Trust Score Header */}
        <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs">
          <div className="space-y-1">
            <div className="flex items-center gap-2 text-emerald-700">
              <ShieldCheck className="h-5 w-5" />
              <span className="text-xs font-semibold uppercase tracking-wider">Donor Reputation</span>
            </div>
            <h1 className="text-2xl font-bold text-slate-900">{user?.name}</h1>
            <div className="flex flex-wrap items-center gap-3 pt-1 text-sm text-slate-600">
              <span className="inline-flex items-center gap-1 rounded-full bg-emerald-50 px-3 py-1 font-semibold text-emerald-800 ring-1 ring-emerald-200">
                <Award className="h-4 w-4" />
                {trust?.badge || 'NEW_DONOR'}
              </span>
              <span>
                Trust Score: <strong className="text-slate-900">{(trust?.trustScore ?? 5.0).toFixed(2)} / 5.0</strong>
              </span>
              <span>Completed: <strong className="text-slate-900">{trust?.completedDonations ?? 0}</strong></span>
              <span>Cancelled: <strong className="text-slate-900">{trust?.cancelledDonations ?? 0}</strong></span>
            </div>
          </div>
        </section>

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

        <div className="grid gap-6 lg:grid-cols-5">
          {/* Create Donation Form */}
          <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs lg:col-span-2">
            <h2 className="flex items-center gap-2 text-lg font-semibold text-slate-900">
              <PlusCircle className="h-5 w-5 text-emerald-600" />
              Post Surplus Food
            </h2>
            <form onSubmit={handleCreateDonation} className="mt-4 space-y-3.5">
              <div>
                <label htmlFor="foodType" className="block text-sm font-medium text-slate-700">Food Type</label>
                <input
                  id="foodType"
                  type="text"
                  required
                  placeholder="e.g., Cooked Rice & Dal"
                  value={foodType}
                  onChange={(e) => setFoodType(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-emerald-600 focus:outline-none"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label htmlFor="totalQuantity" className="block text-sm font-medium text-slate-700">Quantity</label>
                  <input
                    id="totalQuantity"
                    type="number"
                    min="1"
                    step="any"
                    required
                    value={totalQuantity}
                    onChange={(e) => setTotalQuantity(e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-emerald-600 focus:outline-none"
                  />
                </div>
                <div>
                  <label htmlFor="unit" className="block text-sm font-medium text-slate-700">Unit</label>
                  <select
                    id="unit"
                    value={unit}
                    onChange={(e) => setUnit(e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:border-emerald-600 focus:outline-none"
                  >
                    <option value="SERVINGS">SERVINGS</option>
                    <option value="KG">KG</option>
                    <option value="MEALS">MEALS</option>
                  </select>
                </div>
              </div>

              <div>
                <label htmlFor="pickupLocation" className="block text-sm font-medium text-slate-700">Pickup Location</label>
                <input
                  id="pickupLocation"
                  type="text"
                  required
                  placeholder="e.g., 14 Green Ave, Kitchen Gate B"
                  value={pickupLocation}
                  onChange={(e) => setPickupLocation(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-emerald-600 focus:outline-none"
                />
              </div>

              <div>
                <label htmlFor="expiryTime" className="block text-sm font-medium text-slate-700">Best Before / Expiry</label>
                <input
                  id="expiryTime"
                  type="datetime-local"
                  required
                  value={expiryTime}
                  onChange={(e) => setExpiryTime(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-emerald-600 focus:outline-none"
                />
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="w-full rounded-lg bg-emerald-600 py-2.5 text-sm font-semibold text-white hover:bg-emerald-700 disabled:opacity-50"
              >
                {submitting ? 'Publishing...' : 'Publish Donation'}
              </button>
            </form>
          </section>

          {/* Donor's Listed Donations */}
          <section className="rounded-2xl border border-slate-200 bg-white p-6 shadow-xs lg:col-span-3">
            <h2 className="text-lg font-semibold text-slate-900">Your Donations</h2>
            <div className="mt-4 space-y-3">
              {donations.length === 0 ? (
                <p className="rounded-xl border border-dashed border-slate-200 p-6 text-center text-sm text-slate-500">
                  No surplus food posted yet.
                </p>
              ) : (
                donations.map((d) => {
                  const cutoffLocked =
                    (d.status === 'AVAILABLE' || d.status === 'PARTIALLY_CLAIMED' || d.status === 'LOCKED_FOR_BIOGAS') &&
                    (d.claimLocked || d.status === 'LOCKED_FOR_BIOGAS' || isWithinClaimCutoff(d.expiryTime, nowMs));
                  return (
                    <div
                      key={d.id}
                      className="flex flex-col justify-between gap-3 rounded-xl border border-slate-200 p-4 sm:flex-row sm:items-center"
                    >
                      <div className="space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-semibold text-slate-900">{d.foodType}</span>
                          <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${statusBadgeClass(d.status)}`}>
                            {d.status}
                          </span>
                          {cutoffLocked && (
                            <span className="inline-flex items-center gap-1 rounded-full bg-orange-50 px-2.5 py-0.5 text-xs font-semibold text-orange-800 ring-1 ring-orange-200">
                              <AlertTriangle className="h-3.5 w-3.5 text-orange-600" />
                              New claims locked (&lt; 1h to expiry — pending biogas)
                            </span>
                          )}
                        </div>
                        <p className="text-sm text-slate-600">
                          Remaining: <strong className="text-slate-900">{d.remainingQuantity}</strong> / {d.totalQuantity} {d.unit}
                          {' • '}
                          {d.pickupLocation}
                        </p>
                        <p className="text-xs text-slate-500">
                          Expires: {new Date(d.expiryTime).toLocaleString()}
                        </p>
                      </div>

                      <div className="flex flex-wrap gap-2">
                        <button
                          type="button"
                          onClick={() => loadClaimsForDonation(d)}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-100"
                        >
                          <QrCode className="h-3.5 w-3.5" />
                          Claims &amp; OTP/QR
                        </button>
                        {(d.status === 'EXPIRED_FOR_BIOGAS' || d.status === 'BIOGAS_ASSIGNED') && (
                          <button
                            type="button"
                            onClick={() => handleDisposeBiogas(d.id)}
                            className="rounded-lg bg-teal-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-teal-700"
                          >
                            Dispose to Biogas
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })
              )}
            </div>
          </section>
        </div>

        {/* OTP & QR Modal for Active Claims */}
        {selectedDonation && (
          <div className="fixed inset-0 z-30 flex items-center justify-center bg-slate-900/50 p-4" role="dialog" aria-modal="true">
            <div className="max-h-[85vh] w-full max-w-xl overflow-y-auto rounded-2xl bg-white p-6 shadow-xl">
              <div className="flex items-center justify-between border-b border-slate-200 pb-3">
                <div>
                  <h3 className="text-lg font-bold text-slate-900">
                    Active Claims — {selectedDonation.foodType}
                  </h3>
                  <p className="text-xs text-slate-500">
                    Share the 4-digit OTP or QR code within the 10-minute pickup window
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setSelectedDonation(null)}
                  className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100"
                  aria-label="Close claims modal"
                >
                  <X className="h-5 w-5" />
                </button>
              </div>

              <div className="mt-4 space-y-4">
                {claimsLoading ? (
                  <p className="text-sm text-slate-500">Loading claims...</p>
                ) : claims.length === 0 ? (
                  <p className="rounded-xl border border-dashed border-slate-200 p-5 text-center text-sm text-slate-500">
                    No NGO has claimed this donation yet.
                  </p>
                ) : (
                  claims.map((claim) => {
                    const expired = claim.status === 'ACCEPTED' && isClaimExpired(claim, nowMs);
                    return (
                      <div key={claim.id} className="flex flex-col items-center justify-between gap-4 rounded-xl border border-slate-200 p-4 sm:flex-row">
                        <div className="space-y-1.5">
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="font-semibold text-slate-900">{claim.ngoName}</span>
                            <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${statusBadgeClass(expired ? 'EXPIRED' : claim.status)}`}>
                              {expired ? 'EXPIRED' : claim.status}
                            </span>
                          </div>
                          <p className="text-sm text-slate-600">
                            Claimed: <strong>{claim.requestedQuantity}</strong> {claim.unit}
                          </p>
                          {claim.status === 'ACCEPTED' && claim.claimExpiresAt && (
                            <div className="inline-flex items-center gap-1.5 rounded-md bg-amber-50 px-2 py-0.5 font-mono text-xs font-semibold tabular-nums text-amber-800">
                              <Clock className="h-3.5 w-3.5" />
                              OTP Window: {formatCountdown(claim.claimExpiresAt, nowMs)}
                            </div>
                          )}
                          {claim.pickupOtp && claim.status === 'ACCEPTED' && !expired && (
                            <div className="pt-1">
                              <span className="text-xs uppercase tracking-wide text-slate-500">Pickup OTP</span>
                              <div className="mt-0.5 inline-block rounded-lg bg-slate-900 px-3 py-1 font-mono text-lg font-bold tracking-widest text-white">
                                {claim.pickupOtp}
                              </div>
                            </div>
                          )}
                          {claim.status === 'ACCEPTED' && !expired && (
                            <button
                              type="button"
                              onClick={() => handleCancelClaim(selectedDonation.id, claim.id)}
                              className="mt-2 block text-xs font-semibold text-rose-600 hover:underline"
                            >
                              Cancel Claim (Restore Qty)
                            </button>
                          )}
                        </div>

                        {claim.qrPayload && claim.status === 'ACCEPTED' && !expired && (
                          <div className="rounded-xl border border-slate-200 bg-white p-2.5">
                            <QRCodeSVG value={claim.qrPayload} size={116} />
                          </div>
                        )}
                      </div>
                    );
                  })
                )}
              </div>
            </div>
          </div>
        )}
      </main>
    </div>
  );
}
