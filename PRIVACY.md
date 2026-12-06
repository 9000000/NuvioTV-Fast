# Privacy Policy for NuvioTV-Fast

**Effective Date:** December 6, 2026  
**Application:** NuvioTV-Fast (`com.nuvio.tv.fast`)  
**Repository:** [https://github.com/9000000/NuvioTV-Fast](https://github.com/9000000/NuvioTV-Fast)

NuvioTV-Fast is a free, open-source Android TV media catalog and player client. This Privacy Policy explains how NuvioTV-Fast handles your information when you use the application.

**Notice:** nuvioftv uses Trakt but is not endorsed or certified by Trakt.

---

## 1. Information Stored Locally on Your Device

NuvioTV-Fast stores your preferences and session data locally on your Android TV device, including:
- App layout, playback, audio, subtitle, and network preferences.
- User-configured add-ons, media servers, and catalog settings.
- OAuth access/refresh tokens for third-party tracking services (such as **Trakt**, **Simkl**, and **MDBList**) when you choose to connect them.

Local tokens and settings remain on your device and are never sold or shared with advertisers or data brokers.

---

## 2. Third-Party Services & Integrations

When you explicitly link an external service inside NuvioTV-Fast, the app communicates directly with that service's official API on your behalf:

- **Trakt (`api.trakt.tv`)**: Authenticated via OAuth 2.0 Device Code flow. Used strictly to scrobble playback, sync your watch history, Continue Watching progress, watchlist, custom lists, episode calendar, and ratings according to the permissions you grant.
- **Simkl & MDBList**: Authenticated via OAuth 2.0 Device Code flow when enabled by you, used solely to sync your personal library, lists, watch progress, and ratings.
- **Optional Cloud Account Sync**: If you sign in to sync profiles across devices, your configured add-ons, library items, and watch progress are stored for your account only.
- **User-Configured Add-ons & Metadata Providers**: Requests made to add-ons or metadata providers you configure (e.g., TMDB, TVMaze, SeriesGraph, Debrid/Usenet providers) go directly to those endpoints as needed to fetch metadata or resolve streams.

You can disconnect any linked account at any time from **Settings** inside the app, or revoke app access directly from your Trakt / Simkl / MDBList account settings.

---

## 3. Crash Reporting (Optional)

NuvioTV-Fast includes optional crash reporting via **Sentry** to help diagnose application crashes and stability issues:
- Personally Identifiable Information (PII) collection is disabled (`sendDefaultPii = false`).
- Screenshots, view hierarchies, HTTP request payloads, and user objects are stripped and not attached to crash reports.
- You can disable crash reporting at any time in **Settings → Advanced**.

---

## 4. Data Sharing & Retention

- NuvioTV-Fast does **not** display ads, run third-party ad trackers, or sell user data.
- Local data can be cleared at any time by clearing app data or uninstalling the application.

---

## 5. Children's Privacy

NuvioTV-Fast is not directed to children under the age of 13 and does not knowingly collect personal information from children.

---

## 6. Changes to This Policy

Updates to this Privacy Policy will be published in this file in the official repository.

---

## 7. Contact

If you have any questions or privacy requests, please open an issue on GitHub:  
[https://github.com/9000000/NuvioTV-Fast/issues](https://github.com/9000000/NuvioTV-Fast/issues)
