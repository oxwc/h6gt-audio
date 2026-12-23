<p align="center">
  <img src="docs/dts-icon.svg" width="96" alt="Audio Tuner icon">
</p>

# Audio Tuner for the Haval H6GT (AU)

Audio Tuner adjusts the factory DTS/ALE sound stack in RAM on the Australian-spec GWM Haval H6GT (`B03G_R`, Android 9) and keeps your settings across reboots. It installs as a normal app under `/data` and never modifies system partitions or vehicle firmware.

| | |
|---|---|
| **Current release** | v0.67 (`dts-persist-v0.67.apk`), [Releases](https://github.com/oxwc/h6gt-audio/releases) |
| **Package** | `au.h6gt.audiotuner` |
| **Verified firmware** | `S018A02XKN17011` (`B03G_R`, Android 9) |
| **Uninstall** | `adb uninstall au.h6gt.audiotuner` |

![Audio Tuner main view](docs/audio-tuner-ux.png)
![Audio Tuner advanced view](docs/audio-tuner-advanced.png)

## What you need

- A **USB-A to USB-A male-to-male data cable**. Plug into the front passenger-side USB data port. On a USB-C laptop, you still need a USB-A to USB-A cable with a USB-A to USB-C adapter on the end. A straight A-to-C cable will **not** work.
- [Android platform tools](https://developer.android.com/tools/releases/platform-tools) (`adb`).
- The car parked in **P** with the parking brake on.

## Install

1. **Turn on ADB on the head unit.**
   Go to **Settings -> System Info / Factory Settings** and open **Engineer Mode**:
   - Use the steering-wheel buttons: **Vol+ x5, Vol- x3, Vol+ x2, Vol- x1**, or tap **SW Version** 10 times and enter `*#4435ab`.
   - Tap **HW Version** 10 times and enter `aZ10&*+30`.
   - Go to **Others -> USB Mode** and choose **peripheral**.

2. **Check the laptop sees the head unit.**
   ```sh
   adb devices
   ```
   You should see one device listed as `device`.

3. **Enable local TCP ADB** (required so the app can apply DSP settings over `127.0.0.1:5556`):
   ```sh
   adb shell setprop persist.adb.tcp.port 5556
   ```

4. **Install the APK.**
   ```sh
   adb install -r dts-persist-v0.67.apk
   ```

5. **Open Audio Tuner** on the head unit, accept the safety notice, and pick a preset (for example **Recommended Hi-Fi**) or dial in your own EQ.

6. **Keep settings across reboots (optional).**
   Tap **Boot -> Saved profile**. After the next reboot the status pill should show `Boot (2/2)` with a tick and timestamp.

## Features

- **Live 3-band parametric EQ.** Adjust Bass/Mid/Treble frequency, Q, and gain with an interactive EQ curve graph.
- **DTS & spatial controls.** All 5 DTS listen modes (`MUSIC`, `CINEMA`, `PRO`, `MONO`, `LCRS`), Spatial, Focus Gain, Centre Stage, TruBass, ALE Limiter, and Balance/Fade.
- **Presets & A/B/C comparison slots.** 6 built-in presets (**Recommended Hi-Fi**, **Warm Vocal**, **Deep Punch**, **Late Night**, **Studio Flat**, **Cinema Wide**). Long-press any preset or A/B/C slot to save your own tuning and rename it.
- **Advanced tuning view.** 6-channel speaker delays (FL/FR/RL/RR/Centre/Sub), Front/Centre/Rear focus, speed compensation, TruBass routing, DTS input gain, ALE reference level and smooth time, Auto-Leveler, and **Read current tuning**.
- **Two-pass boot apply & route watcher.** Choose `Off`, `MUSIC mode only`, or `Saved profile` on boot (a second pass runs 8 seconds later so late stock services do not overwrite your settings), plus automatic re-apply when audio routes change.
- **One-tap Reset.** Quickly revert tuning back to factory stock.

## Safety and uninstall

- Everything runs in user space (`/data`) and adjusts DSP settings in **RAM only**. It never writes to `/system`, `/vendor`, ECUs, CAN, or variant coding.
- Adjust settings while parked. When editing manually, move sliders slowly.
- Before dealership service, uninstall the app and turn ADB off:

```sh
adb uninstall au.h6gt.audiotuner
adb shell setprop persist.adb.tcp.port ""
```

A normal head-unit reboot clears all RAM-only DSP changes back to factory stock.

## Known limitations

- **Local TCP ADB is required.** If you clear `persist.adb.tcp.port`, the app cannot apply DSP changes until you set it to `5556` again.
- **Boot timing.** On very late-starting stock audio services, you may occasionally need one manual re-apply.
- **Firmware-specific.** Verified on `S018A02XKN17011` (`B03G_R`). Other GWM firmware may use different tuning keys.

## Firmware compatibility

| Firmware | Head unit | Verified live | Notes |
|---|---|---|---|
| `S018A02XKN17011` | AU H6GT (`B03G_R`) | v0.67 | Initial public release |

## Build from source

Requires the Android SDK (`build-tools/36.0.0`, `platforms/android-34`, including `optional/android.car.jar`). `debug.keystore` is included in this repo so local and CI builds sign consistently.

```sh
KEYSTORE="$PWD/debug.keystore" ./build.sh
# output: build/out/dts-persist.apk
```

## Advanced

### How it works

![Two-pass boot persistence](docs/dts-boot.svg)

- **No root needed.** `LocalAdbShell` and `DtsSwitch` talk to the factory audio stack (`AptivAudioTuning` / `AptivAudioControlHal` / `audioserver`) over `127.0.0.1:5556`.
- **Two-pass boot apply.** `BootService` applies the saved profile as soon as the audio HAL is ready (pass 1/2), then runs a second pass 8 seconds later (pass 2/2) after late stock services finish initialising.
- **Route watcher.** `AudioRouteWatchService` runs on a `HandlerThread` and re-applies the profile on audio route changes (debounced).
- **ALE head-room pin.** Pins `ALE_HEAD_ROOM_LEVEL` to `-24.0 dB` globally while ALE is active for finer volume steps without losing Auto-Leveler dynamics.

### Build environment overrides

`build.sh` honours `ANDROID_HOME` (or `ANDROID_SDK_ROOT`), `BUILD_TOOLS_DIR`, `PLATFORM_DIR`, `OUT_DIR`, `KEYSTORE`, `KS_PASS`, and `KEY_PASS`.

## Disclaimer

Audio Tuner changes factory sound settings in memory only and never writes to vehicle computers, CAN, or system partitions. Be careful with manual changes: presets are tested, but jumping certain values straight to maximum can damage speakers or hearing. Adjust while parked, and uninstall the app and turn ADB off before dealership visits.
