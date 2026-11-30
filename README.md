# TikTokUnfollower

Offline Android app that automatically unfollows TikTok accounts that do not follow you back using Android's `AccessibilityService`—no root, no private APIs, and no login credentials required.

## Key Features
- **Non-Mutual Detection:** Targets `"Following"` / `"Mengikuti"` buttons while automatically skipping mutuals (`"Friends"` / `"Teman"`).
- **Anti-Refollow Guard:** Fresh single-target scans, `refresh()` verification before every tap, session row fingerprinting, and left-column swipe gestures so it never accidentally re-follows.
- **Whitelist Protection:** Protect specific `@usernames` or display names (persisted locally).
- **Customizable Limits & Delays:** Max limit `5–100` (default `100`) and randomized unfollow delays (`0.5s–6.0s`, default `0.8s–1.6s`).
- **Floating Control Overlay & Live Notification:** Draggable on-screen pill (`Pause`/`Resume`/`Stop`) and ongoing status notification with quick actions.
- **Auto-Stop Guards:** Stops automatically on max limit, TikTok rate-limit warnings, or reaching the bottom of the list.

## Installation (from GitHub Releases)
1. Download the latest `.apk` from **Releases** on your Android device and install it.
2. Open **TikTokUnfollower** and tap **Open Accessibility Settings**.
3. Enable **TikTok Unfollower Automation**.
   - **Android 13+ users:** If the toggle is grayed out, open **Settings → Apps → TikTokUnfollower → ⋮ (top-right) → Allow restricted settings**, then return to Accessibility Settings and enable it.
4. *(Optional)* Grant notification permission on Android 13+ for live progress controls in the notification shade.
5. Configure your limit, delay, and whitelist, tap **START AUTOMATION**, and switch to **TikTok → Profile → Following**.

## Build from Source
Requires **JDK 17+** and **Android SDK (API 34)**.

```bash
# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease
```

On Windows PowerShell, use `.\gradlew.bat assembleDebug` / `.\gradlew.bat assembleRelease`.
