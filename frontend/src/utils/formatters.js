export function formatCountdown(expiryTime, nowMs) {
  if (!expiryTime) {
    return '-';
  }
  const diffMs = new Date(expiryTime).getTime() - nowMs;
  if (Number.isNaN(diffMs) || diffMs <= 0) {
    return 'Expired';
  }
  const totalSeconds = Math.floor(diffMs / 1000);
  const hours = Math.floor(totalSeconds / 3600);
  const minutes = Math.floor((totalSeconds % 3600) / 60);
  const seconds = totalSeconds % 60;
  return `${String(hours).padStart(2, '0')}h ${String(minutes).padStart(2, '0')}m ${String(seconds).padStart(2, '0')}s`;
}

export function isUrgentExpiry(expiryTime, nowMs) {
  const diffMs = new Date(expiryTime).getTime() - nowMs;
  return diffMs > 0 && diffMs < 3 * 60 * 60 * 1000;
}

export function isWithinClaimCutoff(expiryTime, nowMs) {
  if (!expiryTime) {
    return false;
  }
  const diffMs = new Date(expiryTime).getTime() - nowMs;
  return diffMs > 0 && diffMs <= 60 * 60 * 1000;
}

export function isClaimExpired(claim, nowMs) {
  if (!claim || claim.status === 'EXPIRED') {
    return true;
  }
  if (claim.donationExpiryTime && new Date(claim.donationExpiryTime).getTime() <= nowMs) {
    return true;
  }
  if (!claim.claimExpiresAt) {
    return false;
  }
  return new Date(claim.claimExpiresAt).getTime() <= nowMs;
}

export function statusBadgeClass(status) {
  switch (status) {
    case 'AVAILABLE':
    case 'COLLECTED':
      return 'bg-emerald-50 text-emerald-700 ring-1 ring-emerald-200';
    case 'PARTIALLY_CLAIMED':
    case 'ACCEPTED':
      return 'bg-amber-50 text-amber-700 ring-1 ring-amber-200';
    case 'FULLY_CLAIMED':
      return 'bg-sky-50 text-sky-700 ring-1 ring-sky-200';
    case 'LOCKED_FOR_BIOGAS':
      return 'bg-orange-50 text-orange-700 ring-1 ring-orange-200';
    case 'EXPIRED_FOR_BIOGAS':
      return 'bg-rose-50 text-rose-700 ring-1 ring-rose-200';
    case 'BIOGAS_ASSIGNED':
      return 'bg-purple-50 text-purple-700 ring-1 ring-purple-200';
    case 'DISPOSED_TO_BIOGAS':
      return 'bg-teal-50 text-teal-700 ring-1 ring-teal-200';
    case 'EXPIRED':
      return 'bg-slate-200 text-slate-700 ring-1 ring-slate-300';
    default:
      return 'bg-slate-100 text-slate-700 ring-1 ring-slate-200';
  }
}
