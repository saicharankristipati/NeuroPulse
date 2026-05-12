import { useEffect, useState } from "react";
import { api } from "../api";

export default function RegisterModal({ open, onClose, onSuccess }) {
  const [name, setName] = useState("");
  const [phoneNumber, setPhoneNumber] = useState("");
  const [caregiverPhone, setCaregiverPhone] = useState("");
  const [dischargeDate, setDischargeDate] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState(null);
  const [fieldErrors, setFieldErrors] = useState({});

  useEffect(() => {
    if (open) {
      setName("");
      setPhoneNumber("");
      setCaregiverPhone("");
      setDischargeDate("");
      setSubmitting(false);
      setError(null);
      setFieldErrors({});
    }
  }, [open]);

  if (!open) return null;

  async function handleSubmit(e) {
    e.preventDefault();
    const errs = {};
    if (!name.trim()) errs.name = "Required";
    if (!phoneNumber.trim()) errs.phoneNumber = "Required";
    if (Object.keys(errs).length) {
      setFieldErrors(errs);
      return;
    }
    setFieldErrors({});
    setSubmitting(true);
    setError(null);
    try {
      const saved = await api.registerPatient({
        name: name.trim(),
        phoneNumber: phoneNumber.trim(),
        caregiverPhone: caregiverPhone.trim() || null,
        dischargeDate: dischargeDate || null,
      });
      onSuccess?.(saved);
    } catch (err) {
      if (err.status === 409) {
        setError("This number is already registered.");
      } else {
        setError(err.message || "Something went wrong. Please try again.");
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4"
      onClick={onClose}
    >
      <form
        onClick={(e) => e.stopPropagation()}
        onSubmit={handleSubmit}
        className="w-full max-w-md rounded-2xl border border-border bg-surface p-6 shadow-2xl"
      >
        <h2 className="text-lg font-semibold">Register New Patient</h2>
        <p className="mt-1 text-sm text-muted">
          Enter details to start WhatsApp check-ins.
        </p>

        <div className="mt-5 space-y-4">
          <Field
            label="Patient Name *"
            value={name}
            onChange={setName}
            placeholder="Jane Doe"
            error={fieldErrors.name}
          />
          <Field
            label="WhatsApp Number *"
            value={phoneNumber}
            onChange={setPhoneNumber}
            placeholder="+91XXXXXXXXXX or +1XXXXXXXXXX"
            error={fieldErrors.phoneNumber}
          />
          <Field
            label="Caregiver WhatsApp Number"
            value={caregiverPhone}
            onChange={setCaregiverPhone}
            placeholder="Optional"
          />
          <Field
            label="Discharge Date"
            value={dischargeDate}
            onChange={setDischargeDate}
            type="date"
          />
        </div>

        {error && (
          <div className="mt-4 rounded-lg border border-risk-high/40 bg-risk-high/10 px-3 py-2 text-sm text-risk-high">
            {error}
          </div>
        )}

        <div className="mt-6 flex justify-end gap-3">
          <button
            type="button"
            onClick={onClose}
            disabled={submitting}
            className="rounded-lg border border-border bg-surface px-4 py-2 text-sm text-text hover:bg-bg disabled:opacity-50"
          >
            Cancel
          </button>
          <button
            type="submit"
            disabled={submitting}
            className="rounded-lg bg-teal px-4 py-2 text-sm font-medium text-white hover:bg-teal-light disabled:opacity-50"
          >
            {submitting ? "Registering..." : "Register Patient →"}
          </button>
        </div>
      </form>
    </div>
  );
}

function Field({ label, value, onChange, placeholder, type = "text", error }) {
  return (
    <label className="block">
      <span className="mb-1 block text-sm font-medium">{label}</span>
      <input
        type={type}
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        className={[
          "w-full rounded-lg border bg-bg px-3 py-2 text-sm text-text placeholder-muted focus:outline-none focus:ring-2",
          error
            ? "border-risk-high focus:ring-risk-high/40"
            : "border-border focus:border-teal-light focus:ring-teal-light/30",
        ].join(" ")}
      />
      {error && (
        <span className="mt-1 block text-xs text-risk-high">{error}</span>
      )}
    </label>
  );
}
