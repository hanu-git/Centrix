import { useState } from "react";
import { request } from "./api.js";
import { useDialogDismiss } from "./mobile.js";
import { PasswordResetDialog } from "./PasswordReset.jsx";

// The website serves these pages itself. The phone apps set the full addresses in .env.app.
const PRIVACY_POLICY_URL = import.meta.env.VITE_PRIVACY_POLICY_URL || "/privacy";
const TERMS_URL = import.meta.env.VITE_TERMS_URL || "/terms";

/** The address the app stores list for account deletion, <website>/#delete-account, opens the form after sign-in. */
export function isDeletionLink() {
  return window.location.hash === "#delete-account";
}

export function PrivacyPolicyLink() {
  return <a className="privacy-link" href={PRIVACY_POLICY_URL} rel="noreferrer" target="_blank">Privacy policy</a>;
}

export function TermsLink() {
  return <a className="privacy-link" href={TERMS_URL} rel="noreferrer" target="_blank">Terms and conditions</a>;
}

function DeleteAccountDialog({ user, onClose, onDeleted }) {
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const isStaff = user.role !== "CUSTOMER";
  useDialogDismiss(onClose);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      await request("/api/users/me/delete", { method: "POST", body: { password } });
      onDeleted();
    } catch (requestError) {
      setError(requestError.message);
      setBusy(false);
    }
  }

  return (
    <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose(); }}>
      <section className="request-modal" role="dialog" aria-modal="true" aria-labelledby="delete-account-title">
        <button className="modal-close" onClick={onClose} type="button" aria-label="Close account deletion">×</button>
        <div className="card-eyebrow"><span className="eyebrow-dot" /> YOUR ACCOUNT</div>
        <h2 id="delete-account-title">Delete your account?</h2>
        <div className="delete-account-summary">
          <p>This can’t be undone.</p>
          <ul>
            <li>Your name, email, phone number and property details are erased.</li>
            {isStaff ? (
              <>
                <li>Your unfinished tickets go back to the unassigned list.</li>
                <li>Your attendance hours and the ticket notes you wrote are kept without your name.</li>
              </>
            ) : (
              <>
                <li>Your open requests are canceled, and everything written on your tickets is erased.</li>
                <li>Centrix keeps a record without your name: the service, dates, status, rating and who was assigned.</li>
              </>
            )}
          </ul>
        </div>
        <form className="auth-form" onSubmit={submit}>
          <label>
            <span>Enter your password to confirm</span>
            <input autoComplete="current-password" onChange={(event) => setPassword(event.target.value)} required type="password" value={password} />
          </label>
          {error && <p className="form-error" role="alert">{error}</p>}
          <button className="submit-button delete-account-button" disabled={busy} type="submit">{busy ? "Deleting…" : "Delete my account"}</button>
        </form>
      </section>
    </div>
  );
}

export function AccountPanel({ user, onDeleted, onPasswordReset }) {
  const [resettingPassword, setResettingPassword] = useState(false);
  const [deleting, setDeleting] = useState(isDeletionLink);

  function closeDialog() {
    if (isDeletionLink()) window.history.replaceState(null, "", window.location.pathname);
    setDeleting(false);
  }

  return (
    <section className="ticket-section account-panel" id="account" aria-labelledby="account-title">
      <div>
        <h2 id="account-title">Your account</h2>
        <p>Signed in as {user.email}</p>
      </div>
      <div className="account-actions">
        <PrivacyPolicyLink />
        <TermsLink />
        <button className="small-button" onClick={() => setResettingPassword(true)} type="button">Reset password</button>
        <button className="small-button danger-button" onClick={() => setDeleting(true)} type="button">Delete account</button>
      </div>
      {resettingPassword && <PasswordResetDialog email={user.email} onClose={() => setResettingPassword(false)} onDone={onPasswordReset} />}
      {deleting && <DeleteAccountDialog user={user} onClose={closeDialog} onDeleted={onDeleted} />}
    </section>
  );
}
