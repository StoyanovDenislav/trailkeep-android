# Trailkeep for Android

> **Trailkeep is built on [OwnTracks](https://owntracks.org).**
> Almost all of the foundation here is the work of the OwnTracks project, in particular Andrew Rowson and Alexander Rust, along with everyone who has contributed to [owntracks/android](https://github.com/owntracks/android). Trailkeep is a personal fork that adds features I wanted and works on battery use. Thank you to the OwnTracks team for building and maintaining such excellent free software.
>
> Trailkeep is not affiliated with or endorsed by OwnTracks. Bugs in Trailkeep belong here, not upstream. Changes that are generally useful will be offered back to OwnTracks. This fork stays under the original EPL-1.0 license, and the original copyright notices are kept.

## What Trailkeep adds to the app

- **Life360-style map**: People sheet with plain status ("Driving at 54 km/h", "Walking"), bubbles at the edge for people off screen, a globe button to see everyone, smooth camera moves, a dimmed (not inverted) dark map.
- **Groups and invites**: a group switcher on the map, create or leave groups, invite by QR code or link, and a built-in QR scanner for invites and phone setup codes.
- **Activity detection** without Google: walking, running, cycling and driving from the step sensor and GPS speed.
- **Simpler tracking modes**: Auto (off when still, woken by steps or significant motion, close tracking on the move, hourly heartbeat), Manual, Battery saver, Paused.
- **SOS**: map button, Quick Settings tile and app-icon shortcut; 10-second countdown with slide to cancel and Send now; silent by default with an optional Sound alarm; location every 10 seconds until "I'm safe".
- **Crash and fall detection** while driving, cycling or running, with an "Are you OK?" alarm over the lock screen and a beeping beacon if no one answers.
- **Friend SOS alerts** on their own notification channel.
- **A first-run tour**, replayable from the menu.

> **Safety warning.** SOS, crash detection and fall detection have not been thoroughly tested and should not be relied on in an emergency. Exercise caution always and call your emergency services if you can.

The full list, the security changes and the server are described in the `trailkeep-server` README.

## Disclaimer

Trailkeep is provided as is, without warranty of any kind. It is not medically or otherwise certified, and it is not a medical device or an emergency service: treat it as such. To the fullest extent the law allows, its author accepts no liability for any harm, loss or damage arising from using it or relying on it. SOS, crash detection and fall detection have not been thoroughly tested and should not be relied on in an emergency. Exercise caution always and call your emergency services if you can.


## Installing

- **App ID:** `io.github.stoyanovdenislav.trailkeep`. It installs next to OwnTracks; the two don't share data.
- **Releases:** signed APKs on GitHub Releases. IzzyOnDroid and F-Droid listings are being prepared.
- **Obtainium** (automatic updates from GitHub): tap **Add app**, paste `https://github.com/StoyanovDenislav/trailkeep-android`, and tap **Add**. On the phone you can also open `obtainium://add/https://github.com/StoyanovDenislav/trailkeep-android`.
- **Signing certificate** (SHA-256), to check that an APK is really from this project:
  `09:99:81:95:9F:50:78:66:FC:8D:28:E4:BB:1C:F5:E2:61:BB:CC:1D:7B:76:C6:D3:15:17:93:B4:BD:81:69:D6`
- **Making a release:** see [fdroid/RELEASING.md](fdroid/RELEASING.md).

## iPhone (iOS)

There is no Trailkeep app for iPhone, and none is being worked on. Publishing on the App Store needs Apple's paid developer account (about €99 or $99 a year), and Trailkeep is a free project with no funding. If that changes, an iOS version can be looked at again.

Until then, there are two ways forward:
- **The official OwnTracks app for iOS** speaks the same protocol, so it can probably be used with a Trailkeep server: the person shows up on the map and sees the others in their groups. Trailkeep's own features (sending an SOS, fall and crash detection, groups in the app) aren't available that way. SOS alerts from others can arrive through the ntfy app. This hasn't been tested yet.
- **Contributing back to OwnTracks.** If the OwnTracks team is interested, I'm happy to offer everything Trailkeep adds to the OwnTracks project, so its features could reach their apps, including the one on iOS.

## Help test Trailkeep

Trailkeep is new, and its safety features need testing on as many different phones as possible. Reports that something **works** are as valuable as bug reports.

1. **Install it:** download the APK from [Releases](https://github.com/StoyanovDenislav/trailkeep-android/releases), or add this repository to **Obtainium** to get updates automatically.
2. **Get a server:** run your own with Docker (see [trailkeep-server](https://github.com/StoyanovDenislav/trailkeep-server)), or join a friend's.
3. **Try things:** setup by QR, groups and invites, the map and status lines, battery use over a day, and the safety features.
4. **Report what you find:** [open an issue](https://github.com/StoyanovDenislav/trailkeep-android/issues/new/choose). There's a template for bugs and one for SOS, crash and fall tests. Please leave out your location, server address and passwords.

**Testing SOS safely:**
- Use the admin panel's **Test SOS**. It's marked TEST everywhere, and it plays the same alarm.
- Or warn the people in your group before you send a real SOS.
- **Never test crash detection while driving.** Trailkeep is not certified and must not be relied on in an emergency.

The phones we most want reports from are Samsung, Xiaomi, OnePlus and others with aggressive battery saving, plus GrapheneOS and phones without Google services.

## Hosting and name

**We do not host any Trailkeep instances.** Trailkeep is self-hosted: you run your own server. Anyone offering you a Trailkeep server or account is not us. If that ever changes, we will announce it in the `trailkeep-server` README first. Trailkeep™ is this project's name: please give modified versions their own name.

---

*The original OwnTracks README follows.*

# OwnTracks for Android

This is the OwnTracks Android app. See our [booklet](http://owntracks.org/booklet/features/android/) for details on how to get started with OwnTracks, as well some details about behaviour specific to the Android app.

![GitHub License](https://img.shields.io/github/license/owntracks/android) ![GitHub Actions Workflow Status](https://img.shields.io/github/actions/workflow/status/owntracks/android/build-and-test.yaml?branch=master) [![Get it on Google Play](https://img.shields.io/endpoint?color=green&logo=google-play&logoColor=green&url=https%3A%2F%2Fplay.cuzi.workers.dev%2Fplay%3Fi%3Dorg.owntracks.android%26gl%3DUS%26hl%3Den%26l%3D%24name%26m%3D%24version)](https://play.google.com/store/apps/details?id=org.owntracks.android&hl=en_GB) [![F-Droid Version](https://img.shields.io/f-droid/v/org.owntracks.android)](https://f-droid.org/en/packages/org.owntracks.android/) [<img src="https://img.shields.io/endpoint?url=https://apt.izzysoft.de/fdroid/api/v1/shield/org.owntracks.android">](https://apt.izzysoft.de/packages/org.owntracks.android)



## Build flavours

There are two build flavours for OwnTracks:

* `gms`: This is the build published to the [Google Play Store](https://play.google.com/store/apps/details?id=org.owntracks.android). It links to and requires the Google Play Services libraries for location (using the Google location APIs), as well as the Google Maps SDK for drawing the main map.
* `oss`: This is an "un-Googled" build, which does not require or depend on Google Play Services. It uses the built-in android location capabilities and defaults to [OpenStreetMap](https://www.openstreetmap.org/) for the main map. Available via [F-Droid](https://f-droid.org/packages/org.owntracks.android/).

Both flavours are published as an APK to Github releases.

### Signing keys

* Google Play store-distributed builds are signed with Google's App signing key: `02:FD:16:4A:95:46:17:F0:B7:94:57:97:37:C9:7A:07:B8:31:83:1D:0A:05:90:C3:8D:07:2B:FE:29:01:08:F1`
* APKs attached to Github Releases are signed with our own key: `1F:C4:DE:52:D0:DA:A3:3A:9C:0E:3D:67:21:7A:77:C8:95:B4:62:66:EF:02:0F:AD:0D:48:21:6A:6A:D6:CB:70`
* F-Droid builds are signed with their own key, details at <https://f-droid.org/en/docs/Release_Channels_and_Signing_Keys/>

## Contributing

Pull requests welcome! Please see [CONTRIBUTING.md](https://github.com/owntracks/android/blob/master/CONTRIBUTING.md) for details on how to build the project locally.

If you spot a translation issue or want to help contribute translating the app into other languages, you can visit [POEditor](https://poeditor.com/join/project?hash=xe6LPP0Jnx) and help out.
