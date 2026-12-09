# sh-web-app

React app for patients, doctors, clinic admins and administrators. It talks only to sh-api-gateway, which
reaches each service under its name, such as `/doctor-service/api/v1/doctors`.

## Pages

The header has Home, Clinics, Doctors and About us on the left. On the right are the notification bell, with the
unread count, and the profile menu: your name and email, links to your pages, a dark mode switch, Help & Support
and Log out. The menu shows My clinics to clinic admins.

Administrators only administer. Their header has Activation requests and About us, and their menu My profile and
Activation requests. Home and the pages for patients, doctors and clinic admins (`/appointments`, `/visits`,
`/feedback`, `/doctors`, `/clinics`, booking, registering as a doctor, and registering, editing or managing a
clinic) send them to `/admin`. They can open a doctor's or a clinic's page from there, which shows them the
status buttons instead of booking and reviews. The services refuse their bookings, reviews, doctor registration
and clinics anyway.

| Path                         | What it shows                                                              |
|------------------------------|----------------------------------------------------------------------------|
| `/sign-up`, `/sign-up/doctor`| Creating an account as a patient or as a doctor, with the phone number and date of birth; doctors go on to register |
| `/sign-in`                   | Signing in                                                                 |
| `/profile`                   | Your account and roles, and your doctor profile or a link to register as a doctor. Doctors see their clinics here (`#clinics`): invitations to accept or decline, their hours at each clinic, and leaving one |
| `/doctor-registration`       | License number and PDF, specializations, practice address and contacts, working hours, days off |
| `/doctor-profile/edit`       | Changing the doctor profile and replacing the license PDF                 |
| `/doctors`                   | Doctors, searched by name and filtered by specialization, country and city |
| `/doctors/{id}/book`         | A week of the doctor's slots to book one, at their own practice or at one of their clinics (`?clinic={id}` picks it); with `?appointment={id}`, to move that appointment. Guardians pick the patient: themselves or a dependent (`?patient={id}`). Patients under 18 are sent to their guardians instead |
| `/`                          | Home page: what the app does, with sign-up or quick links, and a way into the clinics |
| `/about`                     | About us, and Help & Support; open to guests too                            |
| `/doctors/{id}`              | A doctor's details, license, rating, the clinics they work at with Book here, and patients' ratings and reviews, where you can add yours. Clinic admins can invite the doctor |
| `/feedback`                  | My reviews: the ratings and reviews you wrote, to edit or delete           |
| `/clinics`                   | Clinics, searched by name and filtered by country and city                 |
| `/clinics/new`, `/clinics/{id}/edit` | Registering a clinic, which waits for an administrator's approval, and changing its profile |
| `/clinics/{id}`              | A clinic's profile, rating and doctors with their hours there, and its ratings and reviews. Doctors ask to join; the clinic's admins invite doctors, answer requests, change doctors' hours and remove them |
| `/my-clinics`                | The clinics you manage, in any status                                      |
| `/notifications`             | Your notifications, all or unread, each linking to what it is about        |
| `/admin`                     | Administrators only. Activation requests: the clinics and the doctors waiting to be activated, each with Activate and Reject, and the doctor's license. The Active and Deactivated tabs list the others, to deactivate or reactivate |
| `/appointments`              | Your appointments by day, week or month, like a calendar, or as a list with search by specialization, sorting, a date range and "Load more". Once a visit has started, its dialog links to the visit's medical record instead of rescheduling and cancelling |
| `/visits`                    | Medical history: every visit that has started, latest first, ten at a time; a dependent's with `?patient={id}` |
| `/dependents`                | For guardians: the patients under 18 you act for, with booking, their appointments (`/appointments?patient={id}`) and medical history, ending the guardianship, and requests to accept or decline |
| `/guardians`                 | For patients under 18: your guardians and requests, and finding an adult by name or email to ask |
| `/visits/{appointmentId}`    | One visit: its details and medical record, with the doctor's recommendation and documents such as blood tests. The visit's doctor writes the recommendation and attaches or removes documents there. Anyone who sees the visit also attaches documents of their own to it |
| `/documents`                 | My documents: the documents you uploaded, newest first, each with its creation date and a link to its visit, and a form to upload one of 1 to 20 pages |
| `/documents/{documentId}`    | One document: its pages, Analyze using AI (the owner), the analysis once ready, and deleting it (the owner) |
| `/assistant`                 | Patients only: the AI assistant on a page of its own, with past conversations beside the open one. The assistant's button does not show here |

Patients have the AI assistant (sh-chatbot-service) on every page but `/assistant`: a round button at the bottom
right opens a chat panel over the page, without leaving it (`src/components/AssistantWidget.jsx`). The panel and the
`/assistant` page are the same chat (`src/components/AssistantChat.jsx`), so both show the same conversation. It answers questions about your
visits, recommendations, documents and appointments. The panel keeps its conversation while you move between pages;
the history button lists past conversations, suggested questions start a new one, Enter sends, and the delete button
removes the open conversation, which the assistant then forgets. On phones the panel fills the screen.

Times are shown in the browser's time zone. The calendar views load every appointment in the period they
show; the list loads ten at a time with the API's cursor.

## Running

You need Node 22.22 or later.

```bash
npm install
```

```bash
npm run dev
```

The app runs on http://localhost:5173, the origin the gateway allows by default. To send requests somewhere
other than `http://localhost:8080`, copy `.env.example` to `.env.local` and set `VITE_API_URL`.

## Tokens

Signing up creates the account (`POST /user-service/api/v1/users`) and then signs in (`POST /user-service/api/v1/sessions`). The
session id, user id, access token and refresh token are stored in `localStorage`; the profile page reads
and updates `/user-service/api/v1/users/{user id}`. When the gateway rejects the
access token (it expires after an hour), `src/api/client.js` gets new tokens from
`POST /user-service/api/v1/sessions/{id}/tokens` and repeats the request. Requests that fail at the same moment share
one refresh, since each refresh token works only once. If the refresh token is rejected too, the tokens
are removed and the user is sent to the sign-in page. Signing out deletes the session
(`DELETE /user-service/api/v1/sessions/{id}`).

## Configured notifications

Notifications → Configured lets patients list future AI and personal reminders, group them by appointment and
open the corresponding medical record. New notification creates a one-time, daily or weekly reminder through
an inclusive end date, optionally linked to an appointment selected with search and pagination. All date/time
inputs use the browser's time zone; the backend preserves local clock times across daylight-saving changes.

Edit and Delete offer one occurrence or all remaining occurrences in a series. Delivered notifications stay
in the inbox; an edited single occurrence separates from its series. Appointment links and existing read/unread
controls are preserved. Reminder limits and validation errors are shown in the form.

Run reminder utility tests with `npm test`, and verify the production bundle with `npm run build`.
