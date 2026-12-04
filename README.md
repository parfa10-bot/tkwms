# Inbound Guard: local safeguard for the WMS PDA app

A small, separate Android app that sits **on top of** the WMS app (`com.ss.android.pda`, "WMS")
and adds two safeguards to inbound containerisation. The WMS app itself is not changed, copied
or patched. Inbound Guard uses Android's accessibility service (the same system feature screen
readers use) to watch the WMS screens and place its own screens over them.

> **Pilot software.** This was written against WMS version 1.1.29 and has not been tested on a
> device yet. Test it on one PDA first (see "Test plan"), and get approval from IT and your
> manager before rolling it out, because it affects how stock gets booked.

---

## What it does

### A. Quantity check (double entry + confirmation)

On the quantity screen (`ConfirmReceiptActivity`), the WMS **Confirm** button is covered by an
orange **✓ CHECK & CONFIRM** button.

1. The user types the quantity in the WMS app as usual and taps the orange button
   (or presses Enter on the PDA keypad).
2. A full-screen check opens: **type the quantity again** on a large number pad.
3. If both entries differ, a red **"Quantities do not match"** screen shows both numbers.
   The user recounts and corrects it.
4. If they match, a final screen asks **"Receive 24 into container Y?"**
   * The **YES, CONFIRM** button sits on the opposite side of the screen from the WMS Confirm
     button, and never where the keypad OK key is.
   * It stays greyed out for 0.8 seconds, so fast repeated tapping cannot pass through.
   * Enter on the hardware keypad does nothing here; Yes must be tapped.
5. Only then does Inbound Guard press the real WMS Confirm button.

### B. Open container reminder

