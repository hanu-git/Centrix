import { useEffect, useState } from "react";
import { request } from "./api.js";
import { useDialogDismiss } from "./mobile.js";

const RESEND_WAIT_SECONDS = 60;

/** Emails a one-time code, then takes that code with a new password. A fixed email is used when signed in. */
export function PasswordResetForm({ initialEmail = "", fixedEmail, onDone }) {
  const [email, setEmail] = useState(fixedEmail ?? initialEmail);
  const [codeRequested, setCodeRequested] = useState(false);
  const [resendWait, setResendWait] = useState(0);
  const [code, setCode] = useState("");
  const [password, setPassword] = useState("");
  const [confirmation, setConfirmation] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    if (!resendWait) return undefined;
    const timer = window.setTimeout(() => setResendWait(resendWait - 1), 1000);
    return () => window.clearTimeout(timer);
  }, [resendWait]);

  async function run(action) {
    setError("");
    setBusy(true);
    try {
      await action();
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  function sendCode() {
    return run(async () => {
      await request("/api/auth/password-reset/code", { method: "POST", body: { email: email.trim() } });
      setCode("");
      setCodeRequested(true);
      setResendWait(RESEND_WAIT_SECONDS);
    });
  }

  function savePassword() {
    if (password !== confirmation) {
      setError("The two passwords don’t match.");
      return undefined;
    }
    return run(async () => {
      await request("/api/auth/password-reset", { method: "POST", body: { email: email.trim(), code, password } });
      onDone(email.trim());
    });
  }

  function handleSubmit(event) {
    event.preventDefault();
    if (codeRequested) savePassword();
    else sendCode();
  }

  if (!codeRequested) {
    return (
      <form className="auth-form" key="email" onSubmit={handleSubmit}>
        {fixedEmail ? (
          <p className="form-intro">We’ll email a 6-digit code to <strong>{fixedEmail}</strong>.</p>
        ) : (
          <label>
            <span>Email address</span>
            <input autoComplete="email" maxLength="254" onChange={(event) => setEmail(event.target.value)} placeholder="you@example.com" required type="email" value={email} />
          </label>
        )}
        {error && <p className="form-error" role="alert">{error}</p>}
        <button className="submit-button" disabled={busy} type="submit">
          {busy ? "One moment…" : "Email me a code"}
          {!busy && <span aria-hidden="true">↗</span>}
        </button>
      </form>
    );
  }

  return (
    <form className="auth-form" key="code" onSubmit={handleSubmit}>
      <p className="form-intro" role="status">
        {fixedEmail ? "We’ve sent a 6-digit code to " : "If there is a Centrix account for this address, a 6-digit code is on its way to "}
        <strong>{email.trim()}</strong>. It expires in 10 minutes. Check your spam folder too.
      </p>
      <label>
        <span>6-digit code</span>
        <input autoComplete="one-time-code" autoFocus inputMode="numeric" onChange={(event) => setCode(event.target.value.replace(/\D/g, "").slice(0, 6))} pattern="[0-9]{6}" placeholder="000000" required title="The 6 digits from the email" value={code} />
      </label>
      <label>
        <span>New password</span>
        <input autoComplete="new-password" maxLength="72" minLength="8" onChange={(event) => setPassword(event.target.value)} placeholder="At least 8 characters" required type="password" value={password} />
      </label>
      <label>
        <span>New password again</span>
        <input autoComplete="new-password" maxLength="72" minLength="8" onChange={(event) => setConfirmation(event.target.value)} required type="password" value={confirmation} />
      </label>
      {error && <p className="form-error" role="alert">{error}</p>}
      <button className="submit-button" disabled={busy} type="submit">
        {busy ? "One moment…" : "Save new password"}
        {!busy && <span aria-hidden="true">↗</span>}
      </button>
      <div className="reset-links">
        <button className="text-action" disabled={busy || resendWait > 0} onClick={sendCode} type="button">
          {resendWait ? `Send a new code in ${resendWait}s` : "Send a new code"}
        </button>
        {!fixedEmail && <button className="text-action" disabled={busy} onClick={() => { setCodeRequested(false); setError(""); }} type="button">Use another email</button>}
      </div>
    </form>
  );
}

export function PasswordResetDialog({ email, onClose, onDone }) {
  useDialogDismiss(onClose);

  // A click on the backdrop does not close this one, so that a typed code and password are not lost.
  return (
    <div className="modal-backdrop">
      <section className="request-modal" role="dialog" aria-modal="true" aria-labelledby="reset-password-title">
        <button className="modal-close" onClick={onClose} type="button" aria-label="Close password reset">×</button>
        <div className="card-eyebrow"><span className="eyebrow-dot" /> YOUR ACCOUNT</div>
        <h2 id="reset-password-title">Reset your password</h2>
        <p className="form-intro">You’ll be signed out on every device, then sign in with the new password.</p>
        <PasswordResetForm fixedEmail={email} onDone={onDone} />
      </section>
    </div>
  );
}
