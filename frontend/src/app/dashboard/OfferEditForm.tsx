"use client";

import { checkmarkOutline, closeOutline } from "ionicons/icons";
import { useState } from "react";

import Field from "@/components/Field";
import Icon from "@/components/Icon";
import { Alert } from "@/components/States";
import { api, ApiError, errorMessage } from "@/lib/api";
import type { Offer } from "@/lib/types";

/** Modification du message d'une proposition encore en attente (RG-11). */
export default function OfferEditForm({
  offerId,
  initialMessage,
  onSaved,
  onCancel,
}: {
  offerId: number;
  initialMessage: string;
  onSaved: () => void;
  onCancel: () => void;
}) {
  const [message, setMessage] = useState(initialMessage);
  const [error, setError] = useState<string | null>(null);
  const [fieldError, setFieldError] = useState<string | undefined>();
  const [saving, setSaving] = useState(false);

  async function onSubmit(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const text = message.trim();
    if (text.length < 5 || text.length > 500) {
      setFieldError("Le message doit contenir entre 5 et 500 caractères");
      return;
    }
    setFieldError(undefined);
    setError(null);
    setSaving(true);
    try {
      await api<Offer>(`/api/offers/${offerId}`, { method: "PUT", body: { message: text } });
      onSaved();
    } catch (err) {
      setError(errorMessage(err));
      if (err instanceof ApiError) setFieldError(err.fieldErrors.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <form className="form" onSubmit={onSubmit} noValidate style={{ marginTop: 12 }}>
      {error ? <Alert kind="error">{error}</Alert> : null}
      <Field label="Message de la proposition" error={fieldError} hint={`${message.trim().length}/500 caractères`} required>
        {(props) => (
          <textarea
            {...props}
            className="textarea"
            maxLength={500}
            value={message}
            onChange={(event) => setMessage(event.target.value)}
            autoFocus
          />
        )}
      </Field>
      <div className="row">
        <button type="submit" className="btn btn-primary btn-sm" disabled={saving}>
          <Icon icon={checkmarkOutline} size={16} />
          {saving ? "Enregistrement…" : "Enregistrer"}
        </button>
        <button type="button" className="btn btn-ghost btn-sm" onClick={onCancel} disabled={saving}>
          <Icon icon={closeOutline} size={16} />
          Annuler
        </button>
      </div>
    </form>
  );
}
