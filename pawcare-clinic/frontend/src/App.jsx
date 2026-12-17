import { useEffect, useState } from "react";
import {
  cancelStay,
  createStay,
  fetchHealth,
  fetchStayHistory,
  fetchStays,
  rescheduleStay,
} from "./api/staysApi";

const INITIAL_FORM = {
  petName: "",
  ownerName: "",
  kennelType: "SMALL",
  checkInDate: "2026-12-24",
  nights: 2,
};

export default function App() {
  const [today, setToday] = useState("...");
  const [stays, setStays] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [statusFilter, setStatusFilter] = useState("");
  const [petNameFilter, setPetNameFilter] = useState("");
  const [banner, setBanner] = useState(null);
  const [rescheduleTarget, setRescheduleTarget] = useState(null);
  const [newDateInput, setNewDateInput] = useState("");
  const [historyStay, setHistoryStay] = useState(null);
  const [historyItems, setHistoryItems] = useState([]);

  async function refreshList(nextStatus = statusFilter, nextPetName = petNameFilter) {
    try {
      const [healthData, staysData] = await Promise.all([
        fetchHealth(),
        fetchStays({ status: nextStatus, petName: nextPetName }),
      ]);
      setToday(healthData.today);
      setStays(staysData.stays);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createStay({ ...form, nights: Number(form.nights) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.stay.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleCancel(stay) {
    try {
      const data = await cancelStay(stay.id);
      setBanner({ type: "ok", text: `Đã huỷ đơn #${data.stay.id} (${data.stay.petName})` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openReschedule(stay) {
    setRescheduleTarget(stay);
    setNewDateInput(stay.checkInDate);
  }

  async function handleRescheduleSubmit(event) {
    event.preventDefault();
    if (!rescheduleTarget) return;
    try {
      const data = await rescheduleStay(rescheduleTarget.id, newDateInput);
      setBanner({
        type: "ok",
        text: `Đã đổi ngày đơn #${data.stay.id} sang ${data.stay.checkInDate} (phí đổi: ${data.fee.toLocaleString("vi-VN")} VND)`,
      });
      setHistoryStay(data.stay);
      setHistoryItems(data.history || []);
      setRescheduleTarget(null);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleViewHistory(stay) {
    try {
      const data = await fetchStayHistory(stay.id);
      setHistoryStay(stay);
      setHistoryItems(data.history || []);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  return (
    <div>
      <h1>PawCare - Quản lý lịch lưu trú thú cưng</h1>
      <div className="meta">Ngày hệ thống (TODAY): {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn lưu trú mới</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <input
            placeholder="Tên thú cưng"
            value={form.petName}
            onChange={(e) => setForm({ ...form, petName: e.target.value })}
            required
          />
          <input
            placeholder="Tên chủ nuôi"
            value={form.ownerName}
            onChange={(e) => setForm({ ...form, ownerName: e.target.value })}
            required
          />
          <select
            value={form.kennelType}
            onChange={(e) => setForm({ ...form, kennelType: e.target.value })}
          >
            <option value="SMALL">Chuồng SMALL (200.000/đêm)</option>
            <option value="LARGE">Chuồng LARGE (250.000/đêm)</option>
          </select>
          <input
            type="date"
            value={form.checkInDate}
            onChange={(e) => setForm({ ...form, checkInDate: e.target.value })}
            required
          />
          <input
            type="number"
            min="1"
            max="30"
            value={form.nights}
            onChange={(e) => setForm({ ...form, nights: e.target.value })}
            required
          />
          <button type="submit">Đặt lịch</button>
        </form>
      </div>

      <div className="card">
        <h3>Danh sách đơn lưu trú</h3>
        <div className="filter-row">
          <input
            placeholder="Tìm theo tên thú cưng..."
            value={petNameFilter}
            onChange={(e) => setPetNameFilter(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter") {
                refreshList(statusFilter, petNameFilter);
              }
            }}
          />
          <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            <option value="BOOKED">BOOKED</option>
            <option value="CANCELLED">CANCELLED</option>
            <option value="COMPLETED">COMPLETED</option>
          </select>
          <button type="button" onClick={() => refreshList(statusFilter, petNameFilter)}>
            Lọc
          </button>
        </div>

        <table>
          <thead>
            <tr>
              <th>ID</th>
              <th>Thú cưng</th>
              <th>Chủ nuôi</th>
              <th>Chuồng</th>
              <th>Ngày nhận</th>
              <th>Số đêm</th>
              <th>Tổng tiền</th>
              <th>Phí đổi</th>
              <th>Số lần đổi</th>
              <th>Trạng thái</th>
              <th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {stays.map((stay) => (
              <tr key={stay.id}>
                <td>{stay.id}</td>
                <td>{stay.petName}</td>
                <td>{stay.ownerName}</td>
                <td>{stay.kennelType}</td>
                <td>{stay.checkInDate}</td>
                <td>{stay.nights}</td>
                <td>{stay.totalPrice.toLocaleString("vi-VN")}</td>
                <td>{(stay.totalFee || 0).toLocaleString("vi-VN")}</td>
                <td>{stay.rescheduleCount || 0}</td>
                <td>{stay.status}</td>
                <td>
                  <div className="action-row">
                    {stay.status === "BOOKED" && (
                      <>
                        <button
                          type="button"
                          onClick={() => openReschedule(stay)}
                        >
                          Đổi ngày
                        </button>
                        <button
                          type="button"
                          className="secondary"
                          onClick={() => handleCancel(stay)}
                        >
                          Huỷ
                        </button>
                      </>
                    )}
                    <button
                      type="button"
                      className="secondary"
                      onClick={() => handleViewHistory(stay)}
                    >
                      Lịch sử
                    </button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {rescheduleTarget && (
        <div className="card">
          <h3>
            Đổi ngày nhận chuồng — Đơn #{rescheduleTarget.id} ({rescheduleTarget.petName}, ngày cũ:{" "}
            {rescheduleTarget.checkInDate})
          </h3>
          <form className="filter-row" onSubmit={handleRescheduleSubmit}>
            <input
              type="date"
              value={newDateInput}
              onChange={(e) => setNewDateInput(e.target.value)}
              required
            />
            <button type="submit">Xác nhận đổi ngày</button>
            <button
              type="button"
              className="secondary"
              onClick={() => setRescheduleTarget(null)}
            >
              Đóng
            </button>
          </form>
        </div>
      )}

      {historyStay && (
        <div className="card">
          <div className="card-header-row">
            <h3>
              Lịch sử đổi lịch — Đơn #{historyStay.id} ({historyStay.petName})
            </h3>
            <button
              type="button"
              className="secondary"
              onClick={() => setHistoryStay(null)}
            >
              Đóng
            </button>
          </div>
          {historyItems.length === 0 ? (
            <p className="meta">Chưa có bản ghi đổi lịch nào trong cơ sở dữ liệu cho đơn này.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th>
                  <th>Ngày cũ</th>
                  <th>Ngày mới</th>
                  <th>Báo trước (ngày)</th>
                  <th>Phí đổi (VND)</th>
                  <th>Ngày thực hiện</th>
                </tr>
              </thead>
              <tbody>
                {historyItems.map((item, idx) => (
                  <tr key={item.id}>
                    <td>{idx + 1}</td>
                    <td>{item.oldDate}</td>
                    <td>{item.newDate}</td>
                    <td>{item.daysBefore}</td>
                    <td>{item.fee.toLocaleString("vi-VN")}</td>
                    <td>{item.rescheduledOn}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}
    </div>
  );
}
