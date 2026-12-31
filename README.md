# God Aura Controller (`mindwave_feasycome`)

Android controller app for the **God Aura** hardware (`MS51_32K` MCU + `FSC-BT1026` Bluetooth module), built with Kotlin and Jetpack Compose, and compiled online via **GitHub Actions** (no local Android SDK required).

## Features
- **FeasyBlue-compatible BLE & Classic SPP**:
  - Scans nearby BLE (`0xFFF0` / `0xFFF2` write / `0xFFF1` notify) and Classic SPP devices, prioritizing `God Aura` / `FSC-BT1026`.
  - Includes a live TX/RX serial console for raw AT/protocol testing.
- **WS2812B LED Control**:
  - RGB sliders, quick color presets, brightness (`0–255`), and duration (`Stay On` or timed `ms`).
- **Vibration Motor Control**:
  - Timed pulses (`MOTOR:ON,<ms>`), immediate stop (`MOTOR:OFF`), and heartbeat pattern.
- **Audio Browser & Real-Time Sync**:
  - Browse and play local audio files (`.mp3`, `.wav`, etc.) streamed via A2DP to `God Aura`.
  - Real-time FFT frequency analysis drives LED color/brightness and beat-triggered vibration pulses.

## MCU Command Protocol (`MS51_32K`)
- `LED:ON,<R>,<G>,<B>` / `LED:ON,<R>,<G>,<B>,<ms>` / `LED:ON,<R>,<G>,<B>,<ms>,<bright>`
- `LED:OFF`
- `LED:BRIGHT,<0-255>`
- `MOTOR:ON,<ms>`
- `MOTOR:OFF`

## Online APK Compilation (GitHub Actions)
1. Every push to `main` triggers [.github/workflows/android.yml](.github/workflows/android.yml).
2. Open the **Actions** tab on GitHub → select the latest **Build Android APK** run → download **GodAuraController-debug-apk** and install `app-debug.apk` on your Android phone.
