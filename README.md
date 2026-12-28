# Centrix

Centrix provides corporate building and gated-community maintenance services. This project contains its React account portal and Java 21 / Spring Boot API backed by PostgreSQL.

## Requirements

- Node.js 20.19+ or 22.12+
- Java 21
- Maven 3.9+
- PostgreSQL 16 or later

## Install local PostgreSQL and configure the API

1. Download and install PostgreSQL for Windows from [postgresql.org/download/windows](https://www.postgresql.org/download/windows/). Set and remember the `postgres` superuser password during setup. pgAdmin is included with the installer.
2. In pgAdmin, connect to your local server and create a database named `goodspace` (right-click **Databases → Create → Database**). This existing database name is retained; changing the brand does not rename or migrate local data. Alternatively, use `psql`:

   ```powershell
   createdb -U postgres goodspace
   ```

3. Copy the local configuration template and put the PostgreSQL password you chose during installation in the local copy. The local file is ignored by Git and should not be committed:

   ```powershell
   Copy-Item server\src\main\resources\application-local.example.yml server\src\main\resources\application-local.yml
   ```

Edit `server\src\main\resources\application-local.yml` and replace `replace-with-your-local-postgres-password`. The app connects to `jdbc:postgresql://localhost:5432/goodspace` by default and creates the `users` table automatically.

With the default `local` profile, the JWT signing key is generated lazily the first time a token is created or verified. It stays in memory for that run, so existing tokens become invalid when you restart the backend. For other profiles, set a stable `JWT_SECRET` environment variable of at least 32 bytes.

Flyway applies database migrations at startup. Existing account types are converted to `R` (residential community) or `C` (corporate); accounts predating property details are prompted to complete them after login.

## Employees and first administrator

Employees can register using **Create account → Centrix employee**. Employee registrations remain pending and cannot access staff tools until an administrator approves them. Customers continue to register with their property type, name, and address, and a customer account can never be made an admin or super admin.

To bootstrap the first admin without a hard-coded password:

1. Register using **Create account → Centrix employee**, because only employee accounts can become super admins. Use an email address you control and a password you choose. Notifications for this account go to that address.
2. In pgAdmin Query Tool, connected to the `goodspace` database, open [create-first-admin.sql](server/src/main/resources/db/manual/create-first-admin.sql), put that email address between the quotes after `admin_email TEXT :=`, and run it. Don't commit the edited file.
3. Sign in with that address. The account now has the `SUPER_ADMIN` role and can approve employee signups, assign roles, manage tickets, and see attendance.

## Ticket and notification behavior

Customers can open service-specific tickets from their service directory. Employees see only tickets assigned to them; staff notes are stored separately and only staff/admin APIs expose them. Employees clock in and out to record attendance periods. Admin dashboards show ticket counts and employee hours. Customer, employee, and admin ticket queues share the same behavior: completed tickets are collapsed by default, open/in-progress tickets are prioritized by service priority and age, and displayed age refreshes every minute. Electrical, HVAC/AC, plumbing, lifts, fire systems, and generators are high priority; network/security and water/pump services are medium priority.

Ticket events create email notifications in the `notification_outbox` table. A background sender emails these rows once SMTP is configured (see [Ticket emails](#ticket-emails)); until then they stay `PENDING` and nothing is sent. External vendors are contact-only and do not receive Centrix login access. Vendor assignments require an approved internal employee and store vendor name and phone, with optional company and address. Migration V11 adds the optional vendor company and address fields.

Ticket statuses are `OPEN`, `IN_PROGRESS`, `WAITING_FOR_USER_CONFIRMATION`, `COMPLETED`, `REJECTED`, and `CANCELED`. Flyway creates the ticket, staff-note, attendance, and notification-outbox tables automatically on startup.
When a ticket is completed, the customer can confirm and rate it (1–5), or reopen the same ticket with feedback. Feedback decisions are timestamped in `ticket_customer_feedback`; the latest rating and confirmation time are also stored on the ticket. Migration V7 aligns the PostgreSQL rating column types with the Java model.
Employees and admins must provide a customer-visible update when moving a ticket to `WAITING_FOR_USER_CONFIRMATION`. Customers can respond beside that update; the response and update appear in a shared, time-ordered conversation with author and status-at-entry audit fields. A customer response changes the ticket back to `IN_PROGRESS`, and the employee workspace refreshes ticket conversations every 15 seconds. These shared updates are separate from private staff notes. Migration V9 adds the conversation metadata and backfills existing customer-visible ticket updates. Migration V10 exposes the latest staff note as the response prompt for waiting tickets that otherwise have no customer-visible update.

## Ticket emails

| Event | Customer | Assigned employee | Support inbox |
| --- | --- | --- | --- |
| Customer opens a ticket | Yes | | Yes |
| Admin assigns an employee or vendor | If the employee changed | Yes | |
| Staff set In progress, Completed, Rejected, or Canceled | Yes | | |
| Staff ask the customer for a response | Yes, with the update | | |
| Customer replies, reopens, confirms, or cancels | | Yes | If nobody is assigned |

Customer emails never mention vendors or private staff notes.

Email is off by default. To turn it on, set these environment variables for the API process and restart it. Any SMTP provider works. Never put the credentials in a committed file.

| Variable | Required | Meaning |
| --- | --- | --- |
| `CENTRIX_MAIL_HOST` | Yes | SMTP server name |
| `CENTRIX_MAIL_FROM` | Yes | Sender address, `Centrix <noreply@centrixfacilities.com>` in production, on a domain verified with the provider |
| `CENTRIX_SUPPORT_EMAIL` | No | Contact shown in emails, reply address, and inbox for new-ticket alerts, `support@centrixfacilities.com` in production; without it these are left out |
| `CENTRIX_MAIL_USERNAME`, `CENTRIX_MAIL_PASSWORD` | If the server needs a login | SMTP credentials; set both or neither |
| `CENTRIX_MAIL_PORT` | No, default `587` | SMTP port |
| `CENTRIX_MAIL_SECURITY` | No, default `STARTTLS` | `STARTTLS`, `SSL` (usually port 465), or `NONE` (local testing only) |
| `CENTRIX_MAIL_MAX_ATTEMPTS` | No, default `5` | Attempts before a notification is marked `FAILED` |
| `CENTRIX_MAIL_MAX_AGE` | No, default `24h` | Notifications older than this that were never attempted are marked `EXPIRED` instead of sent, so turning email on does not send the old backlog |
| `CENTRIX_MAIL_POLL_INTERVAL` | No, default `30s` | How often the outbox is checked |

The suggested provider is [Resend](https://resend.com/docs/send-with-smtp), which was free for up to 3,000 emails a month and 100 a day in December 2026 ([pricing](https://resend.com/pricing)). Verify your domain there, create an API key, and set `CENTRIX_MAIL_HOST=smtp.resend.com`, `CENTRIX_MAIL_USERNAME=resend`, and `CENTRIX_MAIL_PASSWORD` to the API key. The default port and security already fit. To switch provider, change these variables.

Neither address has a default, because new-ticket alerts to the support inbox contain customer contact details and must not reach someone else. Do not use `centrix.com` addresses; that domain belongs to someone else. Turn email on in production only after both of these are done:

1. `centrixfacilities.com` is shown as verified in Resend.
2. A test message sent to `support@centrixfacilities.com` from another mailbox arrives in your inbox.

To show the support address in the app footer, set `VITE_SUPPORT_EMAIL=support@centrixfacilities.com` when building the client for the production website, `centrixfacilities.com`.

The startup log says whether email is on, or which variables are missing. Failed sends are retried after 1 minute, 5 minutes, 30 minutes, and then every 2 hours, up to the limit. Each row records its status (`PENDING`, `SENDING`, `SENT`, `FAILED`, or `EXPIRED`), attempts, sent time, and last error, which admins can see in the notification outbox. `SENT` means the mail server accepted the message, not that it reached the inbox. If the API stops in the middle of a send, that email can be sent twice. Migration V13 adds the delivery columns.

## Forgotten and changed passwords

**Forgot password?** on the sign-in form emails a 6-digit code to the account's address. The person enters it with a new password. **Reset password** under **Your account** does the same for someone who is signed in. Saving a new password signs the account out on every device and emails a notice to its owner.

- Codes expire after 10 minutes, work once, and stop working after 5 wrong guesses. Only a hash is stored.
- An account can get 10 codes in 24 hours, and has to wait a minute to replace a code that still works. Requests beyond that send nothing.
- The answer is the same whether or not an account exists. Rejected and deleted accounts get no code.
- These emails use the same mail settings and sender as [ticket emails](#ticket-emails), but skip the notification outbox, because admins can read it. They are sent once, without automatic retries; failures are in the API log. While email is off, the form says that reset is not available yet.

Migration V14 adds the `password_reset_codes` table and `users.session_version`.

## Invoice records

Centrix is for reporting and tracking maintenance issues. It does not take payments, which are arranged separately. Admins and super admins can record customer invoices linked to that customer's service ticket, and vendor bills. Admins can mark either as paid, or undo it, for their own tracking; customers are not shown this. Customers can view only their own invoices. Employee accounts do not have access to invoices.

Invoice files accept PDF, PNG, JPG, and WebP files up to 10 MB. Files are stored outside the web root under `server\uploads\invoices` by default, with generated storage names and authenticated download endpoints. Set `CENTRIX_INVOICE_STORAGE_DIR` to use persistent storage outside the server directory in deployments; back up this directory along with the database.

Migration V12 also created `payment_reference` and `admin_note` columns and a `billing_payment_settings` table for in-app payments. Those, and payment proofs uploaded to earlier versions, are kept but no longer shown or changed.

4. Build and start the API from the server directory:

   ```powershell
   Set-Location C:\git\newapp\server
   mvn clean install org.springframework.boot:spring-boot-maven-plugin:3.4.1:run
   ```

`mvn clean install` by itself builds and installs the project but does not start the web server; the fully qualified Spring Boot Maven plugin goal is included above to start it after the build.

## Run the backend tests

Run `mvn test` from the `server` directory. The API tests start their own temporary PostgreSQL, so they need neither Docker nor your local database, and they never touch its data. Maven downloads that PostgreSQL the first time.

## Start the frontend

In a second terminal:

```powershell
cd client
npm.cmd install
npm.cmd run dev
```

Open the local URL printed by Vite (normally `http://localhost:5173`). Vite proxies `/api` requests to the Java API on port 9090.

## Run the tests

```powershell
cd server
mvn test
cd ..\client
npm.cmd test
```

## Android, iPhone and iPad apps

The apps in `client/android` and `client/ios` are built with [Capacitor](https://capacitorjs.com) 8 from the same React code as the website. They need Node.js 22 or later. Android builds need Android Studio on Windows, macOS or Linux. iPhone and iPad builds need a Mac with Xcode.

Build the pages, then open the project:

```powershell
cd client
npm.cmd install
npm.cmd run build:app
npx.cmd cap open android
```

On a Mac, finish with `npx cap open ios` instead. Run `build:app` again after every change to the frontend.

`client/.env.app` holds the production addresses built into the apps. To use another API, set `VITE_API_URL` before `build:app`. For an API on your own computer and the Android emulator, that is `$env:VITE_API_URL = "http://10.0.2.2:9090"`. Close that terminal afterwards, so that the address doesn't end up in a store build. Release builds accept only HTTPS.

The apps send API requests through the phone's own HTTP client, not the web view. The login cookies then work without changing the cookie or allowed-origin settings, and page scripts cannot read them. Admins can attach a file to an invoice from the apps, and a downloaded invoice opens in the phone's share sheet.

The app ID is `com.centrixfacilities.app`. It cannot change after the first store release. Raise `versionCode` and `versionName` in `client/android/app/build.gradle`, and the version and build number in Xcode, for every release.

### Push notifications

The Android, iPhone and iPad apps show a notification for ticket updates: customers for progress on their requests, employees for tickets assigned to them, and admins for new tickets and every status change, whether staff or the customer made it. The admin who changed a status isn't notified about it, and admins get no extra email for status changes. Each one says only what happened, the ticket number and the service. Ticket emails are sent as before.

The admin page also checks for changes every 15 seconds while it is on screen, when the app or browser tab comes back to the front, and when a notification arrives, so it shows status changes made elsewhere without reloading.

#### Android

Android notifications go through [Firebase Cloud Messaging](https://firebase.google.com/docs/cloud-messaging) and need two files from the Firebase project:

| File | Where it goes |
| --- | --- |
| `google-services.json`, from the Android app in the project settings | `client/android/app/`. It is not secret. Without it, the app builds and works but never asks to send notifications. Run `build:app` again after adding it. |
| The private key, from **Project settings > Service accounts > Generate new private key** | Paste the whole file into the API's `CENTRIX_FIREBASE_CREDENTIALS` variable, then delete the file. **This one is secret.** Never commit it. Without it, no notifications are sent. |

#### iPhone and iPad

iPhone and iPad notifications come straight from the [Apple Push Notification service](https://developer.apple.com/documentation/usernotifications/sending-notification-requests-to-apns) and don't use Firebase. They need a key from the Apple Developer site: under **Certificates, IDs & Profiles > Keys**, add a key with **Apple Push Notifications service (APNs)** ticked, download the `.p8` file and note its Key ID. The file can be downloaded only once, so keep it in a password manager. **It is secret.** Never commit it. Then set these on the API:

| Variable | Value |
| --- | --- |
| `CENTRIX_APNS_KEY` | The whole text of the `.p8` file, including the `BEGIN` and `END` lines |
| `CENTRIX_APNS_KEY_ID` | The key's 10-character Key ID |
| `CENTRIX_APNS_TEAM_ID` | The Apple Developer team ID, `88YRM4968U` |

Without all three, no iPhone or iPad notifications are sent. Locally, for example, `export CENTRIX_APNS_KEY="$(cat ~/path/to/AuthKey_XXXXXXXXXX.p8)"` before starting the API.

The iOS app has the Push Notifications capability (`client/ios/App/App/App.entitlements`). Apps run from Xcode get their notifications from Apple's development (sandbox) server, and TestFlight and App Store apps from the production server. The API tries production first, and moves a phone to the sandbox when production doesn't know it, so no setting is needed for either. The simulator on a Mac with Apple silicon can receive them too.

#### Both

The startup log says whether Android, and iPhone and iPad, notifications are on. A phone is registered when someone signs in and allows notifications, and forgotten when they sign out, change their password or delete their account, or when Firebase or Apple reports that the app was removed. Migration V15 adds the list of phones, and V16 records which service delivers to each.

### Build for Google Play

1. In a new terminal, run the commands above to build the pages and open Android Studio. Wait until it finishes syncing.
2. Choose **Build > Generate Signed Bundle/APK** (newer versions word it slightly differently), then **Android App Bundle**.
3. The first time, choose **Create new** under the key store path. Save the file outside this repository, for example as `Documents\centrix-upload.jks`. Use the alias `upload`, a validity of at least 25 years, and the same strong password for the file and the key.
4. Choose the **release** build and finish. Android Studio shows where it saved the `.aab` file, which is the one to upload in Play Console.

Keep the `.jks` file and its passwords in a password manager, with a second copy elsewhere. Every later release must be signed with it. If you lose it, Play Console can reset it, but that delays your next update. Never commit it: this repository is public, and Git ignores `.jks` files to help prevent that.

### Account deletion

Everyone can delete their own account under **Your account** at the bottom of the page. `https://centrixfacilities.com/#delete-account` leads straight there, and is the link to give Google Play. Deletion erases the person's name, email, phone and property, and for customers also the text, messages and notification emails on their tickets. An anonymous record of each ticket stays: service, dates, status, rating and who was assigned. Every record that refers to the person, such as ticket notes, assignments, attendance and invoices, then shows "Deleted user". Unfinished customer tickets are canceled. An employee's unfinished tickets become unassigned, emails to them or naming them to customers are erased, and their hours and notes stay without a name. The last super admin cannot delete their account. Payment references, payment screenshots and admin payment notes are erased too. Invoices, including their description and attached invoice file, stay as business records and may still name the customer.

### Privacy policy and terms

`client/public/privacy/index.html` and `client/public/terms/index.html` are published at `https://centrixfacilities.com/privacy` and `https://centrixfacilities.com/terms`, and linked from sign-up, the website and the apps. Update the privacy policy, and its effective date, whenever Centrix starts to collect, share or keep personal data differently.

## Login security and production settings

Signing in stores the login token in an `HttpOnly`, `SameSite=Strict` cookie that lasts 12 hours. Page scripts cannot read it, and it is not returned in the response body. Every write request (`POST`, `PUT`, `PATCH`), including login and signup, must also send a CSRF token; the frontend does this automatically. Signing out clears the cookie in that browser. It does not revoke a token that was already copied elsewhere, which stays valid until it expires.

Production uses `https://centrixfacilities.com` for the website and `https://api.centrixfacilities.com` for the API. The website's earlier address, `https://app.centrixfacilities.com`, also still works. Both are settings, not fixed in the code.

Set these on the API:

| Variable | Value |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `production`. Without it the API runs with the `local` profile: cookies are not HTTPS-only and logins end at each restart. |
| `CENTRIX_ALLOWED_ORIGINS` | `https://centrixfacilities.com,https://app.centrixfacilities.com`, every exact address of the frontend, separated by commas. Remove the second one when it is retired. Wildcards are not supported. Required outside the `local` profile, where it defaults to `http://localhost:5173`. |
| `JWT_SECRET` | A random secret of at least 32 bytes. Required outside the `local` profile. |

Outside the `local` profile, cookies are sent only over HTTPS, so serve both apps over HTTPS.

The frontend and the API must share a site, or browsers will not send the login cookie. Two ways work:

- **Addresses under one domain**, as in production. Build the frontend with `VITE_API_URL=https://api.centrixfacilities.com`.
- **One address**, where the frontend host forwards `/api/*` to the API. Leave `VITE_API_URL` unset. `CENTRIX_ALLOWED_ORIGINS` is still required.

Two separate `*.onrender.com` addresses do not share a site, so login fails there unless the frontend forwards `/api/*`.

## Run the API as a container

`server/Dockerfile` builds the API with Maven and Java 21. On Render, create a Docker web service with root directory `server`. To build it locally:

```powershell
docker build -t centrix-api server
```

The container uses the `production` profile, so set `DATABASE_URL` (in `jdbc:postgresql://` form), `DATABASE_USERNAME`, `DATABASE_PASSWORD`, and the settings under [Login security and production settings](#login-security-and-production-settings). To keep invoice files across deploys, attach a persistent disk and set `CENTRIX_INVOICE_STORAGE_DIR` to a folder on it, such as `/var/data/invoices`. The API listens on port 9090; set `PORT=9090` on Render.

## API

Write requests need the CSRF token in an `X-XSRF-TOKEN` header along with the API's cookies. All endpoints except `/api/auth/**` need the session cookie; `Authorization: Bearer` headers are not accepted.

- `GET /api/auth/csrf` — returns `{ "token": "..." }` and sets the matching CSRF cookie.
- `POST /api/auth/signup` — `{ "name": "Sam", "email": "sam@example.com", "password": "at-least-8-characters", "accountType": "RESIDENTIAL_COMMUNITY", "propertyName": "Cedar Grove", "propertyAddress": "123 Main Street, Springfield" }`; use `CORPORATE` for a corporate building account. The database stores account type as `R` or `C`.
- `POST /api/auth/employee-signup` — employee self-registration; new employees are pending admin approval.
- `POST /api/auth/login` — `{ "email": "sam@example.com", "password": "at-least-8-characters" }`
- `POST /api/auth/logout` — clears the session cookie.
- `GET /api/users/me` — the signed-in account.
- `POST /api/users/me/delete` — `{ "password": "..." }`; deletes the signed-in account and clears the session cookie.
- `POST /api/push-devices` and `POST /api/push-devices/remove` — `{ "token": "..." }`; starts or stops push notifications on a phone for the signed-in account.
- `PUT /api/users/me/property-details` — save property type, name, and address for an existing account that has not completed its property details.
- `POST/GET /api/tickets` and `GET /api/tickets/mine` — customer service requests and ticket history.
- `GET/POST /api/tickets/{id}/conversation` — customer-visible ticket updates; replies to a pending update move the ticket to `IN_PROGRESS`.
- `POST /api/tickets/{id}/completion` — customer confirmation with a 1–5 rating or reopen with feedback.
- `/api/employee/**` — assigned tickets, shared customer conversations, private staff-only notes, and clock-in/clock-out attendance endpoints.
- `/api/admin/**` — ticket counts and management, employee approvals and roles, assignment, attendance summaries, and notification outbox.
- `POST /api/admin/tickets/{id}/external-assignee` — vendor `name`, `phoneNumber`, and `employeeId` are required; `company` and `address` are optional.

User records include `created_at`, `updated_at`, and `last_login_at` audit timestamps. After login, Centrix shows the service directory for the account type. Residential community accounts see home and shared-community services; corporate accounts see building operations, floor care, janitorial staff, generator and business-critical facility services.

Passwords are stored as BCrypt hashes. Email addresses are normalized to lowercase and uniquely indexed.
