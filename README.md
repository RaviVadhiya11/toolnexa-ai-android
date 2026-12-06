# ToolNexa AI — Native Android developer preview
Kotlin + Jetpack Compose, independent of the production website.
74 catalog entries (60 utilities and 14 studios); 25 local native tools, remaining 49 open the existing website externally.
Native search, theme toggle, image picker, local image conversion, single-image PDF and Save As. v0.2 adds persistent favorites, quick access, export/result dialogs and native HEX/RGB, timestamps, JWT inspection, age/date difference, EMI and positional text comparison.
## Build
JDK 17, Gradle 8.9, Android SDK 35. Run Android test build in Actions for debug APK, lint and unsigned release AAB. No Gradle wrapper bundled.
## Release blockers
Native auth, shared usage limits, verified premium entitlements, Play Billing, ads and release signing are not implemented. Local tools are unrestricted in this developer preview: do not publish as a production app until entitlement and quota enforcement are connected. Website tools retain website controls. No API secrets belong in APKs. Test all operations and verify current store requirements before release.