After a quantity is confirmed through the check, the container is remembered as **open**.
It counts as closed when a button labelled "Close container" / "Finish container" is tapped in
the WMS app (in any of the app's 8 languages).

While a container is open:

* **Starting a new receipt** (the scan IBR label screen) is blocked by a full-screen
  "Container still open" notice with container, item, quantity and time. Back still works,
  so the user can return and close the container.
* **The home screen** shows an amber banner: "⚠ Container still open: …".
* A **team leader PIN** releases the container if it cannot be closed from the PDA
  (for example, after the WMS app lost the session). Five wrong PINs lock entry for 1 minute.

### Settings screen and log

Open **Inbound Guard** from the app drawer to see:

* whether the guard is on, with a button to switch it on
* the currently open container, with a "Release with PIN" button
* settings (team leader PIN needed): switch each safeguard on or off, change the PIN
* counts: quantities confirmed, **mismatches caught**, containers released, receipts blocked
* the log, with a **Share log** button

The mismatch count is useful evidence for the change request: it shows how many keying errors
were caught before they reached stock.

---

## 1. Build the APK

The project has no build output yet. Choose one of these:

### Option A: GitHub (no software to install)

1. Create a free GitHub account and a new **private** repository.
2. Upload all files from this folder (keep the folder structure, including `.github`).
3. Open the **Actions** tab. The "Build APK" workflow runs on every upload
   (or start it with **Run workflow**).
4. When it finishes (about 5 minutes), open the run and download **InboundGuard-apk**.
   Inside is `app-debug.apk`.

### Option B: Android Studio

1. Install Android Studio, choose **File → Open** and select this folder.
2. Wait for the sync to finish, then **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
3. The APK is in `app/build/outputs/apk/debug/`.

The debug build is signed with a debug key, which is fine for a pilot. For a wider rollout,
IT should sign it with the company key.

---

## 2. Install on a PDA

1. Copy the APK to the PDA and open it (allow installing from unknown sources if asked),
   or let IT push it through device management.
2. Open **Inbound Guard** → **Open accessibility settings** → **Inbound Guard** → switch on.
   * **Android 13 or later:** if the switch is greyed out, go to
     *Settings → Apps → Inbound Guard*, tap **⋮** → **Allow restricted settings**, then try again.
3. Back in Inbound Guard, it should say **Guard is ON**.
4. **Change the PIN** right away: *Unlock settings* (default PIN `1234`) → *Change PIN*.
   The PIN is stored per device, so set it on every PDA.

Works on Android 8.0 and newer, which covers the Android 11 PDAs and any newer ones.

> Users can switch an accessibility service off in system settings. If that is a concern,
> IT can lock it on through the device management system.

---

## 3. Test plan (one PDA, before any rollout)

| # | Do this | Expected |
|---|---|---|
| 1 | Open the quantity screen in WMS | Orange "✓ CHECK & CONFIRM" button exactly over the WMS Confirm button |
| 2 | Tap it with an empty quantity | Message "Enter the quantity first" |
| 3 | Type 24 in WMS, tap orange button, type 24, OK | Confirmation screen, Yes greyed for a moment, on the opposite side |
| 4 | Tap Yes | WMS receives 24 as normal; log shows CONFIRMED |
| 5 | Type 18 in WMS, check with 10 | Red mismatch screen showing 18 and 10; log shows MISMATCH |
| 6 | Press Enter on the PDA keypad on the quantity screen | Check opens instead of confirming |
| 7 | After step 4, leave without closing the container, go to home | Amber banner on home |
| 8 | Start a new receipt (scan IBR screen) | Full-screen "Container still open" |
| 9 | Release with the team leader PIN | Notice disappears; log shows PIN_RELEASE |
| 10 | Repeat steps 3–4, then tap "Close container" in WMS | No banner, no block; log shows CLOSE_TAPPED |
| 11 | Switch the PDA language (e.g. German) and repeat 1 and 10 | Same behaviour |
| 12 | Rotate screen / open notifications / switch apps during the check | Overlays hide outside WMS and come back correctly |

Write down anything that looks wrong, along with the screen and what you tapped.

---

## Known limits

* **Not a server-side lock.** The open container is remembered on the PDA only. If the device
  is reset or swapped, the reminder is gone. Only the WMS vendor can add a real lock.
* **On-screen keyboard Enter.** If the system on-screen keyboard is used in the quantity field,
  its Done/Enter key cannot be intercepted and may confirm directly. The PDA's hardware Enter
  key *is* intercepted. Ask users to use the hardware keypad, or test what the device does.
* **Scanner in keyboard mode.** If the scanner is set to type barcodes followed by Enter,
  a scan on the quantity screen opens the check instead. This is unlikely, since that screen
  expects a typed quantity.
* **"Closed" is detected by the button label.** Tapping "Close container" counts as closed, even
  if the WMS app then shows an error. If closing really failed, the user has to try again
  anyway.
* **WMS updates.** Screen and button names are in `app/src/main/java/com/inboundguard/Wms.kt`.
  If a WMS update renames them, the orange button stops appearing (the WMS app then works as
  before, without the check). Repeat test steps 1 and 10 after every WMS update.
* **Release blocks new receipts on that PDA only**, not other PDAs.

---

## Adjusting it

All WMS-specific details are in **`Wms.kt`**:

| Setting | Meaning |
|---|---|
| `QTY_SCREEN` | Screen where the quantity check applies |
| `CONFIRM_BUTTON_IDS` | Button that gets covered |
| `QTY_FIELD_IDS` | Field the quantity is read from |
| `START_NEW_RECEIPT_SCREEN` | Screen that is blocked while a container is open |
| `HOME_SCREENS` | Screens that show the warning banner |
| `CLOSE_LABELS` | Button labels that count as closing a container |

Timing: the Yes delay is `ARM_DELAY_MS` in `CheckPanel.kt` (800 ms).

---

## Files

| File | Purpose |
|---|---|
| `GuardService.kt` | Watches the WMS app, places the overlays, presses Confirm, tracks the open container |
| `CheckPanel.kt` | Double entry, mismatch and confirmation screens |
| `ReminderPanel.kt` | "Container still open" screen and team leader PIN |
| `Keypad.kt` | Large number pad, hardware key mapping |
| `MainActivity.kt` | Settings screen, status, log |
| `GuardState.kt` / `GuardLog.kt` | Settings and log stored on the device |
| `Wms.kt` | Everything specific to the WMS app |
| `res/values*/strings.xml` | Texts in English and German |
