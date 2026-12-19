# Optional 20° travel test

This is a bench experiment for three individually identified STS3215 servos. The regular app buttons do not move them. The separate test briefly enables torque and moves IDs 1, 2 and 3 **one at a time**. Each returns to its own starting count before torque is disabled. No ID, offset or EEPROM change is made. The test writes volatile acceleration, speed and goal registers. Power-cycle before handing off to another controller.

## Observations

The three servos were daisy-chained on a single externally powered 5 V board. A printed lower-leg part was attached to one shaft. The exact ID carrying the part was not independently verified. The other adapter and D435 stayed connected. Camera streaming was off during motion. There was no calibrated external load or force measurement.

| ID | Start | Requested | Measured turn point | Released | Travel | Absolute return error |
|---|---:|---:|---:|---:|---:|---:|
| 1 | 11 | 239 | 238 | 12 | +19.95° | 0.09° |
| 2 | 4091 | 3863 | 3866 | 4090 | −19.78° | 0.09° |
| 3 | 6 | 234 | 233 | 8 | +19.95° | 0.18° |

The [246 samples](../measurements/chain/motion.csv) use relative microseconds per servo, raw speed/load/current, position and target counts, decivolts, °C, the moving flag and read latency in µs. A released row is recorded after torque-off confirmation. Each excursion requests 228 counts (20.04°). ID 2 starts near 4095 and moves toward lower counts. Telemetry was sampled about every 70 ms. The DC supply current and the instantaneous peak torque cannot be inferred from these samples.

## Reproducing the movement

Only use this on a mechanically isolated bench with free shafts. **Never run it on a standing robot.** Support the parts, clear the whole travel path, keep hands and wires away, and have a physical motor-power disconnect within reach. Use a correctly rated current-limited supply. An Android stop button cannot stop a motor after a broken USB link or crashed process. If torque-off is not confirmed, disconnect the motor supply.

1. Verify IDs individually and run the read-only benchmark first. Check that the selected phone sees exactly one complete chain. Do not use shared factory IDs. Confirm every shaft is free for at least 20° in the intended direction, including mechanical clearance past the endpoints.
2. The test checks model register 777, 0–4095 travel settings, position mode, torque off, stationary readings and a reported supply of 4.6–5.5 V. It checks for tracking error and unexpected telemetry and attempts torque-off in a finally block. These checks cannot detect a hidden mechanical obstruction.
3. **The following command starts physical motion.** Use it only after the previous run has ended. The one-use app-private marker expires after 15 seconds. The app waits three seconds after preflight. Keep the app visible and stay at the cutoff.

```sh
adb shell 'run-as nl.robot.d435shot touch files/motion20 && am start -S -n nl.robot.d435shot/.Shot'
```

4. Wait for torque-off confirmation for all IDs. Read the resulting file with the command below. After an interrupted test, a partial file may exist. Check for one released row for each motor.

```sh
adb exec-out run-as nl.robot.d435shot cat files/motion.csv > build/motion.csv
```

## What the phone can measure

The S24 FE reads the Android battery gauge and the servos' internal current feedback. Motor power enters through a separate 5 V supply. Neither reading measures that supply's total current. The phone gauge includes other phone activity and USB-powered peripherals. The [STS register description](https://pypi.org/project/feetech-cli/) identifies register 69 as motor phase feedback with a nominal scale of 6.5 mA per count.

The [stationary readings](../measurements/chain/status.csv) were zero counts on all three servos. During each separate excursion, the largest sampled value was two counts (about 13 mA of indicated motor current). The sampling interval was about 70 ms. Adding three such maxima or multiplying them by 12 cannot establish the peak or average supply current.

For context, the [C001 datasheet, page 3](https://files.seeedstudio.com/products/Feetech/108090023_STS3215-C001_Datasheet.pdf#page=3) gives these **reference values at 7.4 V**. The totals assume identical conditions across all units. The physical experiment used 5 V.

| Condition | One | Three | Twelve |
|---|---:|---:|---:|
| Stopped, idle | 21 mA | 63 mA | 252 mA |
| Running without load | 150 mA | 450 mA | 1.8 A |
| Rated load | 650 mA | 1.95 A | 7.8 A |
| Stall specification | 2.5 A | 7.5 A | 30 A |

Avoid deliberate stalls. To measure aggregate draw, use a metered bench supply instead of the wall adapter with power off during the change. Keep the test voltage unchanged. For short transients use an appropriately rated inline current logger. The phone can display external readings if a meter provides a supported data connection.
