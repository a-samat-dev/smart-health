# sh-mobile-app

Flutter app for iOS and Android, with everything sh-web-app offers. Like the web app, it talks only to
sh-api-gateway, which reaches each service under its name, such as `/doctor-service/api/v1/doctors`.

## Screens

Guests see a welcome screen with sign-up and sign-in. Signed-in users get five tabs, each keeping its own back
stack:

| Tab          | What it shows                                                                                   |
|--------------|-------------------------------------------------------------------------------------------------|
| Calendar     | Your appointments by day, week or month, like a calendar, or as a list with search by specialization, sorting, a date range and "Load more". Tapping one shows its details, with rescheduling and cancelling while it is ahead, and its medical record once it has started |
| Doctors      | Doctors searched by name and filtered by specialization, country and city. A doctor's screen has their practice, contacts, working hours, license PDF and patients' feedback, where you can add yours. Booking shows the doctor's week of slots; tapping a free one books it, or moves the appointment you are rescheduling |
| History      | Medical history: every visit that has started, latest first. A visit shows its details, the doctor's recommendation and documents such as blood tests. The visit's doctor writes the recommendation and attaches or removes PDF, JPEG or PNG files |
| Feedback     | The feedback you wrote, to edit or delete                                                       |
| Profile      | Your account, to edit, with your picture; your doctor profile and license, or registering as a doctor; signing out |

Licenses and documents open in the app, a PDF page by page or an image to zoom, and the share button saves or
sends them. Times are shown in the phone's time zone.

## How it works

- **Sessions**: the tokens are kept in the Keychain on iOS and the Keystore on Android
  (`flutter_secure_storage`), so the user stays signed in between launches. When the gateway rejects the
  access token, which expires after an hour, the app refreshes it once and sends the request again;
  concurrent requests share one refresh, since each refresh token works only once. A rejected refresh token
  signs the user out.
- **Code**: `lib/api` has one class per service and the HTTP client, `lib/models` the API's data,
  `lib/screens` one file per screen, `lib/widgets` the parts several screens share, such as the calendar
  grids, and `lib/utils` dates, files and lists.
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

Debug builds may use plain HTTP to reach a local gateway; release builds need HTTPS, except to local
addresses on iOS.

## Tests

```bash
flutter analyze
flutter test
```
