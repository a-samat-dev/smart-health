# sh-mobile-app

Flutter app for iOS and Android, with everything sh-web-app offers. Like the web app, it talks only to
sh-api-gateway, which reaches each service under its name, such as `/doctor-service/api/v1/doctors`.

## Screens

Guests see a welcome screen with sign-up, sign-in and About us. Signed-in users get five tabs, each keeping its
own back stack:

| Tab          | What it shows                                                                                   |
|--------------|-------------------------------------------------------------------------------------------------|
| Calendar     | Your appointments as a chronological list for the selected day, week or month, with Today and previous/next controls. The List option has search by specialization, sorting, a date range and "Load more". Tapping one shows its details, with rescheduling and cancelling while it is ahead, and its medical record once it has started |
| Clinics      | Clinics searched by name and filtered by country and city. A clinic's screen has its profile, rating, doctors with their hours there and Book here, and ratings and reviews. Doctors ask to join; the clinic's admins invite doctors, answer requests, change hours and remove doctors. Anyone can register a clinic |
| Doctors      | Doctors searched by name and filtered by specialization, country and city. A doctor's screen has their practice, contacts, working hours, license PDF, rating, clinics, and patients' ratings and reviews, where you can add yours. Booking shows the doctor's week of slots at the place you pick, their practice or a clinic; tapping a free one books it, or moves the appointment you are rescheduling |
| Alerts       | Inbox with an unread count, plus Configured reminders for patients: group by appointment, create one-time/daily/weekly notifications, edit or delete one occurrence or its remaining series, and open the medical record        |
| Menu         | Your profile, with your picture, roles, doctor profile and clinics; medical history; the assistant; my documents; my reviews; my clinics for clinic admins; Dependents for guardians (book for them, their appointments and history, requests) or My guardians for patients under 18; dark mode; About us and Help & Support; signing out |

Medical history shows every visit that has started, latest first. A visit shows its details, the doctor's
recommendation and documents such as blood tests. The visit's doctor writes the recommendation and attaches or
removes PDF, JPEG or PNG files.

When a doctor changes a recommendation, the patient's Android push asks "You got recommendations from a doctor,
do you want us to analyze it?" Yes requests analysis from medical-record-service using the phone's time zone;
No only dismisses the push. The visit screen also offers Yes/No consent, shows the AI recommendation, and polls
while analysis is pending. Only the recommendation text is sent to OpenAI. Scheduled reminder pushes follow the
doctor's explicit instructions. The services need restarting for their new Flyway migrations; reload the mobile
app after updating its Dart code.

Patients have the AI assistant (sh-chatbot-service) on every tab screen but its own: a round button at the bottom
right opens it in a sheet over the current screen (`lib/widgets/assistant.dart`). The menu's Assistant item opens it
on a screen of its own (`/assistant`), where the button does not show; both show the same conversation. It answers questions about your visits,
recommendations, documents and appointments, and keeps its conversation when the sheet is closed. The history button
lists past conversations, suggested questions start a new one, and the delete button removes the open conversation,
which the assistant then forgets.

My documents lists the test results and other medical documents you uploaded, newest first, with when each
was added, its page count and a link to its visit. You upload one document of 1–20 pages (PDF, JPEG or PNG, at
most 10 MB each and 50 MB in all), put the pages in order and give it an optional title; the app checks these
limits before uploading (`lib/utils/documents.dart`) and sends the pages as `files` parts in that order to
`POST /medical-record-service/api/v1/documents`. A document's screen shows its pages; its owner taps "Analyze
using AI", and the screen checks every 3 seconds until the analysis is done or has failed, then shows the
document's kind, title, date, summary and its results with Low, Normal, High or Abnormal flags. Only the owner
deletes it. A visit's screen lists the documents attached to it (`?appointmentId=`) for its patient, guardians
and doctor, who can each attach more there.

Licenses and documents open in the app, a PDF page by page or an image to zoom, and the share button saves or
sends them. Times are shown in the phone's time zone.

### Administrators

A user whose roles include `ADMIN` only administers, as the services require: they cannot book, write reviews,
register as a doctor or register a clinic. Once their profile loads, they get three tabs instead of five:

