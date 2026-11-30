<div align="center">

# 🏕️ CampBNB

### Campsite Reservation Application System

**Book Alberta's most popular campsites fairly — no refreshing, no racing. Just a lottery.**

![Platform](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/language-Kotlin-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)
![Backend](https://img.shields.io/badge/backend-Firebase-FFCA28?logo=firebase&logoColor=black)
![Course](https://img.shields.io/badge/CMPUT%20301-Team%20Quasar-588157)

</div>

---

## 🌲 What is CampBNB?

Campsites are vital to Alberta tourism, and the popular ones fill up fast. Booking them
usually means sitting at a webpage the moment reservations open, which shuts out people
with work, disability or other limits on their time.

**CampBNB replaces the race with a lottery.** Owners list their campsites for a block of
time and open a waiting list. Anyone can join while it is open. When registration closes,
the system draws winners at random and notifies everyone. You do not have to be first, you
only have to be interested.

> Accessibility first: signing up early or late makes no difference. Everyone on the
> waiting list has the same chance.

---

## ✨ How It Works

```
 Owner lists campsite  ─▶  Entrants join the waiting list  ─▶  Registration closes
                                                                       │
 Entrant reserves dates  ◀─  Winners are notified  ◀─  Lottery draws winners automatically
```

1. **List.** An owner registers a campsite and opens a lottery with a registration period,
   a booking period and a number of winners.
2. **Join.** Entrants find the campsite by search, filter or QR code and join the waiting list.
3. **Draw.** When registration ends, winners are drawn automatically and every entrant is told
   whether they won or lost.
4. **Reserve.** Winners pick from the available dates, accept the campsite rules and confirm.
   They can also decline.

---

## 👥 Three Roles

The app serves three kinds of user. Admins can switch between all three views.

### 🧭 Entrant: find and reserve

| | Feature |
|---|---|
| 🔍 | **Search and filter** campsites by location, date and number of guests |
| 📋 | **Browse** results with name, location, max occupancy and rating, then open full details |
| 🎟️ | **Join or leave** a campsite lottery waiting list, including from the details screen |
| 🔔 | **Win/lose notifications** when a lottery is drawn |
| 📅 | **Choose dates** from what is still available, or **decline** a win |
| ✅ | **Confirm reservations** after agreeing to the campsite rules and policies |
| 🧾 | **Receipts** by notification or downloadable CSV, for bookings and cancellations |
| 🗂️ | **Active and past reservations**, with the option to **cancel** |
| 📷 | **QR scanning** to open a campsite directly from a promotional poster |
| ⭐ | **Ratings and reviews** for campsites |
| 💬 | **Message the owner** about a reservation you hold |
| 🗺️ | **Map view** of a campsite's location |
| 👤 | **Profile:** edit name, email and phone, add, change or remove a profile picture, delete your profile |
| 🔕 | **Opt out** of notifications and read the app policy and guidelines |
| 📱 | **Device sign-in:** no username or password, your device is your identity |

### 🏡 Campsite Owner: list and manage

| | Feature |
|---|---|
| 🆕 | **Register campsites** with name, location, description and amenities, max occupancy, price, map location, optional image, tags and cancellation policy |
| ✏️ | **Edit and view** your listings, and see **all your campsites** at a glance |
| 📆 | **Availability calendar** showing open dates and currently booked dates |
| 🎰 | **Create lotteries** for one campsite or **several at once**, including with **other owners** |
| ⚙️ | **Configure** the registration period, booking period, number of winners and an optional waitlist capacity |
| 🤖 | **Automatic draws** when registration ends, run by a scheduled cloud function |
| 🔗 | **Auto-generated QR code** for each listing, ready to print on posters |
| 👀 | **See the waiting list** of entrants for any of your lotteries |
| 📣 | **Notify entrants** on your waiting list and review every notice you have sent |
| 📚 | **Reservations:** active, past and cancelled, with the option to **reject** one |
| 💬 | **Message the user** who is reserving your campsite |

### 🛡️ Admin: moderate

| | Feature |
|---|---|
| 🏕️ | **Browse and remove** campsites |
| 👤 | **Browse profiles** and **delete** them (admin profiles are protected) |
| ⭐ | **Make another profile an admin** from its settings, after a confirmation dialog |
| 🚫 | **Remove campsite owners** who violate app policy, with their listings, and entrants told |
| 🖼️ | **Browse uploaded images** and remove ones that break policy |
| 📝 | **Remove ratings and reviews** that violate policy |
| 📜 | **Review logs** of all notifications and all owner-to-entrant messages |
| 🔄 | **Be an owner or entrant too**, by cycling between views with the admin profile |

---

## 🧱 Architecture

CampBNB follows an **MVC** structure with a clear separation of responsibilities, built to
be extended or migrated.

```
 ┌────────────┐   events    ┌──────────────┐   reads/writes   ┌────────────────┐
 │   Views    │ ──────────▶ │ Controllers  │ ───────────────▶ │  Repositories  │ ─▶ Firebase
 │ (Compose)  │ ◀────────── │ (rules/logic)│ ◀─────────────── │ (data boundary)│    Firestore
 └────────────┘  observes   └──────┬───────┘                  └────────────────┘
        ▲                          │ updates
        └────────── Models (observable state) ◀──┘
```

| Layer | Package | Responsibility |
|---|---|---|
| **Models** | `models` | Entities such as `User`, `Campsite`, `Lottery`, `Reservation` and observable state |
| **Views** | `ui` | Jetpack Compose screens and shared components |
| **Controllers** | `controller` | Business rules, role checks and record-building |
| **Data** | `data`, `database` | Repositories and Firestore engines; fakeable for tests |
| **Navigation** | `graphs` | Feature sub-graphs per role |
| **Notifications** | `notifications` | Channels, routes and watcher |
| **Cloud** | `functions/` | TypeScript Firebase function for the scheduled lottery draw |

Detailed documentation lives in [`documentation/`](documentation/), including a
[UML diagram](documentation/UML_Diagram.md) and per-area specs in
[`documentation/spec/`](documentation/spec/README.md).

---

## 🛠️ Tech Stack

- **Kotlin** and **Jetpack Compose** for the Android app
- **Firebase Firestore** for campsites, lotteries, reservations and real-time status
- **Firebase Cloud Functions (TypeScript)** for automatic lottery draws
- **QR code** generation and scanning
- **Geolocation / maps** for campsite locations
- **JUnit** unit tests and **Compose UI** instrumented tests

---

## 🚀 Getting Started

1. Clone the repository and open the `CampBNB/` folder in **Android Studio**.
2. Add your own Firebase configuration (`google-services.json`) to `CampBNB/app/`.
3. Let Gradle sync, then run the `app` configuration on an emulator or device.
4. To work on the cloud functions, see [`CampBNB/NOTES.md`](CampBNB/NOTES.md).

> 🔒 Never commit your Firebase app ID or other credentials to the repository.

---

## 🧑‍🤝‍🧑 Team Quasar

`srrizviii` · `muna22018` · `jdlynch05` · `ugbawa` · `MajdBouSaada` · `KCNOSU29K3`

---

## AI Disclosure

AI-assisted work on this project is logged in [AI_Disclosure/Wyatt_AI_Use.md](AI_Disclosure/Wyatt_AI_Use.md).

 ~ W
