import { AlertTriangle, Clock, Flame, KeyRound, PackageCheck, Recycle, X } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import axiosClient from '../api/axiosClient';
import Navbar from '../components/Navbar';
import { formatCountdown, isClaimExpired, isUrgentExpiry, isWithinClaimCutoff, statusBadgeClass } from '../utils/formatters';
import { useAuth } from '../context/AuthContext';

export default function NgoDashboard() {
  const { socket } = useAuth();
  const [tab, setTab] = useState('available');
  const [available, setAvailable] = useState([]);
  const [myRequests, setMyRequests] = useState([]);
  const [biogasList, setBiogasList] = useState([]);
  const [claimInputs, setClaimInputs] = useState({});
  const [nowMs, setNowMs] = useState(() => Date.now());

  const [verifyTarget, setVerifyTarget] = useState(null);
  const [otpInput, setOtpInput] = useState('');
  const [feedback, setFeedback] = useState('');
  const [error, setError] = useState('');

  const loadAll = useCallback(async () => {
    try {
      const [availRes, reqRes, biogasRes] = await Promise.all([
        axiosClient.get('/api/donations/available'),
        axiosClient.get('/api/donations/requests/my'),
        axiosClient.get('/api/donations/expired-biogas'),
      ]);
      setAvailable(availRes.data);
      setMyRequests(reqRes.data);
      setBiogasList(biogasRes.data);
      setClaimInputs((prev) => {
        const next = { ...prev };
        availRes.data.forEach((d) => {
          if (next[d.id] === undefined) {
            next[d.id] = String(d.remainingQuantity);
          }
        });
        return next;
      });
    } catch (err) {
      setError(err.response?.data?.message || 'Failed to load NGO feed');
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
    const events = ['donations:changed', 'claims:changed', 'biogas:changed'];
    events.forEach((evt) => socket.on(evt, handleUpdate));
    return () => {
      events.forEach((evt) => socket.off(evt, handleUpdate));
    };
  }, [socket, loadAll]);

  useEffect(() => {
    const timer = setInterval(() => setNowMs(Date.now()), 1000);
    return () => clearInterval(timer);
  }, []);

  const handleClaim = async (donationId) => {
    setError('');
    setFeedback('');
    const qty = Number(claimInputs[donationId]);
    if (!qty || qty <= 0) {
      setError('Enter a valid quantity greater than 0.');
      return;
    }
    try {
      const { data } = await axiosClient.post(`/api/donations/${donationId}/request`, {
        requestedQuantity: qty,
      });
      setFeedback(
        `Claimed ${data.requestedQuantity} ${data.unit} for ${data.foodType}. Verify pickup OTP within 10 minutes.`
      );
      setClaimInputs((prev) => ({
        ...prev,
        [donationId]: data.donationRemainingQuantity > 0 ? String(data.donationRemainingQuantity) : '',
      }));
      await loadAll();
    } catch (err) {
      setError(err.response?.data?.message || 'Claim failed');
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    if (!verifyTarget || isClaimExpired(verifyTarget, nowMs)) return;
    setError('');
    setFeedback('');
    try {
      await axiosClient.post(`/api/donations/requests/${verifyTarget.id}/verify-pickup`, {
        otp: otpInput.trim(),
      });
      setFeedback(`Pickup #${verifyTarget.id} verified and marked COLLECTED.`);
      setVerifyTarget(null);
      setOtpInput('');
      await loadAll();
    } catch (err) {
      setError(err.response?.data?.message || 'OTP verification failed');
    }
  };

  const handleBiogasClaim = async (donationId) => {
    setError('');
    setFeedback('');
    try {
      const { data } = await axiosClient.post(`/api/donations/${donationId}/biogas-claim`);
      setFeedback(`Assigned ${data.divertedQuantity} units to biogas diversion.`);
      await loadAll();
    } catch (err) {
      setError(err.response?.data?.message || 'Biogas claim failed');
    }
  };

  const handleBiogasDispose = async (donationId) => {
    setError('');
    setFeedback('');
    try {
      const { data } = await axiosClient.put(`/api/donations/${donationId}/biogas-dispose`);
      setFeedback(`Marked ${data.divertedQuantity} units DISPOSED_TO_BIOGAS.`);
      await loadAll();
    } catch (err) {
      setError(err.response?.data?.message || 'Biogas disposal failed');
    }
  };

  const verifyTargetExpired = verifyTarget ? isClaimExpired(verifyTarget, nowMs) : false;

  return (
    <div className="min-h-screen bg-slate-50">
      <Navbar />

      <main className="mx-auto max-w-6xl space-y-6 px-4 py-7">
        <div className="flex flex-col justify-between gap-4 sm:flex-row sm:items-center">
          <div>
            <h1 className="text-2xl font-bold text-slate-900">NGO &amp; Biogas Operations</h1>
            <p className="text-sm text-slate-600">
              Claim available surplus food (10-minute pickup OTP window), verify pickups, or route expired food to biogas
            </p>
          </div>

          <div className="inline-flex rounded-xl bg-slate-200/70 p-1 text-sm font-medium">
            <button
              type="button"
              onClick={() => setTab('available')}
              className={`rounded-lg px-4 py-1.5 transition ${tab === 'available' ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600'}`}
            >
              Available Food ({available.length})
            </button>
            <button
              type="button"
              onClick={() => setTab('biogas')}
              className={`inline-flex items-center gap-1.5 rounded-lg px-4 py-1.5 transition ${
                tab === 'biogas' ? 'bg-white text-slate-900 shadow-xs' : 'text-slate-600'
              }`}
            >
              <Recycle className="h-4 w-4" />
              Biogas / Expired ({biogasList.length})
            </button>
          </div>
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

        {tab === 'available' ? (
          <div className="grid gap-6 lg:grid-cols-3">
            {/* Live Available Feed */}
            <section className="space-y-3 lg:col-span-2">
              <h2 className="text-lg font-semibold text-slate-900">Available Donations (Soonest Expiry)</h2>
              {available.length === 0 ? (
                <p className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-500">
                  No active donations available right now.
                </p>
              ) : (
                available.map((d) => {
                  const urgent = d.urgencyLevel === 'URGENT' || isUrgentExpiry(d.expiryTime, nowMs);
                  const expired = new Date(d.expiryTime).getTime() <= nowMs;
                  const cutoffLocked = d.claimLocked || d.status === 'LOCKED_FOR_BIOGAS' || isWithinClaimCutoff(d.expiryTime, nowMs);
                  const claimDisabled = expired || cutoffLocked;
                  return (
                    <div key={d.id} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
                      <div className="flex flex-wrap items-start justify-between gap-2">
                        <div>
                          <div className="flex flex-wrap items-center gap-2">
                            <h3 className="text-base font-bold text-slate-900">{d.foodType}</h3>
                            <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${statusBadgeClass(d.status)}`}>
                              {d.status}
                            </span>
                            {urgent && (
                              <span className="inline-flex items-center gap-1 rounded-full bg-rose-100 px-2.5 py-0.5 text-xs font-bold text-rose-700">
                                <Flame className="h-3.5 w-3.5" />
                                URGENT
                              </span>
                            )}
                          </div>
                          <p className="mt-1 text-sm text-slate-600">
                            Donor: <strong>{d.donorName}</strong> • {d.pickupLocation}
                          </p>
                        </div>

                        <div className="inline-flex items-center gap-1.5 rounded-lg bg-slate-100 px-2.5 py-1 font-mono text-xs font-semibold tabular-nums text-slate-700">
                          <Clock className="h-3.5 w-3.5" />
                          {formatCountdown(d.expiryTime, nowMs)}
                        </div>
                      </div>

                      {cutoffLocked && !expired && (
                        <div className="mt-3 flex items-center gap-2 rounded-xl border border-orange-200 bg-orange-50 px-3 py-2 text-xs font-medium text-orange-800">
                          <AlertTriangle className="h-4 w-4 shrink-0 text-orange-600" />
                          <span>This food can&apos;t be donated as its expiry is near, it will be listed for biogas.</span>
                        </div>
                      )}

                      <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-3">
                        <div className="text-sm text-slate-700">
                          Available: <strong className="text-emerald-700">{d.remainingQuantity}</strong> / {d.totalQuantity} {d.unit}
                        </div>

                        <div className="flex items-center gap-2">
                          <input
                            type="number"
                            min="1"
                            max={d.remainingQuantity}
                            step="any"
                            disabled={claimDisabled}
                            aria-label={`Claim quantity for ${d.foodType}`}
                            value={claimInputs[d.id] ?? ''}
                            onChange={(e) => setClaimInputs((prev) => ({ ...prev, [d.id]: e.target.value }))}
                            className="w-24 rounded-lg border border-slate-300 px-2.5 py-1.5 text-sm focus:border-emerald-600 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-100"
                          />
                          <button
                            type="button"
                            disabled={claimDisabled}
                            onClick={() => handleClaim(d.id)}
                            className="rounded-lg bg-emerald-600 px-4 py-1.5 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:bg-slate-300 disabled:text-slate-600"
                          >
                            {cutoffLocked ? 'Locked for Biogas' : 'Claim'}
                          </button>
                        </div>
                      </div>
                    </div>
                  );
                })
              )}
            </section>

            {/* NGO Pickup Requests & 10-Min OTP Countdown */}
            <section className="space-y-3">
              <h2 className="flex items-center gap-2 text-lg font-semibold text-slate-900">
                <PackageCheck className="h-5 w-5 text-emerald-600" />
                My Pickups
              </h2>
              {myRequests.length === 0 ? (
                <p className="rounded-2xl border border-dashed border-slate-300 bg-white p-6 text-center text-sm text-slate-500">
                  No claimed pickups yet.
                </p>
              ) : (
                myRequests.map((req) => {
                  const expired = req.status === 'ACCEPTED' && isClaimExpired(req, nowMs);
                  const displayStatus = expired ? 'EXPIRED' : req.status;
                  return (
                    <div key={req.id} className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs">
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-semibold text-slate-900">{req.foodType}</span>
                        <span className={`rounded-full px-2 py-0.5 text-xs font-semibold ${statusBadgeClass(displayStatus)}`}>
                          {displayStatus}
                        </span>
                      </div>
                      <p className="mt-1 text-xs text-slate-600">
                        Qty: <strong>{req.requestedQuantity}</strong> {req.unit} • {req.pickupLocation}
                      </p>
                      {req.status === 'ACCEPTED' && req.claimExpiresAt && (
                        <div className="mt-2 flex items-center gap-1.5 rounded-md bg-amber-50 px-2.5 py-1 font-mono text-xs font-semibold tabular-nums text-amber-800">
                          <Clock className="h-3.5 w-3.5" />
                          <span>Pickup expires: {formatCountdown(req.claimExpiresAt, nowMs)}</span>
                        </div>
                      )}
                      {req.status === 'ACCEPTED' && (
                        <button
                          type="button"
                          disabled={expired}
                          onClick={() => { setVerifyTarget(req); setOtpInput(''); setError(''); }}
                          className="mt-3 inline-flex w-full items-center justify-center gap-1.5 rounded-lg bg-slate-900 px-3 py-1.5 text-xs font-semibold text-white hover:bg-slate-800 disabled:cursor-not-allowed disabled:bg-slate-300 disabled:text-slate-600"
                        >
                          <KeyRound className="h-3.5 w-3.5" />
                          {expired ? 'Claim Expired' : 'Enter 4-Digit Pickup OTP'}
                        </button>
                      )}
                    </div>
                  );
                })
              )}
            </section>
          </div>
        ) : (
          /* Biogas / Expired Food Tab */
          <section className="grid gap-4 md:grid-cols-2">
            {biogasList.length === 0 ? (
              <p className="col-span-full rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-500">
                No expired food awaiting biogas diversion.
              </p>
            ) : (
              biogasList.map((d) => (
                <div key={d.id} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs">
                  <div className="flex items-center justify-between">
                    <h3 className="font-bold text-slate-900">{d.foodType}</h3>
                    <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${statusBadgeClass(d.status)}`}>
                      {d.status}
                    </span>
                  </div>
                  <p className="mt-1 text-sm text-slate-600">
                    Donor: {d.donorName} • {d.pickupLocation}
                  </p>
                  <p className="mt-1 text-xs text-slate-500">
                    Remaining for diversion: <strong>{d.remainingQuantity}</strong> {d.unit} (of {d.totalQuantity})
                  </p>
                  <div className="mt-4 flex gap-2">
                    {d.status === 'EXPIRED_FOR_BIOGAS' && (
                      <button
                        type="button"
                        onClick={() => handleBiogasClaim(d.id)}
                        className="rounded-lg bg-purple-600 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-purple-700"
                      >
                        Claim for Biogas
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => handleBiogasDispose(d.id)}
                      className="rounded-lg bg-teal-600 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-teal-700"
                    >
                      Mark Disposed
                    </button>
                  </div>
                </div>
              ))
            )}
          </section>
        )}

        {/* Pickup OTP Verification Modal */}
        {verifyTarget && (
          <div className="fixed inset-0 z-30 flex items-center justify-center bg-slate-900/50 p-4" role="dialog" aria-modal="true">
            <div className="w-full max-w-sm rounded-2xl bg-white p-6 shadow-xl">
              <div className="flex items-center justify-between">
                <h3 className="text-lg font-bold text-slate-900">Verify Pickup OTP</h3>
                <button
                  type="button"
                  onClick={() => setVerifyTarget(null)}
                  className="rounded-lg p-1 text-slate-500 hover:bg-slate-100"
                  aria-label="Close OTP modal"
                >
                  <X className="h-5 w-5" />
                </button>
              </div>
              <p className="mt-1 text-xs text-slate-600">
                Enter the 4-digit OTP displayed by the donor for <strong>{verifyTarget.foodType}</strong>.
              </p>

              {verifyTarget.claimExpiresAt && (
                <div
                  className={`mt-3 inline-flex items-center gap-1.5 rounded-md px-2.5 py-1 font-mono text-xs font-semibold tabular-nums ${
                    verifyTargetExpired ? 'bg-rose-50 text-rose-700' : 'bg-amber-50 text-amber-800'
                  }`}
                >
                  <Clock className="h-3.5 w-3.5" />
                  <span>
                    {verifyTargetExpired
                      ? '10-minute pickup window expired'
                      : `Time left: ${formatCountdown(verifyTarget.claimExpiresAt, nowMs)}`}
                  </span>
                </div>
              )}

              <form onSubmit={handleVerifyOtp} className="mt-4 space-y-4">
                <input
                  type="text"
                  inputMode="numeric"
                  maxLength={4}
                  pattern="\d{4}"
                  required
                  disabled={verifyTargetExpired}
                  placeholder="0000"
                  value={otpInput}
                  onChange={(e) => setOtpInput(e.target.value)}
                  className="w-full rounded-xl border border-slate-300 px-4 py-2.5 text-center font-mono text-2xl tracking-[0.4em] focus:border-emerald-600 focus:outline-none disabled:bg-slate-100"
                />
                <button
                  type="submit"
                  disabled={verifyTargetExpired}
                  className="w-full rounded-lg bg-emerald-600 py-2.5 text-sm font-semibold text-white hover:bg-emerald-700 disabled:cursor-not-allowed disabled:bg-slate-300 disabled:text-slate-600"
                >
                  {verifyTargetExpired ? 'OTP Window Expired' : 'Confirm Collection'}
                </button>
              </form>
            </div>
          </div>
        )}
      </main>
    </div>
  );
}
