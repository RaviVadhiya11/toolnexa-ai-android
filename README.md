# ToolNexa AI — Native Android developer preview
Kotlin + Jetpack Compose, independent of the production website.
74 catalog entries (60 utilities and 14 studios); 28 local native tools, remaining 46 open same-origin online workspaces inside the app.
Native search, theme toggle, image picker, local image conversion, single-image PDF and Save As. v0.2 adds persistent favorites, quick access, export/result dialogs and native HEX/RGB, timestamps, JWT inspection, age/date difference, EMI and positional text comparison.
v0.3 adds persistent theme, recent tools, ZIP archive creation (100 MB input cap), streaming SHA-256/SHA-512 checksums, and basic Latin multi-page text PDF export.
v0.4 removes the external-site tool popup and embeds the online workspaces using WebView. Supports file picker and limited same-origin exports (16 MB); online microphone/camera, external navigation, payment checkout and some browser-dependent features are unavailable. Website account shortcut remains external. Test uploads and exports on device.
v0.5 applies an Android-only, same-origin editor stylesheet to suppress the website header, drawer, footer, bottom navigation and Studio navigation. It retains actual editor controls, access dialogs and help/usage text. Native Options menu includes a confirmed refresh. No website repository changes. The 46 web workspaces still use WebView; visual and device tests are pending.
## Build
JDK 17, Gradle 8.9, Android SDK 35. Run Android test build in Actions for debug APK, lint and unsigned release AAB. No Gradle wrapper bundled.
## Release blockers
Native auth, shared usage limits, verified premium entitlements, Play Billing, ads and release signing are not implemented. Local tools are unrestricted in this developer preview: do not publish as a production app until entitlement and quota enforcement are connected. Website tools retain website controls. No API secrets belong in APKs. Test all operations and verify current store requirements before release.
