async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchStays({ status = "", petName = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (petName) params.set("petName", petName);
  const query = params.toString() ? `?${params.toString()}` : "";
  return parseResponse(await fetch(`/api/stays${query}`));
}

export async function createStay(payload) {
  return parseResponse(
    await fetch("/api/stays", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function cancelStay(id) {
  return parseResponse(
    await fetch(`/api/stays/${id}/cancel`, {
      method: "POST",
    })
  );
}

export async function rescheduleStay(id, newDate) {
  return parseResponse(
    await fetch(`/api/stays/${id}/reschedule`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ newDate }),
    })
  );
}

export async function fetchStayHistory(id) {
  return parseResponse(await fetch(`/api/stays/${id}/history`));
}

export async function completeStay(id, loyaltyCode = "") {
  const payload = loyaltyCode && loyaltyCode.trim() ? { loyaltyCode: loyaltyCode.trim() } : {};
  return parseResponse(
    await fetch(`/api/stays/${id}/complete`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function fetchDailyReport(date) {
  const query = date ? `?date=${encodeURIComponent(date)}` : "";
  return parseResponse(await fetch(`/api/reports/daily${query}`));
}
