# Android Robot Dog Bench

Can an Android phone read a chain of Feetech servos while streaming depth and color over one USB hub? This bench app tests that question on a Samsung Galaxy S24 FE, a RealSense D435 and two SO-101 adapters.

**Three servos on one bus completed all 500 scheduled reads at 50 Hz with the camera running.** At 250 Hz, SyncRead completed 2,429 of 2,500 scheduled cycles in ten seconds. These are stationary feedback measurements. A full walking controller would also need time for inference and motor commands.

[Hardware and wiring](docs/hardware.md) · [Raw data](measurements/chain) · [Camera profiles and earlier trials](measurements/previous) · [Motion test](docs/motion.md)

## Results from the shared USB hub

The D435 ran at 640 × 480, with depth and color each targeting 30 fps. Both USB adapters were open at 1 Mbit/s. Only one had a 5 V motor supply and three servos. The other was idle.

| Read method with camera | Target | Complete cycles/s | P95 for all three | Worst | Skipped slots | Phone battery estimate |
|---|---:|---:|---:|---:|---:|---:|
| Sequential | 50 Hz | 50.0 | 7.16 ms | 15.57 ms | 0 / 500 | 3.96 W |
| SyncRead | 50 Hz | 50.0 | 5.15 ms | 7.49 ms | 0 / 500 | 4.22 W |
| Sequential | 100 Hz | 99.6 | 5.57 ms | 8.98 ms | 4 / 1,000 | 3.86 W |
| SyncRead | 100 Hz | 99.1 | 4.30 ms | 15.20 ms | 9 / 1,000 | 4.09 W |
| Sequential | 250 Hz | 241.8 | 3.12 ms | 9.43 ms | 82 / 2,500 | 3.92 W |
| SyncRead | 250 Hz | 242.9 | 2.89 ms | 8.50 ms | 71 / 2,500 | 4.21 W |

Across 12 windows with and without camera traffic, 15,680 attempted rounds returned valid positions and 320 scheduled slots were skipped. A skipped slot means the app did not issue a request in time. A valid reply can still be late. See [all timing distributions and deadline counts](measurements/chain/summary.csv).

**Start at 50 Hz with SyncRead** for this configuration. The 250 Hz tests missed deadlines with and without the camera. We have not demonstrated 12-servo control, walking, sustained power under load or reliable 4 ms deadlines.

## Run it

Use a USB-host Android phone, a data hub and the [bench wiring](docs/hardware.md). The tested setup ran Android 16 and the D435 enumerated in USB 2 mode. The code targets D435 USB ID 8086:0b07 and WCH CDC adapters 1a86:55d3. It uses raw Android USB transfers. Other camera firmware, USB descriptors, serial chips and USB 3 modes may require changes.

1. With power off, connect a chain of three servos with **unique IDs 1, 2 and 3**. Configure IDs individually first using [the SO-101 guide](https://huggingface.co/docs/lerobot/en/so101). The app does not set IDs. Keep motor power separate from USB and provide a physical cutoff.
2. Build on macOS or Linux using Bash, JDK 21, zip, Python 3, Android SDK Platform 34, Build Tools 34.0.0 and platform-tools. Set ANDROID_HOME to the SDK root. The build uses a local debug key in the ignored build directory. No Gradle download or third-party Android library is needed.
3. With ADB authorized, run the commands below. If the hub occupies the phone port, use [wireless debugging](https://developer.android.com/tools/adb#wireless). Set ANDROID_SERIAL when several devices are online.

```sh
./test.sh
./build.sh
adb install -r build/bench.apk
adb shell am start -n nl.robot.d435shot/.Shot
```

4. Tap **Test IDs 1–3 + D435** and allow camera and USB access for the connected hardware. Keep the screen unlocked and the app in front for about three minutes. The benchmark only reads servo registers and leaves existing torque settings unchanged. There is also a servo-only button. The app probes for SyncRead support and skips those phases if the probe fails.
5. After the completion message, export the numeric results to build/latest. A new measurement replaces the previous files on the phone. For a different output directory pass a path to collect.sh.

```sh
./collect.sh
python3 analyze.py build/latest
```

To inspect the included run without a phone, use `python3 analyze.py`. The built-in tests also validate the published dataset. The optional [20° movement experiment](docs/motion.md) requires a separate, deliberate local action. Read its limits first.

## What is measured

- [timings.csv](measurements/chain/timings.csv) records a monotonic start offset and round-trip time in microseconds per attempt. Each phase lasts ten seconds. One cycle reads all three positions. Sequential uses three requests and SyncRead uses one broadcast request followed by individual replies. Position units are 4,096 counts per turn. Invalid positions use −1.
- [status.csv](measurements/chain/status.csv) contains telemetry before each phase and at the start and end. Speed, load and current are raw registers. Voltage is in tenths of a volt. Temperature is in °C. These samples do not capture supply spikes.
- [streams.csv](measurements/chain/streams.csv) records concurrent UVC transfers. Tests 1–3 match sequential 50/100/250 Hz, tests 4–6 match SyncRead in the same order. Each camera window is about 11 seconds, overlapping the 10-second servo window. Empty transfers are counted separately from other packets. Depth validity depends on the scene. The phone did not run object detection or save pictures during the chain benchmark.
- [power.csv](measurements/chain/power.csv) samples the Android battery gauge roughly twice a second. Negative current in µA means discharge. The summary averages estimated phone-side power after the first 3.5 seconds of each phase. It includes the display, USB peripherals powered by the phone, and background tasks. The external motor supply requires its own meter.
- [motion.csv](measurements/chain/motion.csv) is a separate run with the D435 idle. One servo moved at a time. See [the method and measured endpoints](docs/motion.md).

## Privacy and project scope

This is a local debug app with no internet permission. The optional photo and camera-only tests can store images and raw frames in app-private storage. The CSV collector only retrieves numeric chain logs. Do not commit keys or local captures. The source repo contains no room images or device serial numbers.

Mechanical inspiration and joint order come from [OpenRoboticDog](https://github.com/garciamathias/OpenRoboticDog) and [OpenRoboticDog-RL](https://github.com/jounw/OpenRoboticDog-RL). This is an independent Android bench project. CAD, upstream policies and vendor SDKs remain with their respective projects. The [MIT license](LICENSE) covers the original code, documentation and measurements in this repository.
