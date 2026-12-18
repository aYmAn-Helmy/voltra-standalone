# Voltra Home 1.3
Personal Arabic Android 10+ client for LG U+ MTTL-W01. Java, Android SDK 35, no accounts or external service. This is an independent project on new-project. Keep firmware and local control on a trusted Wi-Fi network. No authentication or encryption is provided by the device HTTP interface.

## Getting started
- Stock device only: disconnect loads and maintain stable power. Hold the main button for 10 seconds. Enter the suffix of the TONLY_TAP_ network, accept Android's Wi-Fi prompt and confirm the physical model. The system can refuse TCP port 80. In that case no upgrade command is sent. Use the computer fallback screen to export the verified FWR and open the upstream OTA tool page.
- Wait until the power LED stops flashing. Connect to MTTL-W01-SETUP using the setup screen and check the reported version before providing Wi-Fi credentials. Use a private location since the setup AP is open. Do not interrupt an update or assume a lost connection means a failed flash. Check the reported version before retrying.
- Already on standalone and connected: skip installation and provisioning. Open My strips while on the same trusted Wi-Fi and tap a detected strip. Manual IPv4 entry remains optional.
- Relay status is logical. Sensor data is indicative and must not be used as a safety device. All settings are exposed in the app. Stock restore removes standalone control.

## Build and test on Linux
Run in this directory with JDK 21, Eclipse ECJ 3.39.0, Android 35 platform and Build Tools 35.0.0, curl, zip and sha256sum. Set ECJ to the compiler jar, BUILD_TOOLS to the build tool directory and ANDROID_JAR to platform android.jar. Set KEYSTORE and KS_PASS privately for signing. Run `bash test.sh` then `bash build.sh`. prepare.sh obtains the two upstream images and checks pinned hashes. Firmware binaries and signing keys are excluded from Git.
Tests exercise the wire protocol with loopback peers and an ephemeral HTTP port, byte comparison, corrupt image rejection, LAN address checks and channel command encoding. Real Android networking, restricted port access, physical switching, flash compatibility and reboot require hardware validation. No physical model autodetection is available in the initial stock handshake.

## References
- [Standalone firmware, API, license and notices](https://github.com/af950833/mttl_w01_standalone)
- [Stock image](https://github.com/af950833/mttl_w01/tree/main/work/firmware/1.0.66)
- [OTA reference protocol and desktop tools](https://github.com/ttaengz/mttl-w01-matterbridge/tree/main/tools)

## 1.3 interface
The embedded Arabic interface runs locally in an isolated Android WebView with network loading disabled. The Android client accesses the firmware API directly. No remote dashboard is loaded. The preview uses simulated readings and does not issue relay commands. Outlet card overrides are local. The device names editor changes the shared names. The chart shows up to 120 samples while a device is open. Cumulative counters come from the strip. The package and signing identity are unchanged from 1.0.

For interface smoke tests, install Playwright and Chromium, set CHROME to the executable path and run python tests/ui.py from this folder. The test supplies a mock bridge. Android permissions, Wi-Fi connections, relay control and flashing still require physical validation.

## Device settings
Designed for standalone 2.1.1 and 2.1.2. The Arabic settings screens cover schedules (fixed UTC offset and eight rules), timers, protection, hardware key locks, device and channel names, firmware language, Wi-Fi scanning and connection, MQTT, diagnostics and session events. The custom FWR picker checks the size and header and displays the SHA-256 digest. Verify the file source independently. Only the firmware can perform final image validation. A long physical button press for setup resets the energy counters and cannot be emulated through the settings API.

Configuration saves read a fresh snapshot, reject conflicting changes, write once, and read back public settings. Wi-Fi secrets are preserved by the firmware. The MQTT password is write-only. Its presence can be checked but the value cannot be read back.
For byte-level compatibility tests, point JSON_JAR to org.json 20240303 and FIRMWARE_SRC to the upstream standalone 2.1.2 source/standalone/firmware directory. Run bash tests/compat.sh with GCC and ECJ.


## Local discovery and bundled firmware
The foreground home screen checks saved addresses on the connected private Wi-Fi subnet first. It checks up to 1024 addresses in the local block using only GET requests for the firmware version, status and four-outlet device information. Discovery does not switch relays or install firmware. Leave the screen or tap stop to cancel. The list is a snapshot. Refresh after IP changes. The app stores device identifiers and last known addresses locally and associates custom outlet labels with the reported MAC. These identifiers do not authenticate the device. Client isolation or blocked LAN access can prevent discovery. Stock devices and setup access points require onboarding first.

Choose 2.1.1 or 2.1.2 when installing from stock, exporting for desktop setup or updating a connected strip. Both standalone images are checked against pinned SHA-256 digests. Confirm before flashing, record settings first and keep power stable. The Android controller checks for a matching version and identity after reboot. Physical Wi-Fi discovery and switching versions still need on-device validation.
