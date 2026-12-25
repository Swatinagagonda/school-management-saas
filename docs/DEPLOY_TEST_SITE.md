# Test site for showing schools (free)

Only for demos: the demo school's data, never a real school's. Three free services:

| Part | Service | Address |
|---|---|---|
| Web pages | Vercel | `https://easyflowschool.vercel.app` (or the name you choose) |
| Server (Java) | Render, free | `https://easyflowschool-api.onrender.com` |
| Database | Supabase, Mumbai, free | (private) |

On the free plans the server sleeps after 15 minutes with no visitors; the first visit then takes about a minute.
Open the site once a few minutes before a meeting. Supabase pauses a free database after 7 days with no use:
open the site at least once a week, or press "Restore" in Supabase.

Type every password yourself, in the service's own page. Never paste one into a chat.

## 1. GitHub (once)

1. On github.com, click **New repository**. Name it `school-management-saas`, choose **Private**, and do not add a README.
2. Copy its address (for example `https://github.com/YOUR-NAME/school-management-saas.git`) and give it to Claude to push.

## 2. Database: Supabase

1. Sign in at supabase.com with GitHub. **New project**: name `easyflowschool`, region **South Asia (Mumbai)**,
   choose a strong database password and keep it safe.
2. When it is ready, open **SQL Editor** and run, typing your own second password in place of `CHOOSE-A-PASSWORD`:

   ```sql
   CREATE ROLE school_app LOGIN PASSWORD 'CHOOSE-A-PASSWORD';
   ```

   The app signs in as `school_app`, so the school wall (row-level security) is enforced.
3. Open **Connect** and copy the **Session pooler** details (host, port 5432, user `postgres.xxxxxxxx`).
   The `xxxxxxxx` after the dot is your project's reference; you need it below.

## 3. Server: Render

1. Sign in at render.com with GitHub. **New → Blueprint**, pick the `school-management-saas` repository.
   Render reads `render.yaml` and makes the service `easyflowschool-api`. Keep that name: the web pages expect it.
2. Fill in the values it asks for:

   | Setting | Value |
   |---|---|
   | `DB_URL` | `jdbc:postgresql://HOST:5432/postgres?sslmode=require` (HOST from the session pooler) |
   | `DB_USERNAME` | `postgres.xxxxxxxx` |
   | `DB_PASSWORD` | the Supabase database password |
   | `DB_APP_USERNAME` | `school_app.xxxxxxxx` |
   | `DB_APP_PASSWORD` | the `school_app` password from step 2 |
   | `BOOTSTRAP_ADMIN_EMAIL` | your Super Admin email for the test site |
   | `BOOTSTRAP_ADMIN_PASSWORD` | a strong password for it |
   | `FRONTEND_BASE_URL`, `CORS_ORIGINS`, `PUBLIC_API_BASE_URL` | your Vercel address, e.g. `https://easyflowschool.vercel.app` |

3. **Apply**. The first build takes about 10 minutes. It is ready when the log says `Started SchoolManagementApplication`.

## 4. Web pages: Vercel

1. Sign in at vercel.com with GitHub. **Add New → Project**, import `school-management-saas`.
2. Set **Root Directory** to `frontend`. Leave the rest as it is (Vercel reads `frontend/vercel.json`).
3. **Deploy**. Note the address it gives, and if it is not the one you typed in Render, change those three
   Render settings to it and press **Manual Deploy** in Render.

## 5. The demo school

1. Open the Vercel address with `/platform/sign-in` at the end (for example
   `https://easyflowschool.vercel.app/platform/sign-in`) and sign in with the email and password from step 3.
2. In the menu, open **Demo school** and press **Rebuild now**. Wait until it says it is ready.
3. Sign out. On the main page, **Try the demo school** now opens the demo school (as principal, teacher or
   others). Share the Vercel address.

## Updating the test site

Push to GitHub's `master`: Vercel and Render rebuild by themselves within a few minutes.
