# Previous bench measurements

These CSV files preserve measurements from an early Galaxy S24 FE, Intel RealSense D435, and Feetech STS3215 bench setup. They contain numeric observations only. Device serial numbers, absolute timestamps, account information, images, binary captures, and diagnostic logs are excluded.

## Files

- `camera_profiles.csv` contains every advertised depth and color profile tested individually.
- `camera_concurrent.csv` contains simultaneous 640 × 480 depth and color runs, including a repeat while polling one servo.
- `phone_power_samples.csv` contains the Android battery-gauge samples with time reset at the beginning of each phase.
- `phone_power_summary.csv` summarizes samples collected after a 3.5-second warm-up.
- `servo_motion_samples.csv` contains position feedback for three unloaded 20-degree out-and-back moves.
- `servo_motion_summary.csv` summarizes each servo move and confirms torque was disabled afterward.

## Test method

The phone acted as USB host through a hub. The D435 supplied Z16 depth and YUY2 color. Two Seeed SO-101 USB servo adapters were enumerated. One externally powered adapter communicated with one servo at a time at 1 Mbit/s. Servo IDs 1, 2, and 3 were tested separately. The camera and servo-polling repeat used one connected servo.

Camera frame rate is derived from the time between the first and last complete frame. `frame_interval_p95_ms` is the 95th-percentile delay between complete frames. `calculated_payload_mb_s` excludes USB protocol overhead.

Phone power comes from Android's battery-gauge current and voltage readings. Positive values in these files represent battery discharge. Measurements include the phone, display state, application, hub, and USB-powered peripherals. They exclude the servo motor's external power supply.

Servo angles use 4096 steps per revolution. In the early camera profile test, incomplete_packets included empty USB transfers. It must not be interpreted as a lost-frame count.

The current estimate uses the project's STS3215 register scale of 6.5 mA per step. Treat it as an indicative register conversion, not calibrated electrical instrumentation.

## Limitations

- These are short bench runs, not endurance or thermal tests.
- The D435 connection enumerated as USB 2.10 during this session.
- `valid_depth_percent` depends on the scene and is not an accuracy measurement.
- Color and depth frames were received concurrently but were not hardware-synchronized or aligned.
- Battery-gauge samples are noisy and unsuitable for sizing the external motor supply.
- Servo tests were unloaded, one servo at a time, at 5.0 V.
- The three servo runs used two generations of the test logger. Older rows legitimately have blank speed, load, temperature, read-latency, and moving fields.
- No 12-servo motion or load test is represented here.