| Tab      | What it shows                                                                                       |
|----------|-----------------------------------------------------------------------------------------------------|
| Requests | Activation requests: tabs for Activation requests (`PENDING`), Active and Deactivated, each listing the clinics first, then the doctors, with how many there are and "Load more". A pending one is activated or rejected, an active one deactivated, a deactivated one reactivated; it then leaves the list. Doctors' licenses open from the list |
| Alerts   | Their notifications                                                                                 |
| Menu     | My profile, Activation requests, dark mode, About us and Help & Support, signing out                |

Tapping a clinic or doctor opens its screen, which shows the same Activate and Reject, Deactivate or
Reactivate buttons in place of booking, Book here and the review form. Every other screen, such as
appointments, medical history, my reviews, my clinics, registering a doctor or a clinic, or booking, sends
them to the activation requests. Their profile says Administrator instead of offering doctor registration.

New doctors and clinics are `PENDING` and hidden from patients until an administrator activates them
(`PUT /doctor-service/api/v1/doctors/{userId}/status` or `PUT /clinic-service/api/v1/clinics/{id}/status` with
`ACTIVE`). Setting `INACTIVE` on a pending one rejects it; on an active one it deactivates it. The doctor or the
clinic's admins are notified either way.

## How it works

- **Sessions**: the tokens are kept in the Keychain on iOS and the Keystore on Android
  (`flutter_secure_storage`), so the user stays signed in between launches. When the gateway rejects the
  access token, which expires after an hour, the app refreshes it once and sends the request again;
  concurrent requests share one refresh, since each refresh token works only once. A rejected refresh token
  signs the user out.
- **Code**: `lib/api` has one class per service and the HTTP client, `lib/models` the API's data,
  `lib/screens` one file per screen, `lib/widgets` the parts several screens share, such as the calendar
  grids, and `lib/utils` dates, files and lists.
- **Push notifications** (Android, patients only): after a patient signs in, the app registers its Firebase
  Cloud Messaging token with sh-notification-service, and removes it on sign-out. The server sends data-only
  messages, which `lib/utils/push_notifications.dart` shows itself, so they can have buttons. The server also
  decides the buttons (up to three): one with a request opens the app, which sends it through the gateway as
  the signed-in user, and one without only dismisses the notification. Only paths of the services behind the
  gateway are called (`lib/utils/push_actions.dart`). A push, or a tap, for anyone but the signed-in user is
  ignored.
- **Countries, cities and phone numbers** come with the app (`country_state_city`, `phone_numbers_parser`), as
  the web app's do.

## Running

You need Flutter 3.41 or later, and the services and sh-api-gateway running (see the root README).

```bash
flutter pub get
flutter run
```

The app calls the gateway at `http://localhost:8080`, or `http://10.0.2.2:8080` on the Android emulator, which
is how the emulator reaches the computer. A real phone needs the computer's address on the network:

```bash
flutter run --dart-define=API_URL=http://192.168.1.20:8080
```

Push notifications need the Firebase project's `google-services.json` (Firebase console → Project settings →
your Android app, package `kz.samat.smarthealth.sh_mobile_app`) in `android/app/`. Without it the app builds and
runs, only without push notifications. The Android emulator needs a system image with Google Play.

Debug builds may use plain HTTP to reach a local gateway; release builds need HTTPS, except to local
addresses on iOS.

## Tests

```bash
flutter analyze
flutter test
```

## Configured notifications

In Alerts → Configured, patients see pending AI and personal reminders, including future ones. Group by
appointment keeps a single heading per appointment as more pages load, with an Open medical record button.
New notification accepts a title, message, date/time, time zone, optional appointment and an optional daily or
weekly recurrence through an inclusive end date. Appointment selection supports search and loading more visits.

Edit/Delete asks whether to change only this notification or all remaining notifications in a series. A
one-occurrence edit separates it from the series. Already delivered notifications remain in the inbox.
Tapping a linked Android push also opens its visit, including when the app starts from a closed state.
After deploying these changes, restart notification-service for Flyway V4, restart the analyzer to include time
zone metadata, and hot restart the mobile app so its push navigation handler is attached.
