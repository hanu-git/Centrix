import { useEffect, useState } from "react";

const API_URL = import.meta.env.VITE_API_URL ?? "";
const SUPPORT_EMAIL = import.meta.env.VITE_SUPPORT_EMAIL ?? "";

const ACCOUNT_TYPES = {
  RESIDENTIAL_COMMUNITY: "Residential community",
  CORPORATE: "Corporate building",
};

const SERVICE_CATALOG = {
  RESIDENTIAL_COMMUNITY: [
    { icon: "⌂", name: "Plumbing", description: "Leaks, fixtures, drainage, and water supply repairs." },
    { icon: "ϟ", name: "Electrical", description: "Lighting, outlets, wiring, and common-area electrical work." },
    { icon: "❄", name: "AC & ventilation", description: "Air conditioning repair, servicing, and ventilation." },
    { icon: "⌘", name: "Internet & Wi-Fi", description: "Community connectivity, routers, and network troubleshooting." },
    { icon: "▤", name: "Painting", description: "Interior, exterior, and shared-space painting and touch-ups." },
    { icon: "⌐", name: "Carpentry", description: "Doors, cabinets, fixtures, and woodwork repairs." },
    { icon: "✳", name: "Cleaning & common areas", description: "Cleaning and upkeep for lobbies and shared facilities." },
    { icon: "↟", name: "Landscaping", description: "Garden, lawn, tree, and outdoor-area maintenance." },
    { icon: "▦", name: "Elevator & lift service", description: "Routine maintenance and repair coordination for lifts." },
    { icon: "◉", name: "Security & access", description: "Gate systems, intercoms, access controls, and security equipment." },
    { icon: "◌", name: "Pest control", description: "Preventive treatment and pest removal for homes and common areas." },
    { icon: "↻", name: "Generators & pumps", description: "Backup generators, water pumps, and tank maintenance." },
    { icon: "♲", name: "Waste management", description: "Waste collection coordination and disposal-area upkeep." },
    { icon: "＋", name: "Fire & safety systems", description: "Fire extinguishers, alarms, emergency lighting, and safety checks." },
  ],
  CORPORATE: [
    { icon: "⌂", name: "Building maintenance staff", description: "On-site facilities teams for day-to-day building operations." },
    { icon: "❄", name: "Commercial HVAC & AC", description: "Preventive servicing and repairs for commercial climate systems." },
    { icon: "ϟ", name: "Electrical & power systems", description: "Electrical distribution, lighting, panels, and power troubleshooting." },
    { icon: "↻", name: "Generators & backup power", description: "Generator servicing, backup systems, and power continuity checks." },
    { icon: "⌘", name: "Internet & structured cabling", description: "Building network infrastructure, Wi-Fi, and cabling support." },
    { icon: "▦", name: "Elevators & lifts", description: "Scheduled lift maintenance, inspections, and repair coordination." },
    { icon: "▤", name: "Floor maintenance", description: "Floor cleaning, polishing, upkeep, and surface-care programs." },
    { icon: "✳", name: "Janitorial & housekeeping", description: "Professional cleaning teams for offices and shared facilities." },
    { icon: "＋", name: "Fire & life safety", description: "Fire alarms, suppression equipment, emergency lighting, and checks." },
    { icon: "◉", name: "Security & access control", description: "Access systems, surveillance equipment, and entry controls." },
    { icon: "⌐", name: "Plumbing & water systems", description: "Plumbing repairs, water supply, drainage, and pumps." },
    { icon: "▧", name: "Painting & facility repairs", description: "Painting, patching, and repairs to keep workspaces presentable." },
    { icon: "⌑", name: "Carpentry & fixtures", description: "Doors, partitions, furniture, and fixture repairs or installation." },
    { icon: "◷", name: "Preventive maintenance", description: "Planned inspections and maintenance to reduce operational downtime." },
    { icon: "♲", name: "Waste management", description: "Commercial waste handling and recycling-area upkeep." },
    { icon: "↟", name: "Grounds & landscaping", description: "Exterior grounds, gardens, and building perimeter maintenance." },
  ],
};

async function request(path, options = {}) {
  const response = await fetch(`${API_URL}${path}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      ...(options.token ? { Authorization: `Bearer ${options.token}` } : {}),
      ...options.headers,
    },
    body: options.body ? JSON.stringify(options.body) : undefined,
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(payload.message ?? "Something went wrong. Please try again.");
  }
  return payload;
}

async function uploadRequest(path, token, formData, method = "POST") {
  const response = await fetch(`${API_URL}${path}`, {
    method,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
    body: formData,
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(payload.message ?? "The file could not be uploaded. Please try again.");
  }
  return payload;
}

async function downloadInvoiceDocument(path, token, filename) {
  const response = await fetch(`${API_URL}${path}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  });
  if (!response.ok) {
    const payload = await response.json().catch(() => ({}));
    throw new Error(payload.message ?? "The document could not be downloaded.");
  }
  const url = URL.createObjectURL(await response.blob());
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.append(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function formatCurrency(value, currency = "INR") {
  return new Intl.NumberFormat("en-IN", { style: "currency", currency }).format(Number(value));
}

function Brand() {
  return (
    <a className="brand" href="/" aria-label="Centrix home">
      <span className="brand-mark" aria-hidden="true">
        <svg viewBox="0 0 32 32" fill="none">
          <path d="M16 4.5c1.7 5.2 4.3 7.8 11.5 11.5C20.3 19.7 17.7 22.3 16 27.5 14.3 22.3 11.7 19.7 4.5 16 11.7 12.3 14.3 9.7 16 4.5Z" fill="currentColor" />
        </svg>
      </span>
      <span>Centrix</span>
    </a>
  );
}

function Footer() {
  return (
    <p className="copyright">© 2026 Centrix <span>·</span> Building care you can count on{SUPPORT_EMAIL && <> <span>·</span> Support: <a href={`mailto:${SUPPORT_EMAIL}`}>{SUPPORT_EMAIL}</a></>}</p>
  );
}

function AccountTypeSelector({ value, onChange }) {
  return (
    <fieldset className="account-type-fieldset">
      <legend>What type of property do you manage?</legend>
      <div className="account-type-options">
        {Object.entries(ACCOUNT_TYPES).map(([type, label]) => (
          <label className={`account-type-option ${value === type ? "selected" : ""}`} key={type}>
            <input
              checked={value === type}
              name="accountType"
              onChange={() => onChange(type)}
              required
              type="radio"
              value={type}
            />
            <span>
              <strong>{label}</strong>
              <small>{type === "CORPORATE" ? "Offices and commercial buildings" : "Gated and residential communities"}</small>
            </span>
          </label>
        ))}
      </div>
    </fieldset>
  );
}

function AuthForm({ onAuthenticated }) {
  const [mode, setMode] = useState("signup");
  const [signupType, setSignupType] = useState("customer");
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [phoneNumber, setPhoneNumber] = useState("");
  const [accountType, setAccountType] = useState("");
  const [propertyName, setPropertyName] = useState("");
  const [propertyAddress, setPropertyAddress] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  const isSignup = mode === "signup";
  const isEmployeeSignup = isSignup && signupType === "employee";

  async function handleSubmit(event) {
    event.preventDefault();
    setError("");
    setBusy(true);
    try {
      const result = await request(`/api/auth/${isEmployeeSignup ? "employee-signup" : isSignup ? "signup" : "login"}`, {
        method: "POST",
        body: {
          ...(isSignup && !isEmployeeSignup ? {
            name: name.trim(),
            accountType,
            propertyName: propertyName.trim(),
            propertyAddress: propertyAddress.trim(),
          } : {}),
          ...(isEmployeeSignup ? { name: name.trim(), phoneNumber: phoneNumber.trim() } : {}),
          email: email.trim(),
          password,
        },
      });
      onAuthenticated(result);
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="auth-card" aria-labelledby="form-title">
      <div className="card-eyebrow"><span className="eyebrow-dot" /> A LITTLE SPACE FOR YOU</div>
      <h1 id="form-title">{isSignup ? "Make yourself at home." : "Welcome back."}</h1>
      <p className="form-intro">
        {isSignup ? "Create your Centrix account and get started." : "Your workspace is right where you left it."}
      </p>

      <div className="mode-switch" role="tablist" aria-label="Account action">
        <button className={isSignup ? "mode-active" : ""} type="button" role="tab" aria-selected={isSignup} onClick={() => { setMode("signup"); setError(""); }}>Create account</button>
        <button className={!isSignup ? "mode-active" : ""} type="button" role="tab" aria-selected={!isSignup} onClick={() => { setMode("login"); setError(""); }}>Sign in</button>
      </div>

      {isSignup && (
        <div className="signup-kind-switch" role="group" aria-label="Account category">
          <button className={signupType === "customer" ? "selected" : ""} onClick={() => { setSignupType("customer"); setError(""); }} type="button">Property customer</button>
          <button className={signupType === "employee" ? "selected" : ""} onClick={() => { setSignupType("employee"); setError(""); }} type="button">Centrix employee</button>
        </div>
      )}

      <form className="auth-form" onSubmit={handleSubmit}>
        {isSignup && (
          <label>
            <span>{isEmployeeSignup ? "Full name" : "Your name"}</span>
            <input autoComplete="name" maxLength="80" onChange={(event) => setName(event.target.value)} placeholder="How should we call you?" required value={name} />
          </label>
        )}
        {isSignup && !isEmployeeSignup && <AccountTypeSelector onChange={setAccountType} value={accountType} />}
        {isSignup && !isEmployeeSignup && (
          <>
            <label>
              <span>Property or community name</span>
              <input autoComplete="organization" maxLength="120" onChange={(event) => setPropertyName(event.target.value)} placeholder="e.g. Cedar Grove Residences" required value={propertyName} />
            </label>
            <label>
              <span>Property address</span>
              <textarea autoComplete="street-address" maxLength="500" onChange={(event) => setPropertyAddress(event.target.value)} placeholder="Street, city, state, postal code" required rows="3" value={propertyAddress} />
            </label>
          </>
        )}
        {isEmployeeSignup && (
          <label>
            <span>Phone number</span>
            <input autoComplete="tel" maxLength="30" onChange={(event) => setPhoneNumber(event.target.value)} placeholder="Your contact number" required type="tel" value={phoneNumber} />
          </label>
        )}
        <label>
          <span>Email address</span>
          <input autoComplete="email" onChange={(event) => setEmail(event.target.value)} placeholder="you@example.com" required type="email" value={email} />
        </label>
        <label>
          <span>Password</span>
          <input autoComplete={isSignup ? "new-password" : "current-password"} minLength="8" onChange={(event) => setPassword(event.target.value)} placeholder="At least 8 characters" required type="password" value={password} />
        </label>
        {error && <p className="form-error" role="alert">{error}</p>}
        <button className="submit-button" disabled={busy} type="submit">
          {busy ? "One moment…" : isEmployeeSignup ? "Request employee access" : isSignup ? "Create my account" : "Sign in"}
          {!busy && <span aria-hidden="true">↗</span>}
        </button>
      </form>

      <div className="form-footnote"><span className="lock-icon" aria-hidden="true">⌑</span> Your details are kept private and secure.</div>
    </section>
  );
}

function Dashboard({ user }) {
  const firstName = user.name.split(" ")[0];
  const hour = new Date().getHours();
  const greeting = hour < 12 ? "Good morning" : hour < 17 ? "Good afternoon" : "Good evening";
  const accountType = ACCOUNT_TYPES[user.accountType];

  return (
    <section className="service-dashboard" aria-labelledby="dashboard-title">
      <div className="dashboard-heading">
        <div>
          <div className="card-eyebrow"><span className="eyebrow-dot" /> CENTRIX PROPERTY SERVICES</div>
          <h1 id="dashboard-title">{greeting}, {firstName}.</h1>
          <p><strong>{user.propertyName}</strong> · {user.propertyAddress}</p>
        </div>
        <span className="account-type-badge">{accountType}</span>
      </div>
      <div className="profile-summary">
        <span className="avatar">{firstName.charAt(0).toUpperCase()}</span>
        <span><strong>{user.name}</strong><small>{user.email}</small></span>
        <span className="verified-badge" title="Signed in">✓</span>
      </div>
    </section>
  );
}

function AccountTypeSetup({ onSave }) {
  const [accountType, setAccountType] = useState("");
  const [propertyName, setPropertyName] = useState("");
  const [propertyAddress, setPropertyAddress] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    setError("");
    setBusy(true);
    try {
      await onSave({
        accountType,
        propertyName: propertyName.trim(),
        propertyAddress: propertyAddress.trim(),
      });
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="auth-card account-type-setup" aria-labelledby="account-type-title">
      <div className="card-eyebrow"><span className="eyebrow-dot" /> PERSONALIZE YOUR CENTRIX HOME</div>
      <h1 id="account-type-title">What type of property do you manage?</h1>
      <p className="form-intro">We’ll tailor your service directory to your property.</p>
      <form className="auth-form" onSubmit={handleSubmit}>
        <AccountTypeSelector onChange={setAccountType} value={accountType} />
        <label>
          <span>Property or community name</span>
          <input maxLength="120" onChange={(event) => setPropertyName(event.target.value)} placeholder="e.g. Cedar Grove Residences" required value={propertyName} />
        </label>
        <label>
          <span>Property address</span>
          <textarea maxLength="500" onChange={(event) => setPropertyAddress(event.target.value)} placeholder="Street, city, state, postal code" required rows="3" value={propertyAddress} />
        </label>
        {error && <p className="form-error" role="alert">{error}</p>}
        <button className="submit-button" disabled={busy || !accountType} type="submit">
          {busy ? "Saving…" : "Show my services"}
          {!busy && <span aria-hidden="true">↗</span>}
        </button>
      </form>
    </section>
  );
}

const TICKET_STATUSES = [
  "OPEN",
  "IN_PROGRESS",
  "WAITING_FOR_USER_CONFIRMATION",
  "COMPLETED",
  "REJECTED",
  "CANCELED",
];

const STATUS_LABELS = {
  OPEN: "Open",
  IN_PROGRESS: "In progress",
  WAITING_FOR_USER_CONFIRMATION: "Waiting for user confirmation",
  COMPLETED: "Completed",
  REJECTED: "Rejected",
  CANCELED: "Canceled",
};

function formatDate(value) {
  return value ? new Date(value).toLocaleString() : "—";
}

function getServicePriority(serviceName) {
  const service = serviceName.toLowerCase();
  if (["electric", "hvac", "air conditioning", "ac &", "plumb", "elevator", "lift", "fire &", "generator", "backup power"]
    .some((term) => service.includes(term))) {
    return "HIGH";
  }
  if (["internet", "network", "security", "access control", "pump", "water system", "building maintenance", "preventive maintenance"]
    .some((term) => service.includes(term))) {
    return "MEDIUM";
  }
  return "NORMAL";
}

function formatTicketAge(createdAt, now) {
  const minutesOpen = Math.max(0, Math.floor((now - new Date(createdAt).getTime()) / 60000));
  if (minutesOpen < 1) return "under 1m";
  if (minutesOpen < 60) return `${minutesOpen}m`;
  const hoursOpen = Math.floor(minutesOpen / 60);
  const remainingMinutes = minutesOpen % 60;
  if (hoursOpen < 24) return remainingMinutes ? `${hoursOpen}h ${remainingMinutes}m` : `${hoursOpen}h`;
  const daysOpen = Math.floor(hoursOpen / 24);
  return `${daysOpen}d ${hoursOpen % 24}h`;
}

function sortTicketsForQueue(tickets) {
  const priorityOrder = { HIGH: 0, MEDIUM: 1, NORMAL: 2 };
  const group = (ticket) => {
    if (ticket.status === "OPEN" || ticket.status === "IN_PROGRESS") return 0;
    if (ticket.status === "WAITING_FOR_USER_CONFIRMATION") return 1;
    return 2;
  };
  return tickets
    .filter((ticket) => ticket.status !== "COMPLETED")
    .sort((first, second) => {
      const groupDifference = group(first) - group(second);
      if (groupDifference) return groupDifference;
      const priorityDifference = priorityOrder[getServicePriority(first.serviceName)]
        - priorityOrder[getServicePriority(second.serviceName)];
      if (priorityDifference) return priorityDifference;
      return new Date(first.createdAt).getTime() - new Date(second.createdAt).getTime();
    });
}

function TicketIndicators({ ticket, currentTime }) {
  const priority = getServicePriority(ticket.serviceName);
  const age = ["OPEN", "IN_PROGRESS", "WAITING_FOR_USER_CONFIRMATION"].includes(ticket.status)
    ? `Age ${formatTicketAge(ticket.createdAt, currentTime)}`
    : null;
  return (
    <div className="admin-ticket-indicators">
      <span className={`priority-pill priority-${priority.toLowerCase()}`}>{priority} priority</span>
      {age && <span className="ticket-age">{age}</span>}
    </div>
  );
}

function TicketQueue({ tickets, emptyMessage, renderTicket }) {
  const [showCompleted, setShowCompleted] = useState(false);
  const [currentTime, setCurrentTime] = useState(() => Date.now());
  const visibleTickets = sortTicketsForQueue(tickets);
  const completedTickets = tickets
    .filter((ticket) => ticket.status === "COMPLETED")
    .sort((first, second) => new Date(second.completedAt ?? second.updatedAt).getTime()
      - new Date(first.completedAt ?? first.updatedAt).getTime());

  useEffect(() => {
    const timerId = window.setInterval(() => setCurrentTime(Date.now()), 60000);
    return () => window.clearInterval(timerId);
  }, []);

  return (
    <>
      {visibleTickets.length > 0
        ? <div className="ticket-list">{visibleTickets.map((ticket) => renderTicket(ticket, currentTime))}</div>
        : <p className="empty-state">{tickets.length > 0 ? "No non-completed tickets need attention." : emptyMessage}</p>}
      {completedTickets.length > 0 && (
        <div className="completed-ticket-group">
          <button
            aria-controls="completed-ticket-list"
            aria-expanded={showCompleted}
            className="completed-ticket-toggle"
            onClick={() => setShowCompleted((current) => !current)}
            type="button"
          >
            {showCompleted ? "Hide completed ticket details" : `Show completed ticket details (${completedTickets.length})`}
          </button>
          {showCompleted && <div className="ticket-list completed-ticket-list" id="completed-ticket-list">
            {completedTickets.map((ticket) => renderTicket(ticket, currentTime))}
          </div>}
        </div>
      )}
    </>
  );
}

function TicketRequestForm({ service, user, onClose, onCreated }) {
  const [details, setDetails] = useState("");
  const [phone, setPhone] = useState(user.phoneNumber ?? "");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      const ticket = await request("/api/tickets", {
        method: "POST",
        token: user.token,
        body: { serviceName: service.name, requestDetails: details.trim(), requesterPhone: phone.trim() },
      });
      onCreated(ticket);
      onClose();
    } catch (requestError) {
      setError(requestError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="modal-backdrop" onMouseDown={(event) => { if (event.target === event.currentTarget) onClose(); }}>
      <section className="request-modal" role="dialog" aria-modal="true" aria-labelledby="request-title">
        <button className="modal-close" onClick={onClose} type="button" aria-label="Close request form">×</button>
        <div className="card-eyebrow"><span className="eyebrow-dot" /> SERVICE REQUEST</div>
        <h2 id="request-title">{service.name}</h2>
        <p className="form-intro">Tell us what needs attention at {user.propertyName}. Centrix will follow up using your contact details.</p>
        <form className="auth-form" onSubmit={submit}>
          <label>
            <span>Request details</span>
            <textarea maxLength="5000" onChange={(event) => setDetails(event.target.value)} placeholder="Describe the issue, location, and the best time to access the area." required rows="5" value={details} />
          </label>
          <label>
            <span>Contact phone</span>
            <input autoComplete="tel" maxLength="30" onChange={(event) => setPhone(event.target.value)} required type="tel" value={phone} />
          </label>
          {error && <p className="form-error" role="alert">{error}</p>}
          <button className="submit-button" disabled={busy} type="submit">{busy ? "Submitting…" : "Submit service request"} {!busy && <span aria-hidden="true">↗</span>}</button>
        </form>
      </section>
    </div>
  );
}

function CompletionDecisionForm({ action, onSubmit, onCancel }) {
  const [rating, setRating] = useState(0);
  const [feedback, setFeedback] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const isReopening = action === "REOPENED";

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      await onSubmit({
        action,
        ...(isReopening ? {} : { rating }),
        feedback: feedback.trim(),
      });
    } catch (submitError) {
      setError(submitError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="completion-form" onSubmit={submit}>
      <strong>{isReopening ? "What still needs attention?" : "How would you rate the completed work?"}</strong>
      {isReopening ? (
        <textarea maxLength="5000" onChange={(event) => setFeedback(event.target.value)} placeholder="Tell us what remains unresolved. We’ll reopen this ticket for follow-up." required rows="3" value={feedback} />
      ) : (
        <>
          <div className="rating-options" role="radiogroup" aria-label="Rate completed work">
            {[1, 2, 3, 4, 5].map((value) => (
              <label className={rating === value ? "rating-selected" : ""} key={value}>
                <input checked={rating === value} name="ticket-rating" onChange={() => setRating(value)} required type="radio" value={value} />
                <span>{value}</span>
              </label>
            ))}
          </div>
          <textarea maxLength="5000" onChange={(event) => setFeedback(event.target.value)} placeholder="Optional feedback about the service..." rows="2" value={feedback} />
        </>
      )}
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="completion-form-actions">
        <button className="small-button" disabled={busy || (!isReopening && !rating)} type="submit">{busy ? "Saving…" : isReopening ? "Reopen this ticket" : "Confirm completion"}</button>
        <button className="text-action" disabled={busy} onClick={onCancel} type="button">Keep ticket unchanged</button>
      </div>
    </form>
  );
}

function CustomerMessageForm({ onSubmit, onCancel }) {
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      await onSubmit(message.trim());
    } catch (submitError) {
      setError(submitError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="completion-form" onSubmit={submit}>
      <strong>What should the customer know before confirming?</strong>
      <textarea maxLength="5000" onChange={(event) => setMessage(event.target.value)} placeholder="Describe the work completed and what the customer should check or confirm." required rows="3" value={message} />
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="completion-form-actions">
        <button className="small-button" disabled={busy || !message.trim()} type="submit">{busy ? "Sending…" : "Send update and request confirmation"}</button>
        <button className="text-action" disabled={busy} onClick={onCancel} type="button">Cancel</button>
      </div>
    </form>
  );
}

function CustomerReplyForm({ onSubmit, onCancel }) {
  const [message, setMessage] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(event) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      await onSubmit(message.trim());
      setMessage("");
    } catch (submitError) {
      setError(submitError.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="conversation-reply-form" onSubmit={submit}>
      <textarea maxLength="5000" onChange={(event) => setMessage(event.target.value)} placeholder="Write your response..." required rows="2" value={message} />
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="completion-form-actions">
        <button className="small-button" disabled={busy || !message.trim()} type="submit">{busy ? "Sending…" : "Send response"}</button>
        <button className="text-action" disabled={busy} onClick={onCancel} type="button">Cancel</button>
      </div>
    </form>
  );
}

function ConversationTimeline({ notes, customer, ticketStatus, onReply }) {
  const repliedTo = new Set(notes.map((note) => note.replyToNoteId).filter(Boolean));
  const roleLabels = { CUSTOMER: "Customer", EMPLOYEE: "Centrix employee", ADMIN: "Centrix admin", SUPER_ADMIN: "Centrix admin" };

  if (!notes.length) return <p className="empty-conversation">No customer-visible updates yet.</p>;

  return (
    <div className="conversation-timeline">
      {notes.map((note) => (
        <article className={`conversation-entry ${note.authorRole === "CUSTOMER" ? "conversation-customer" : ""}`} key={note.id}>
          <div className="conversation-meta">
            <strong>{note.authorName} · {roleLabels[note.authorRole] ?? note.authorRole}</strong>
            <span>{STATUS_LABELS[note.statusAtCreation]} · {formatDate(note.createdAt)}</span>
          </div>
          {note.replyToNoteId && <small className="conversation-reply-context">Response to {note.replyToAuthorName}</small>}
          <div className="conversation-message-row">
            <p>{note.note}</p>
            {customer && note.requiresCustomerResponse && !repliedTo.has(note.id) && ticketStatus === "WAITING_FOR_USER_CONFIRMATION" && (
              <button className="text-action conversation-respond" onClick={() => onReply(note)} type="button">Respond</button>
            )}
          </div>
          {note.requiresCustomerResponse && !repliedTo.has(note.id) && <small className="response-pending">Waiting for customer response</small>}
        </article>
      ))}
    </div>
  );
}

function VendorDetails({ ticket }) {
  if (!ticket.externalResourceName) return null;
  return (
    <div className="vendor-details">
      <strong>External vendor</strong>
      <span>{ticket.externalResourceName}</span>
      {ticket.externalResourceCompany && <span>{ticket.externalResourceCompany}</span>}
      {ticket.externalResourcePhone && <span>Contact: {ticket.externalResourcePhone}</span>}
      {ticket.externalResourceAddress && <span>{ticket.externalResourceAddress}</span>}
    </div>
  );
}

function CustomerInvoices({ user }) {
  const [invoices, setInvoices] = useState([]);
  const [paymentDetails, setPaymentDetails] = useState(null);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [loading, setLoading] = useState(true);

  async function refresh() {
    const [invoiceData, paymentData] = await Promise.all([
      request("/api/customer/invoices", { token: user.token }),
      request("/api/customer/invoices/payment-details", { token: user.token }),
    ]);
    setInvoices(invoiceData);
    setPaymentDetails(paymentData);
  }

  useEffect(() => {
    let active = true;
    Promise.all([
      request("/api/customer/invoices", { token: user.token }),
      request("/api/customer/invoices/payment-details", { token: user.token }),
    ]).then(([invoiceData, paymentData]) => {
      if (active) {
        setInvoices(invoiceData);
        setPaymentDetails(paymentData);
      }
    }).catch((loadError) => {
      if (active) setError(loadError.message);
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => { active = false; };
  }, [user.token]);

  async function submitPaymentProof(invoiceId, event) {
    event.preventDefault();
    const form = event.currentTarget;
    const file = form.elements.document.files[0];
    if (!file) {
      setError("Choose a screenshot or PDF showing the completed payment.");
      return;
    }
    const formData = new FormData();
    formData.append("document", file);
    formData.append("paymentReference", form.elements.paymentReference.value);
    setError("");
    setSuccess("");
    try {
      await uploadRequest(`/api/customer/invoices/${invoiceId}/payment-proof`, user.token, formData);
      form.reset();
      await refresh();
      setSuccess("Payment proof submitted. Centrix will review it and update the invoice.");
    } catch (submitError) {
      setError(submitError.message);
    }
  }

  async function download(invoice, documentItem) {
    try {
      await downloadInvoiceDocument(
        `/api/customer/invoices/${invoice.id}/documents/${documentItem.id}`,
        user.token,
        documentItem.originalFilename,
      );
    } catch (downloadError) {
      setError(downloadError.message);
    }
  }

  return (
    <section className="ticket-section invoice-section" id="customer-invoices">
      <div className="service-heading">
        <div><span className="service-kicker">ACCOUNT BILLING</span><h2>Invoices</h2><p>Review charges, payment instructions, and payment verification.</p></div>
        <span className="service-count">{invoices.length} invoices</span>
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
      {success && <p className="form-success" role="status">{success}</p>}
      {paymentDetails && (paymentDetails.upiId || paymentDetails.gpayPhone) && (
        <div className="payment-instructions">
          <strong>Pay Centrix</strong>
          {paymentDetails.upiId && <span>UPI ID: <b>{paymentDetails.upiId}</b></span>}
          {paymentDetails.gpayPhone && <span>Google Pay: <b>{paymentDetails.gpayPhone}</b></span>}
          <small>After transferring the invoice amount, upload the payment screenshot or receipt below.</small>
        </div>
      )}
      {loading ? <p className="empty-state">Loading invoices…</p> : invoices.length === 0 ? (
        <p className="empty-state">You don’t have any invoices yet.</p>
      ) : (
        <div className="invoice-list">
          {invoices.map((invoice) => (
            <article className="invoice-card" key={invoice.id}>
              <div className="invoice-card-heading">
                <div><span className="ticket-number">{invoice.invoiceNumber}</span><h3>{invoice.description}</h3></div>
                <span className={`invoice-status invoice-status-${invoice.status.toLowerCase()}`}>{invoice.status.replaceAll("_", " ")}</span>
              </div>
              <div className="invoice-summary">
                <strong>{formatCurrency(invoice.amount, invoice.currency)}</strong>
                <span>Due {invoice.dueDate}</span>
                {invoice.ticketId && <span>Ticket #{invoice.ticketId}{invoice.ticketService ? ` · ${invoice.ticketService}` : ""}</span>}
              </div>
              {invoice.adminNote && <p className="invoice-note"><strong>Centrix update:</strong> {invoice.adminNote}</p>}
              {invoice.paymentReference && <p className="invoice-note"><strong>Payment reference:</strong> {invoice.paymentReference}</p>}
              <div className="invoice-documents">
                <strong>Documents</strong>
                {invoice.documents.length === 0 ? <small>No documents attached.</small> : invoice.documents.map((documentItem) => (
                  <button className="text-action" key={documentItem.id} onClick={() => download(invoice, documentItem)} type="button">
                    {documentItem.type === "INVOICE" ? "Invoice" : "Payment proof"} · {documentItem.originalFilename}
                  </button>
                ))}
              </div>
              {invoice.status === "AWAITING_PAYMENT" && (
                <form className="invoice-payment-form" onSubmit={(event) => submitPaymentProof(invoice.id, event)}>
                  <label>Payment reference <span>(optional)</span>
                    <input maxLength="100" name="paymentReference" placeholder="UPI transaction ID / reference" />
                  </label>
                  <label>Payment screenshot or PDF
                    <input accept=".pdf,.png,.jpg,.jpeg,.webp,application/pdf,image/png,image/jpeg,image/webp" name="document" required type="file" />
                  </label>
                  <button className="small-button" type="submit">Submit payment proof</button>
                </form>
              )}
              {invoice.status === "PAYMENT_REVIEW" && <p className="payment-review-message">Payment proof submitted · Awaiting Centrix verification.</p>}
              {invoice.status === "PAID" && <p className="payment-review-message">Paid{invoice.paidAt ? ` · ${formatDate(invoice.paidAt)}` : ""}</p>}
            </article>
          ))}
        </div>
      )}
    </section>
  );
}

function CustomerDashboard({ user, tickets, onTicketCreated, onTicketStatusChanged, onCompletionDecision, onCustomerReply }) {
  const [selectedService, setSelectedService] = useState(null);
  const [completionForm, setCompletionForm] = useState(null);
  const [ticketError, setTicketError] = useState("");
  const [conversations, setConversations] = useState({});
  const [replyingTo, setReplyingTo] = useState(null);
  const services = SERVICE_CATALOG[user.accountType] ?? [];

  useEffect(() => {
    let active = true;
    Promise.all(tickets.map(async (ticket) => [
      ticket.id,
      await request(`/api/tickets/${ticket.id}/conversation`, { token: user.token }),
    ])).then((entries) => {
      if (active) setConversations(Object.fromEntries(entries));
    }).catch((loadError) => {
      if (active) setTicketError(loadError.message);
    });
    return () => { active = false; };
  }, [tickets, user.token]);

  return (
    <>
      <Dashboard user={user} />
      <nav className="customer-shortcuts" aria-label="Customer home sections">
        <a href="#customer-services">Services <span>{services.length}</span></a>
        <a href="#customer-requests">My requests <span>{tickets.length}</span></a>
        <a href="#customer-invoices">Invoices</a>
      </nav>
      <div className="customer-home-grid">
      <section className="service-actions customer-services" id="customer-services">
        <div className="service-heading">
          <div>
            <span className="service-kicker">REQUEST A SERVICE</span>
            <h2>Choose what you need</h2>
            <p>Select a service to open its request form.</p>
          </div>
        </div>
        <div className="service-grid">
          {services.map((service) => (
            <article className="service-card" key={service.name}>
              <span className="service-icon" aria-hidden="true">{service.icon}</span>
              <h3>{service.name}</h3>
              <p>{service.description}</p>
              <button className="text-action" onClick={() => setSelectedService(service)} type="button">Request service <span aria-hidden="true">↗</span></button>
            </article>
          ))}
        </div>
      </section>
      <section className="ticket-section customer-requests" id="customer-requests">
        <div className="service-heading">
          <div><span className="service-kicker">YOUR REQUESTS</span><h2>Service ticket history</h2></div>
          <span className="service-count">{tickets.length} tickets</span>
        </div>
        {ticketError && <p className="form-error" role="alert">{ticketError}</p>}
        <TicketQueue
          emptyMessage="You haven’t submitted a service request yet."
          renderTicket={(ticket, currentTime) => (
            <article className="ticket-card" key={ticket.id}>
              <div className="ticket-card-heading">
                <div><span className="ticket-number">Ticket #{ticket.id}</span><h3>{ticket.serviceName}</h3><TicketIndicators currentTime={currentTime} ticket={ticket} /></div>
                <span className={`status-pill status-${ticket.status.toLowerCase()}`}>{STATUS_LABELS[ticket.status]}</span>
              </div>
              <p>{ticket.requestDetails}</p>
              <div className="ticket-meta"><span>Created {formatDate(ticket.createdAt)}</span><span>{ticket.assignedName ? `Centrix manager: ${ticket.assignedName}` : ticket.externalResourceName ? "Vendor assigned; Centrix manager pending" : "Awaiting assignment"}</span></div>
              {ticket.status === "COMPLETED" && !ticket.customerConfirmedAt && (
                <div className="completion-choice">
                  <p><strong>Is the work complete?</strong></p>
                  <button className="small-button" onClick={() => setCompletionForm({ ticketId: ticket.id, action: "CONFIRMED" })} type="button">Confirm work & rate</button>
                  <button className="text-action" onClick={() => setCompletionForm({ ticketId: ticket.id, action: "REOPENED" })} type="button">Not resolved? Respond & reopen</button>
                </div>
              )}
              {ticket.customerConfirmedAt && (
                <div className="completion-confirmed">
                  <span>Completion confirmed · {ticket.customerRating}/5</span>
                  <small>{formatDate(ticket.customerConfirmedAt)}</small>
                </div>
              )}
              {ticket.latestCustomerFeedback?.action === "REOPENED" && (
                <p className="customer-feedback-note"><strong>Your reopen feedback:</strong> {ticket.latestCustomerFeedback.feedback}</p>
              )}
              <div className="ticket-conversation">
                <strong>Customer & employee updates</strong>
                <ConversationTimeline
                  customer
                  notes={conversations[ticket.id] ?? []}
                  onReply={(note) => setReplyingTo({ ticketId: ticket.id, note })}
                  ticketStatus={ticket.status}
                />
                {replyingTo?.ticketId === ticket.id && (
                  <CustomerReplyForm
                    onCancel={() => setReplyingTo(null)}
                    onSubmit={async (message) => {
                      await onCustomerReply(ticket.id, replyingTo.note.id, message);
                      setReplyingTo(null);
                      setTicketError("");
                    }}
                  />
                )}
              </div>
              {completionForm?.ticketId === ticket.id && (
                <CompletionDecisionForm
                  action={completionForm.action}
                  onCancel={() => setCompletionForm(null)}
                  onSubmit={async (decision) => {
                    await onCompletionDecision(ticket.id, decision);
                    setCompletionForm(null);
                  }}
                />
              )}
              {["OPEN", "IN_PROGRESS", "WAITING_FOR_USER_CONFIRMATION"].includes(ticket.status) && <button className="text-action cancel-ticket" onClick={async () => {
                try {
                  await onTicketStatusChanged(ticket.id, "CANCELED");
                  setTicketError("");
                } catch (statusError) {
                  setTicketError(statusError.message);
                }
              }} type="button">Cancel request</button>}
            </article>
          )}
          tickets={tickets}
        />
      </section>
      </div>
      <CustomerInvoices user={user} />
      {selectedService && (
        <TicketRequestForm
          service={selectedService}
          user={user}
          onClose={() => setSelectedService(null)}
          onCreated={onTicketCreated}
        />
      )}
    </>
  );
}

function EmployeeDashboard({ user }) {
  const [tickets, setTickets] = useState([]);
  const [conversations, setConversations] = useState({});
  const [attendance, setAttendance] = useState([]);
  const [expandedTicket, setExpandedTicket] = useState(null);
  const [notes, setNotes] = useState({});
  const [draftNotes, setDraftNotes] = useState({});
  const [pendingCustomerMessage, setPendingCustomerMessage] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function refresh() {
    const [ticketData, attendanceData] = await Promise.all([
      request("/api/employee/tickets", { token: user.token }),
      request("/api/employee/attendance/mine", { token: user.token }),
    ]);
    setTickets(ticketData);
    setAttendance(attendanceData);
    const conversationEntries = await Promise.all(ticketData.map(async (ticket) => [
      ticket.id,
      await request(`/api/employee/tickets/${ticket.id}/conversation`, { token: user.token }),
    ]));
    setConversations(Object.fromEntries(conversationEntries));
  }

  useEffect(() => {
    refresh().catch((loadError) => setError(loadError.message));
  }, [user.token]);

  useEffect(() => {
    if (!tickets.length) return undefined;
    let active = true;
    const refreshConversations = async () => {
      const latestTickets = await request("/api/employee/tickets", { token: user.token });
      const entries = await Promise.all(latestTickets.map(async (ticket) => [
        ticket.id,
        await request(`/api/employee/tickets/${ticket.id}/conversation`, { token: user.token }),
      ]));
      if (active) {
        const ticketsChanged = latestTickets.length !== tickets.length
          || latestTickets.some((ticket, index) => ticket.id !== tickets[index]?.id
            || ticket.status !== tickets[index]?.status
            || ticket.updatedAt !== tickets[index]?.updatedAt);
        if (ticketsChanged) setTickets(latestTickets);
        setConversations(Object.fromEntries(entries));
      }
    };
    const intervalId = window.setInterval(() => {
      refreshConversations().catch((loadError) => setError(loadError.message));
    }, 15000);
    return () => {
      active = false;
      window.clearInterval(intervalId);
    };
  }, [tickets, user.token]);

  async function clock(action) {
    setBusy(true);
    setError("");
    try {
      await request(`/api/employee/attendance/${action}`, { method: "POST", token: user.token });
      setAttendance(await request("/api/employee/attendance/mine", { token: user.token }));
    } catch (actionError) {
      setError(actionError.message);
    } finally {
      setBusy(false);
    }
  }

  async function updateStatus(ticketId, status, customerMessage) {
    try {
      const updated = await request(`/api/employee/tickets/${ticketId}/status`, {
        method: "PATCH",
        token: user.token,
        body: { status, ...(customerMessage ? { customerMessage } : {}) },
      });
      setTickets((current) => current.map((ticket) => ticket.id === ticketId ? updated : ticket));
      const conversation = await request(`/api/employee/tickets/${ticketId}/conversation`, { token: user.token });
      setConversations((current) => ({
        ...current,
        [ticketId]: conversation,
      }));
      setPendingCustomerMessage(null);
    } catch (actionError) {
      setError(actionError.message);
    }
  }

  async function toggleNotes(ticketId) {
    if (expandedTicket === ticketId) {
      setExpandedTicket(null);
      return;
    }
    setExpandedTicket(ticketId);
    try {
      const ticketNotes = await request(`/api/employee/tickets/${ticketId}/notes`, { token: user.token });
      setNotes((current) => ({ ...current, [ticketId]: ticketNotes }));
    } catch (actionError) {
      setError(actionError.message);
    }
  }

  async function addNote(ticketId, event) {
    event.preventDefault();
    const note = draftNotes[ticketId]?.trim();
    if (!note) return;
    try {
      const saved = await request(`/api/employee/tickets/${ticketId}/notes`, {
        method: "POST", token: user.token, body: { note },
      });
      setNotes((current) => ({ ...current, [ticketId]: [...(current[ticketId] ?? []), saved] }));
      setDraftNotes((current) => ({ ...current, [ticketId]: "" }));
    } catch (actionError) {
      setError(actionError.message);
    }
  }

  const activeShift = attendance.find((entry) => !entry.clockOutAt);
  const todayHours = attendance
    .filter((entry) => new Date(entry.clockInAt).toDateString() === new Date().toDateString())
    .reduce((sum, entry) => sum + entry.hours, 0);

  return (
    <section className="workspace-dashboard">
      <div className="workspace-title">
        <div><div className="card-eyebrow"><span className="eyebrow-dot" /> CENTRIX EMPLOYEE WORKSPACE</div><h1>Welcome, {user.name.split(" ")[0]}.</h1><p>Manage your assigned service tickets and attendance.</p></div>
        <button className="submit-button clock-button" disabled={busy} onClick={() => clock(activeShift ? "clock-out" : "clock-in")} type="button">{busy ? "Updating…" : activeShift ? "Clock out" : "Clock in"}</button>
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="metric-grid">
        <div className="metric-card"><span>Assigned tickets</span><strong>{tickets.length}</strong></div>
        <div className="metric-card"><span>Open tickets</span><strong>{tickets.filter((ticket) => !["COMPLETED", "REJECTED", "CANCELED"].includes(ticket.status)).length}</strong></div>
        <div className="metric-card"><span>Hours today</span><strong>{todayHours.toFixed(2)}</strong></div>
        <div className="metric-card"><span>Attendance</span><strong className="metric-word">{activeShift ? "Clocked in" : "Clocked out"}</strong></div>
      </div>
      <section className="ticket-section"><div className="service-heading"><div><span className="service-kicker">WORK QUEUE</span><h2>Assigned tickets</h2></div></div>
        <TicketQueue
          emptyMessage="No tickets assigned to you yet."
          renderTicket={(ticket, currentTime) => (
            <article className="ticket-card staff-ticket" key={ticket.id}>
              <div className="ticket-card-heading">
                <div><span className="ticket-number">Ticket #{ticket.id} · {ticket.propertyName}</span><h3>{ticket.serviceName}</h3><TicketIndicators currentTime={currentTime} ticket={ticket} /></div>
                <select aria-label={`Ticket ${ticket.id} status`} onChange={(event) => {
                  if (event.target.value === "WAITING_FOR_USER_CONFIRMATION") {
                    setPendingCustomerMessage(ticket.id);
                  } else {
                    setPendingCustomerMessage(null);
                    updateStatus(ticket.id, event.target.value);
                  }
                }} value={pendingCustomerMessage === ticket.id ? "WAITING_FOR_USER_CONFIRMATION" : ticket.status}>
                  {TICKET_STATUSES.map((status) => <option key={status} value={status}>{STATUS_LABELS[status]}</option>)}
                </select>
              </div>
              <p>{ticket.requestDetails}</p>
              <VendorDetails ticket={ticket} />
              {pendingCustomerMessage === ticket.id && <CustomerMessageForm
                onCancel={() => setPendingCustomerMessage(null)}
                onSubmit={(message) => updateStatus(ticket.id, "WAITING_FOR_USER_CONFIRMATION", message)}
              />}
              {ticket.latestCustomerFeedback?.feedback && <p className="customer-feedback-note"><strong>Customer feedback:</strong> {ticket.latestCustomerFeedback.feedback}</p>}
              <div className="ticket-meta"><span>{ticket.requesterName} · {ticket.requesterEmail} · {ticket.requesterPhone}</span><span>{ticket.propertyAddress}</span></div>
              <div className="ticket-conversation">
                <strong>Customer & employee updates</strong>
                <ConversationTimeline notes={conversations[ticket.id] ?? []} ticketStatus={ticket.status} />
              </div>
              <button className="text-action" onClick={() => toggleNotes(ticket.id)} type="button">{expandedTicket === ticket.id ? "Hide staff notes" : "View / add staff notes"}</button>
              {expandedTicket === ticket.id && <div className="notes-panel">
                {(notes[ticket.id] ?? []).map((note) => <div className="staff-note" key={note.id}><p>{note.note}</p><small>{note.authorName} · {formatDate(note.createdAt)}</small></div>)}
                <form className="note-form" onSubmit={(event) => addNote(ticket.id, event)}>
                  <textarea maxLength="5000" onChange={(event) => setDraftNotes((current) => ({ ...current, [ticket.id]: event.target.value }))} placeholder="Add an internal update..." required rows="2" value={draftNotes[ticket.id] ?? ""} />
                  <button className="small-button" type="submit">Add note</button>
                </form>
              </div>}
            </article>
          )}
          tickets={tickets}
        />
      </section>
    </section>
  );
}

function AdminBilling({ user }) {
  const [invoices, setInvoices] = useState([]);
  const [customers, setCustomers] = useState([]);
  const [ticketOptions, setTicketOptions] = useState([]);
  const [ticketLoading, setTicketLoading] = useState(false);
  const [paymentDetails, setPaymentDetails] = useState({ upiId: "", gpayPhone: "" });
  const [invoiceForm, setInvoiceForm] = useState({
    type: "CUSTOMER",
    customerId: "",
    ticketId: "",
    description: "",
    amount: "",
    dueDate: new Date().toISOString().slice(0, 10),
    vendorName: "",
    vendorPhone: "",
    vendorCompany: "",
    vendorAddress: "",
  });
  const [reviewNotes, setReviewNotes] = useState({});
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [loading, setLoading] = useState(true);

  async function refresh() {
    const [invoiceData, customerData, paymentData] = await Promise.all([
      request("/api/admin/invoices", { token: user.token }),
      request("/api/admin/invoices/customers", { token: user.token }),
      request("/api/admin/invoices/payment-details", { token: user.token }),
    ]);
    setInvoices(invoiceData);
    setCustomers(customerData);
    setPaymentDetails(paymentData);
  }

  useEffect(() => {
    let active = true;
    Promise.all([
      request("/api/admin/invoices", { token: user.token }),
      request("/api/admin/invoices/customers", { token: user.token }),
      request("/api/admin/invoices/payment-details", { token: user.token }),
    ]).then(([invoiceData, customerData, paymentData]) => {
      if (active) {
        setInvoices(invoiceData);
        setCustomers(customerData);
        setPaymentDetails(paymentData);
      }
    }).catch((loadError) => {
      if (active) setError(loadError.message);
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => { active = false; };
  }, [user.token]);

  useEffect(() => {
    if (!invoiceForm.customerId) {
      setTicketOptions([]);
      setTicketLoading(false);
      return undefined;
    }
    let active = true;
    setTicketOptions([]);
    setTicketLoading(true);
    request(`/api/admin/invoices/customers/${invoiceForm.customerId}/tickets`, { token: user.token })
      .then((ticketsForCustomer) => {
        if (active) setTicketOptions(ticketsForCustomer);
      })
      .catch((loadError) => {
        if (active) setError(loadError.message);
      })
      .finally(() => {
        if (active) setTicketLoading(false);
      });
    return () => { active = false; };
  }, [user.token, invoiceForm.customerId]);

  function updateForm(field, value) {
    setInvoiceForm((current) => ({ ...current, [field]: value }));
  }

  async function createInvoice(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const invoice = {
      type: invoiceForm.type,
      customerId: invoiceForm.type === "CUSTOMER" ? Number(invoiceForm.customerId) : null,
      ticketId: invoiceForm.type === "CUSTOMER" && invoiceForm.ticketId ? Number(invoiceForm.ticketId) : null,
      description: invoiceForm.description.trim(),
      amount: Number(invoiceForm.amount),
      dueDate: invoiceForm.dueDate,
      vendorName: invoiceForm.type === "VENDOR" ? invoiceForm.vendorName.trim() : null,
      vendorPhone: invoiceForm.type === "VENDOR" ? invoiceForm.vendorPhone.trim() : null,
      vendorCompany: invoiceForm.type === "VENDOR" ? invoiceForm.vendorCompany.trim() || null : null,
      vendorAddress: invoiceForm.type === "VENDOR" ? invoiceForm.vendorAddress.trim() || null : null,
    };
    const formData = new FormData();
    formData.append("invoice", new Blob([JSON.stringify(invoice)], { type: "application/json" }));
    const document = form.elements.document.files[0];
    if (document) formData.append("document", document);
    setError("");
    setSuccess("");
    try {
      await uploadRequest("/api/admin/invoices", user.token, formData);
      form.reset();
      setInvoiceForm({
        type: invoiceForm.type,
        customerId: "",
        ticketId: "",
        description: "",
        amount: "",
        dueDate: new Date().toISOString().slice(0, 10),
        vendorName: "",
        vendorPhone: "",
        vendorCompany: "",
        vendorAddress: "",
      });
      await refresh();
      setSuccess("Invoice created successfully.");
    } catch (createError) {
      setError(createError.message);
    }
  }

  async function savePaymentDetails(event) {
    event.preventDefault();
    setError("");
    setSuccess("");
    try {
      const saved = await request("/api/admin/invoices/payment-details", {
        method: "PUT",
        token: user.token,
        body: { upiId: paymentDetails.upiId, gpayPhone: paymentDetails.gpayPhone },
      });
      setPaymentDetails(saved);
      setSuccess("Customer payment instructions updated.");
    } catch (saveError) {
      setError(saveError.message);
    }
  }

  async function reviewPayment(invoice, approved) {
    setError("");
    setSuccess("");
    try {
      await request(`/api/admin/invoices/${invoice.id}/review-payment`, {
        method: "POST",
        token: user.token,
        body: { approved, note: reviewNotes[invoice.id]?.trim() || null },
      });
      await refresh();
      setSuccess(approved ? "Customer payment marked as paid." : "Payment proof rejected; the customer can submit a new proof.");
    } catch (reviewError) {
      setError(reviewError.message);
    }
  }

  async function markVendorPaid(invoiceId, event) {
    event.preventDefault();
    const form = event.currentTarget;
    const formData = new FormData();
    const proof = form.elements.paymentProof.files[0];
    if (proof) formData.append("paymentProof", proof);
    setError("");
    setSuccess("");
    try {
      await uploadRequest(`/api/admin/invoices/${invoiceId}/mark-paid`, user.token, formData);
      form.reset();
      await refresh();
      setSuccess("Vendor invoice marked as paid.");
    } catch (markError) {
      setError(markError.message);
    }
  }

  async function download(invoice, documentItem) {
    try {
      await downloadInvoiceDocument(
        `/api/admin/invoices/${invoice.id}/documents/${documentItem.id}`,
        user.token,
        documentItem.originalFilename,
      );
    } catch (downloadError) {
      setError(downloadError.message);
    }
  }

  return (
    <section className="ticket-section invoice-section admin-billing">
      <div className="service-heading">
        <div><span className="service-kicker">FINANCE · ADMIN ONLY</span><h2>Invoices & vendor bills</h2><p>Create customer invoices, review payment proof, and record vendor payments.</p></div>
      </div>
      {error && <p className="form-error" role="alert">{error}</p>}
      {success && <p className="form-success" role="status">{success}</p>}
      <div className="billing-settings">
        <div><h3>Customer payment instructions</h3><p>These details are shown only on customer invoices.</p></div>
        <form className="billing-settings-form" onSubmit={savePaymentDetails}>
          <label>UPI ID
            <input maxLength="120" onChange={(event) => setPaymentDetails((current) => ({ ...current, upiId: event.target.value }))} placeholder="payments@exampleupi" value={paymentDetails.upiId ?? ""} />
          </label>
          <label>Google Pay phone
            <input maxLength="30" onChange={(event) => setPaymentDetails((current) => ({ ...current, gpayPhone: event.target.value }))} placeholder="Phone number linked to GPay" type="tel" value={paymentDetails.gpayPhone ?? ""} />
          </label>
          <button className="small-button" type="submit">Save payment details</button>
        </form>
      </div>
      <form className="invoice-create-form" onSubmit={createInvoice}>
        <h3>Create an invoice</h3>
        <div className="invoice-form-grid">
          <label>Invoice type
            <select onChange={(event) => updateForm("type", event.target.value)} value={invoiceForm.type}>
              <option value="CUSTOMER">Customer charge</option>
              <option value="VENDOR">Vendor bill</option>
            </select>
          </label>
          {invoiceForm.type === "CUSTOMER" ? <>
            <label>Customer
              <select onChange={(event) => {
                const customerId = event.target.value;
                setTicketOptions([]);
                setTicketLoading(Boolean(customerId));
                setInvoiceForm((current) => ({ ...current, customerId, ticketId: "" }));
              }} required value={invoiceForm.customerId}>
                <option value="">Choose customer…</option>
                {customers.map((customer) => <option key={customer.id} value={customer.id}>{customer.name} · {customer.propertyName || customer.email}</option>)}
              </select>
            </label>
            <label>Related ticket <span>(required)</span>
              <select onChange={(event) => updateForm("ticketId", event.target.value)} required value={invoiceForm.ticketId}>
                <option value="">{ticketLoading ? "Loading tickets…" : "Choose service ticket…"}</option>
                {ticketOptions.map((ticket) => <option key={ticket.id} value={ticket.id}>Ticket #{ticket.id} · {ticket.serviceName} · {ticket.status.replaceAll("_", " ")}</option>)}
              </select>
            </label>
            {invoiceForm.customerId && !ticketLoading && ticketOptions.length === 0 && <p className="invoice-form-hint">This customer has no tickets yet. Create a service request before invoicing.</p>}
          </> : <>
            <label>Vendor name
              <input maxLength="120" onChange={(event) => updateForm("vendorName", event.target.value)} required value={invoiceForm.vendorName} />
            </label>
            <label>Vendor phone
              <input maxLength="30" onChange={(event) => updateForm("vendorPhone", event.target.value)} required type="tel" value={invoiceForm.vendorPhone} />
            </label>
            <label>Company <span>(optional)</span>
              <input maxLength="120" onChange={(event) => updateForm("vendorCompany", event.target.value)} value={invoiceForm.vendorCompany} />
            </label>
            <label>Vendor address <span>(optional)</span>
              <input maxLength="500" onChange={(event) => updateForm("vendorAddress", event.target.value)} value={invoiceForm.vendorAddress} />
            </label>
          </>}
          <label>Service / invoice details
            <textarea maxLength="1000" onChange={(event) => updateForm("description", event.target.value)} required rows="3" value={invoiceForm.description} />
          </label>
          <label>Amount (INR)
            <input min="0.01" onChange={(event) => updateForm("amount", event.target.value)} required step="0.01" type="number" value={invoiceForm.amount} />
          </label>
          <label>Due date
            <input onChange={(event) => updateForm("dueDate", event.target.value)} required type="date" value={invoiceForm.dueDate} />
          </label>
          <label>Invoice image or PDF <span>(optional, max 10 MB)</span>
            <input accept=".pdf,.png,.jpg,.jpeg,.webp,application/pdf,image/png,image/jpeg,image/webp" name="document" type="file" />
          </label>
        </div>
        <button className="small-button" type="submit">Create invoice</button>
      </form>
      <div className="invoice-list-heading"><h3>All invoices</h3><span>{invoices.length} total</span></div>
      {loading ? <p className="empty-state">Loading invoices…</p> : invoices.length === 0 ? (
        <p className="empty-state">No invoices have been created.</p>
      ) : (
        <div className="invoice-list">
          {invoices.map((invoice) => (
            <article className="invoice-card" key={invoice.id}>
              <div className="invoice-card-heading">
                <div><span className="ticket-number">{invoice.invoiceNumber} · {invoice.type === "CUSTOMER" ? "Customer invoice" : "Vendor bill"}</span><h3>{invoice.description}</h3></div>
                <span className={`invoice-status invoice-status-${invoice.status.toLowerCase()}`}>{invoice.status.replaceAll("_", " ")}</span>
              </div>
              <div className="invoice-summary">
                <strong>{formatCurrency(invoice.amount, invoice.currency)}</strong>
                <span>Due {invoice.dueDate}</span>
                {invoice.type === "CUSTOMER" ? (
                  <span>{invoice.customerName} · {invoice.customerEmail} · {invoice.propertyName || "Property not listed"}</span>
                ) : (
                  <span>{invoice.vendorName} · {invoice.vendorPhone}{invoice.vendorCompany ? ` · ${invoice.vendorCompany}` : ""}</span>
                )}
                {invoice.ticketId && <span>Ticket #{invoice.ticketId}{invoice.ticketService ? ` · ${invoice.ticketService}` : ""}</span>}
              </div>
              {invoice.adminNote && <p className="invoice-note"><strong>Payment review note:</strong> {invoice.adminNote}</p>}
              {invoice.paymentReference && <p className="invoice-note"><strong>Customer reference:</strong> {invoice.paymentReference}</p>}
              <div className="invoice-documents">
                <strong>Documents</strong>
                {invoice.documents.length === 0 ? <small>No documents attached.</small> : invoice.documents.map((documentItem) => (
                  <button className="text-action" key={documentItem.id} onClick={() => download(invoice, documentItem)} type="button">
                    {documentItem.type.replaceAll("_", " ")} · {documentItem.originalFilename}
                  </button>
                ))}
              </div>
              {invoice.status === "PAYMENT_REVIEW" && (
                <div className="invoice-review-actions">
                  <label>Review note
                    <textarea maxLength="1000" onChange={(event) => setReviewNotes((current) => ({ ...current, [invoice.id]: event.target.value }))} placeholder="Required if rejecting payment proof" rows="2" value={reviewNotes[invoice.id] ?? ""} />
                  </label>
                  <button className="small-button" onClick={() => reviewPayment(invoice, true)} type="button">Approve payment</button>
                  <button className="small-button danger-button" onClick={() => reviewPayment(invoice, false)} type="button">Reject proof</button>
                </div>
              )}
              {invoice.type === "VENDOR" && invoice.status === "AWAITING_PAYMENT" && (
                <form className="vendor-payment-form" onSubmit={(event) => markVendorPaid(invoice.id, event)}>
                  <label>Payment confirmation <span>(optional)</span>
                    <input accept=".pdf,.png,.jpg,.jpeg,.webp,application/pdf,image/png,image/jpeg,image/webp" name="paymentProof" type="file" />
                  </label>
                  <button className="small-button" type="submit">Record vendor payment</button>
                </form>
              )}
              {invoice.status === "PAID" && <p className="payment-review-message">Paid{invoice.paidAt ? ` · ${formatDate(invoice.paidAt)}` : ""}</p>}
              <small className="invoice-audit">Created by {invoice.createdByName} · Updated by {invoice.updatedByName || "—"} · {formatDate(invoice.updatedAt)}</small>
            </article>
          ))}
        </div>
      )}
    </section>
  );
}

function AdminDashboard({ user }) {
  const [dashboard, setDashboard] = useState(null);
  const [tickets, setTickets] = useState([]);
  const [conversations, setConversations] = useState({});
  const [employees, setEmployees] = useState([]);
  const [attendance, setAttendance] = useState([]);
  const [notifications, setNotifications] = useState([]);
  const [externalForms, setExternalForms] = useState({});
  const [expandedTicket, setExpandedTicket] = useState(null);
  const [ticketNotes, setTicketNotes] = useState({});
  const [draftNotes, setDraftNotes] = useState({});
  const [pendingCustomerMessage, setPendingCustomerMessage] = useState(null);
  const [error, setError] = useState("");

  async function refresh() {
    const [summary, ticketData, employeeData, attendanceData, notificationData] = await Promise.all([
      request("/api/admin/dashboard", { token: user.token }),
      request("/api/admin/tickets", { token: user.token }),
      request("/api/admin/employees", { token: user.token }),
      request("/api/admin/attendance", { token: user.token }),
      request("/api/admin/notifications", { token: user.token }),
    ]);
    setDashboard(summary);
    setTickets(ticketData);
    const conversationEntries = await Promise.all(ticketData.map(async (ticket) => [
      ticket.id,
      await request(`/api/admin/tickets/${ticket.id}/conversation`, { token: user.token }),
    ]));
    setConversations(Object.fromEntries(conversationEntries));
    setEmployees(employeeData);
    setAttendance(attendanceData);
    setNotifications(notificationData);
  }

  useEffect(() => {
    refresh().catch((loadError) => setError(loadError.message));
  }, [user.token]);

  async function act(path, options = {}) {
    setError("");
    try {
      await request(path, { ...options, token: user.token });
      await refresh();
      return true;
    } catch (actionError) {
      setError(actionError.message);
      return false;
    }
  }

  async function changeStatus(ticketId, status, customerMessage) {
    const updated = await act(`/api/admin/tickets/${ticketId}/status`, {
      method: "PATCH",
      body: { status, ...(customerMessage ? { customerMessage } : {}) },
    });
    if (updated) setPendingCustomerMessage(null);
  }

  async function assignEmployee(ticketId, employeeId) {
    if (employeeId) await act(`/api/admin/tickets/${ticketId}/assign`, { method: "POST", body: { employeeId: Number(employeeId) } });
  }

  async function assignExternal(ticketId, event) {
    event.preventDefault();
    const resource = externalForms[ticketId] ?? {};
    const saved = await act(`/api/admin/tickets/${ticketId}/external-assignee`, {
      method: "POST",
      body: {
        name: resource.name,
        phoneNumber: resource.phoneNumber,
        employeeId: Number(resource.employeeId),
        company: resource.company?.trim() || null,
        address: resource.address?.trim() || null,
      },
    });
    if (saved) setExternalForms((current) => ({ ...current, [ticketId]: { ...current[ticketId], open: false } }));
  }

  async function toggleTicketNotes(ticketId) {
    if (expandedTicket === ticketId) {
      setExpandedTicket(null);
      return;
    }
    setExpandedTicket(ticketId);
    try {
      const savedNotes = await request(`/api/admin/tickets/${ticketId}/notes`, { token: user.token });
      setTicketNotes((current) => ({ ...current, [ticketId]: savedNotes }));
    } catch (actionError) {
      setError(actionError.message);
    }
  }

  async function addTicketNote(ticketId, event) {
    event.preventDefault();
    const note = draftNotes[ticketId]?.trim();
    if (!note) return;
    try {
      const saved = await request(`/api/admin/tickets/${ticketId}/notes`, {
        method: "POST", token: user.token, body: { note },
      });
      setTicketNotes((current) => ({ ...current, [ticketId]: [...(current[ticketId] ?? []), saved] }));
      setDraftNotes((current) => ({ ...current, [ticketId]: "" }));
    } catch (actionError) {
      setError(actionError.message);
    }
  }

  const approvedEmployees = employees.filter((employee) => employee.role === "EMPLOYEE" && employee.accountStatus === "APPROVED");
  const renderTicket = (ticket, currentTime) => {
    return (
      <article className="ticket-card admin-ticket" key={ticket.id}>
        <div className="ticket-card-heading"><div><span className="ticket-number">Ticket #{ticket.id} · {ticket.propertyName}</span><h3>{ticket.serviceName}</h3>
          <TicketIndicators currentTime={currentTime} ticket={ticket} />
        </div>
          <select aria-label={`Ticket ${ticket.id} status`} onChange={(event) => {
            if (event.target.value === "WAITING_FOR_USER_CONFIRMATION") {
              setPendingCustomerMessage(ticket.id);
            } else {
              setPendingCustomerMessage(null);
              changeStatus(ticket.id, event.target.value);
            }
          }} value={pendingCustomerMessage === ticket.id ? "WAITING_FOR_USER_CONFIRMATION" : ticket.status}>
            {TICKET_STATUSES.map((status) => <option key={status} value={status}>{STATUS_LABELS[status]}</option>)}
          </select>
        </div>
        <p>{ticket.requestDetails}</p>
        <VendorDetails ticket={ticket} />
        {pendingCustomerMessage === ticket.id && <CustomerMessageForm
          onCancel={() => setPendingCustomerMessage(null)}
          onSubmit={(message) => changeStatus(ticket.id, "WAITING_FOR_USER_CONFIRMATION", message)}
        />}
        {ticket.latestCustomerFeedback?.feedback && <p className="customer-feedback-note"><strong>Customer feedback:</strong> {ticket.latestCustomerFeedback.feedback}</p>}
        <div className="ticket-conversation">
          <strong>Customer & employee updates</strong>
          <ConversationTimeline notes={conversations[ticket.id] ?? []} ticketStatus={ticket.status} />
        </div>
        <div className="ticket-meta"><span>Property: {ticket.propertyAddress}</span><span>Requester: {ticket.requesterName} · {ticket.requesterEmail} · {ticket.requesterPhone}</span><span>Created {formatDate(ticket.createdAt)}</span></div>
        <div className="assignment-row">
          <label>Internal ticket manager
            <select onChange={(event) => assignEmployee(ticket.id, event.target.value)} value={ticket.assignedEmployeeId ?? ""}>
              <option value="">Choose employee…</option>
              {approvedEmployees.map((employee) => <option key={employee.id} value={employee.id}>{employee.name} · {employee.email}</option>)}
            </select>
          </label>
          <button className="small-button" onClick={() => setExternalForms((current) => {
            const existing = current[ticket.id] ?? {};
            return {
              ...current,
              [ticket.id]: {
                ...existing,
                open: !existing.open,
                employeeId: existing.employeeId ?? String(ticket.assignedEmployeeId ?? ""),
                name: existing.name ?? ticket.externalResourceName ?? "",
                phoneNumber: existing.phoneNumber ?? ticket.externalResourcePhone ?? "",
                company: existing.company ?? ticket.externalResourceCompany ?? "",
                address: existing.address ?? ticket.externalResourceAddress ?? "",
              },
            };
          })} type="button">{ticket.externalResourceName ? "Edit external vendor" : "Assign external vendor"}</button>
          {ticket.assignedName && <span className="assigned-label">Managed by: {ticket.assignedName} ({ticket.assignedEmail})</span>}
        </div>
        {externalForms[ticket.id]?.open && <form className="external-assignee-form" onSubmit={(event) => assignExternal(ticket.id, event)}>
          <label>Internal employee managing this ticket
            <select aria-label="Internal employee managing this ticket" onChange={(event) => setExternalForms((current) => ({ ...current, [ticket.id]: { ...current[ticket.id], employeeId: event.target.value } }))} required value={externalForms[ticket.id]?.employeeId ?? ""}>
              <option value="">Choose approved employee…</option>
              {approvedEmployees.map((employee) => <option key={employee.id} value={employee.id}>{employee.name} · {employee.email}</option>)}
            </select>
          </label>
          <label>Vendor name
            <input aria-label="Vendor name" maxLength="120" onChange={(event) => setExternalForms((current) => ({ ...current, [ticket.id]: { ...current[ticket.id], name: event.target.value } }))} placeholder="Vendor contact name" required value={externalForms[ticket.id]?.name ?? ""} />
          </label>
          <label>Contact number
            <input aria-label="Vendor contact number" maxLength="30" onChange={(event) => setExternalForms((current) => ({ ...current, [ticket.id]: { ...current[ticket.id], phoneNumber: event.target.value } }))} placeholder="Phone number" required type="tel" value={externalForms[ticket.id]?.phoneNumber ?? ""} />
          </label>
          <label>Company <span>(optional)</span>
            <input aria-label="Vendor company" maxLength="120" onChange={(event) => setExternalForms((current) => ({ ...current, [ticket.id]: { ...current[ticket.id], company: event.target.value } }))} placeholder="Company name" value={externalForms[ticket.id]?.company ?? ""} />
          </label>
          <label>Address <span>(optional)</span>
            <textarea aria-label="Vendor address" maxLength="500" onChange={(event) => setExternalForms((current) => ({ ...current, [ticket.id]: { ...current[ticket.id], address: event.target.value } }))} placeholder="Vendor address" rows="2" value={externalForms[ticket.id]?.address ?? ""} />
          </label>
          <button className="small-button" type="submit">Save assignment</button>
        </form>}
        <button className="text-action" onClick={() => toggleTicketNotes(ticket.id)} type="button">{expandedTicket === ticket.id ? "Hide staff notes" : "View / add staff notes"}</button>
        {expandedTicket === ticket.id && <div className="notes-panel">
          {(ticketNotes[ticket.id] ?? []).map((note) => <div className="staff-note" key={note.id}><p>{note.note}</p><small>{note.authorName} · {formatDate(note.createdAt)}</small></div>)}
          <form className="note-form" onSubmit={(event) => addTicketNote(ticket.id, event)}>
            <textarea maxLength="5000" onChange={(event) => setDraftNotes((current) => ({ ...current, [ticket.id]: event.target.value }))} placeholder="Add an internal update..." required rows="2" value={draftNotes[ticket.id] ?? ""} />
            <button className="small-button" type="submit">Add note</button>
          </form>
        </div>}
      </article>
    );
  };
  return (
    <section className="workspace-dashboard">
      <div className="workspace-title"><div><div className="card-eyebrow"><span className="eyebrow-dot" /> CENTRIX ADMINISTRATION</div><h1>Operations overview</h1><p>Manage service requests, employees, assignments, and attendance.</p></div></div>
      {error && <p className="form-error" role="alert">{error}</p>}
      {dashboard && <div className="metric-grid">
        <div className="metric-card"><span>Total tickets</span><strong>{dashboard.totalTickets}</strong></div>
        {TICKET_STATUSES.map((status) => <div className="metric-card" key={status}><span>{STATUS_LABELS[status]}</span><strong>{dashboard.ticketCounts[status] ?? 0}</strong></div>)}
        <div className="metric-card"><span>Pending employee approvals</span><strong>{dashboard.pendingEmployeeApprovals}</strong></div>
      </div>}
      <section className="ticket-section">
        <div className="service-heading"><div><span className="service-kicker">ALL PROPERTIES</span><h2>Service tickets</h2></div></div>
        <TicketQueue
          emptyMessage="No tickets have been submitted."
          renderTicket={renderTicket}
          tickets={tickets}
        />
      </section>
      <section className="admin-lower-grid">
        <div className="ticket-section">
          <div className="service-heading"><div><span className="service-kicker">TEAM ACCESS</span><h2>Employee approvals & roles</h2></div></div>
          {employees.map((employee) => <article className="employee-row" key={employee.id}>
            <div><strong>{employee.name}</strong><small>{employee.email} · {employee.phoneNumber ?? "No phone"} · {employee.role}</small><small>{employee.accountStatus} · Last login {formatDate(employee.lastLoginAt)}</small></div>
            {employee.role === "EMPLOYEE" && employee.accountStatus === "PENDING" ? <div className="employee-actions">
              <button className="small-button" onClick={() => act(`/api/admin/employees/${employee.id}/approve`, { method: "POST" })} type="button">Approve</button>
              <button className="small-button danger-button" onClick={() => act(`/api/admin/employees/${employee.id}/reject`, { method: "POST" })} type="button">Reject</button>
            </div> : employee.role === "EMPLOYEE" || employee.role === "ADMIN" ? <select aria-label={`Role for ${employee.name}`} onChange={(event) => act(`/api/admin/employees/${employee.id}/role`, { method: "PUT", body: { role: event.target.value } })} value={employee.role}>
              <option value="EMPLOYEE">Employee</option><option value="ADMIN">Admin</option><option value="SUPER_ADMIN">Super admin</option>
            </select> : <span className="account-type-badge">{employee.role}</span>}
          </article>)}
        </div>
        <div className="ticket-section">
          <div className="service-heading"><div><span className="service-kicker">ATTENDANCE</span><h2>Team hours</h2></div></div>
          {attendance.length === 0 ? <p className="empty-state">No employee attendance has been recorded.</p> : attendance.map((employee) => <article className="employee-row" key={employee.employeeId}>
            <div><strong>{employee.name}</strong><small>{employee.email}</small><small>{employee.clockedIn ? "Currently clocked in" : "Not clocked in"}</small></div>
            <div className="hours-summary"><strong>{employee.todayHours}h</strong><small>today · {employee.totalHours}h total</small></div>
          </article>)}
        </div>
      </section>
      <AdminBilling user={user} />
      <section className="ticket-section">
        <div className="service-heading"><div><span className="service-kicker">EMAIL ALERTS</span><h2>Notification outbox</h2><p>Ticket emails and their delivery status. They stay pending while email is not configured.</p></div></div>
        {notifications.slice(0, 10).map((notification) => <article className="employee-row notification-row" key={notification.id}>
          <div><strong>{notification.subject}</strong><small>Ticket #{notification.ticketId} → {notification.recipientEmail}</small><small>{notification.deliveryStatus} · {formatDate(notification.createdAt)}</small>{notification.lastError && <small>Attempts: {notification.attemptCount}. {notification.lastError}</small>}</div>
        </article>)}
      </section>
    </section>
  );
}

export default function App() {
  const [session, setSession] = useState(() => {
    try {
      return JSON.parse(localStorage.getItem("goodspace-session") ?? "null");
    } catch {
      return null;
    }
  });
  const [user, setUser] = useState(null);
  const [tickets, setTickets] = useState([]);
  const [loading, setLoading] = useState(Boolean(session?.token));

  useEffect(() => {
    if (!session?.token) {
      setLoading(false);
      return;
    }
    request("/api/users/me", { token: session.token })
      .then(async (profile) => {
        const signedInUser = { ...profile, token: session.token };
        setUser(signedInUser);
        if (profile.role === "CUSTOMER") {
          try {
            setTickets(await request("/api/tickets/mine", { token: session.token }));
          } catch {
            setTickets([]);
          }
        }
      })
      .catch(() => {
        localStorage.removeItem("goodspace-session");
        setSession(null);
        setUser(null);
      })
      .finally(() => setLoading(false));
  }, [session?.token]);

  function signIn(result) {
    const newSession = { token: result.token };
    localStorage.setItem("goodspace-session", JSON.stringify(newSession));
    setSession(newSession);
    setUser({ ...result, token: newSession.token });
    setTickets([]);
  }

  function signOut() {
    localStorage.removeItem("goodspace-session");
    setSession(null);
    setUser(null);
    setTickets([]);
  }

  async function savePropertyDetails(propertyDetails) {
    const profile = await request("/api/users/me/property-details", {
      method: "PUT",
      token: session.token,
      body: propertyDetails,
    });
    setUser({ ...profile, token: session.token });
  }

  function addTicket(ticket) {
    setTickets((current) => [ticket, ...current]);
  }

  async function updateCustomerTicketStatus(ticketId, status) {
    const updated = await request(`/api/tickets/${ticketId}/status`, {
      method: "PATCH",
      token: session.token,
      body: { status },
    });
    setTickets((current) => current.map((ticket) => ticket.id === ticketId ? updated : ticket));
  }

  async function submitCompletionDecision(ticketId, decision) {
    const updated = await request(`/api/tickets/${ticketId}/completion`, {
      method: "POST",
      token: session.token,
      body: decision,
    });
    setTickets((current) => current.map((ticket) => ticket.id === ticketId ? updated : ticket));
  }

  async function submitCustomerReply(ticketId, replyToNoteId, note) {
    const updated = await request(`/api/tickets/${ticketId}/conversation`, {
      method: "POST",
      token: session.token,
      body: { replyToNoteId, note },
    });
    setTickets((current) => current.map((ticket) => ticket.id === ticketId ? updated : ticket));
  }

  const isPendingEmployee = user?.role === "EMPLOYEE" && user?.accountStatus === "PENDING";

  return (
    <main className="page-shell">
      <header className="topbar">
        <Brand />
        <span className="topbar-note">{user ? (ACCOUNT_TYPES[user.accountType] ?? "Property services") : "Building care, made simple"} <span aria-hidden="true">✳</span></span>
        {user && <button className="header-signout" onClick={signOut} type="button">Sign out <span aria-hidden="true">↗</span></button>}
      </header>
      {loading ? (
        <div className="loading-card page-loading" role="status">Getting your services ready…</div>
      ) : user ? (
        <div className="dashboard-content">
          {isPendingEmployee ? (
            <section className="auth-card pending-card">
              <div className="card-eyebrow"><span className="eyebrow-dot" /> EMPLOYEE ACCESS REQUESTED</div>
              <h1>Thanks, {user.name.split(" ")[0]}.</h1>
              <p className="form-intro">Your Centrix employee account is awaiting admin approval. You’ll be able to access assigned tickets and attendance after approval.</p>
            </section>
          ) : user.role === "ADMIN" || user.role === "SUPER_ADMIN" ? (
            <AdminDashboard user={user} />
          ) : user.role === "EMPLOYEE" ? (
            <EmployeeDashboard user={user} />
          ) : user.accountType && user.propertyName && user.propertyAddress ? (
            <CustomerDashboard
              user={user}
              tickets={tickets}
              onTicketCreated={addTicket}
              onTicketStatusChanged={updateCustomerTicketStatus}
              onCompletionDecision={submitCompletionDecision}
              onCustomerReply={submitCustomerReply}
            />
          ) : (
            <AccountTypeSetup onSave={savePropertyDetails} />
          )}
          <Footer />
        </div>
      ) : (
        <>
          <div className="main-grid">
            <section className="story-panel" aria-label="Centrix building maintenance services">
              <div className="story-copy">
                <div className="story-label"><span /> CORPORATE & COMMUNITY MAINTENANCE</div>
                <h2>Better care<br />for every <em>space.</em></h2>
                <p>Dependable maintenance for corporate buildings and gated communities—keeping shared spaces safe, welcoming, and running smoothly.</p>
              </div>
              <div className="illustration" aria-hidden="true">
                <div className="sun-halo" />
                <div className="sun" />
                <div className="cloud cloud-left" /><div className="cloud cloud-right" />
                <div className="hill hill-back" /><div className="hill hill-front" />
                <div className="flower flower-one"><i /><b /></div>
                <div className="flower flower-two"><i /><b /></div>
                <div className="flower flower-three"><i /><b /></div>
                <div className="tiny-spark spark-one">✳</div><div className="tiny-spark spark-two">✳</div>
                <div className="floating-note"><span>✦</span> Care for every corner</div>
              </div>
              <div className="story-footer"><span>BUILDING CARE YOU CAN COUNT ON</span><span>01 — 01</span></div>
            </section>
            <div className="form-column">
              <AuthForm onAuthenticated={signIn} />
              <Footer />
            </div>
          </div>
        </>
      )}
    </main>
  );
}
