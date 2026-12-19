# Bench hardware and wiring

This guide documents the hardware arrangement tested with a Galaxy S24 FE, an Intel RealSense D435, two Seeed Studio SO-101 USB servo adapters, and Feetech STS3215 servos. It covers safe bench wiring and the proposed 12-servo layout. It does not cover walking control.

## Tested bench arrangement

The phone acts as the USB host. One USB hub connects the camera and both servo adapters. One 5 V leader supply powered three servos on one adapter. The second adapter was connected over USB without a motor supply or servos. The USB hub does not power the servo motors.

```mermaid
flowchart TD
    S24[Galaxy S24 FE<br/>USB host]
    HUB[USB hub]
    D435[RealSense D435]
    FRONT[SO-101 USB adapter A]
    REAR[SO-101 USB adapter B - idle]
    PSU[5 V leader supply]
    F[IDs 1, 2, 3]

    S24 -->|USB-C data and hub power| HUB
    HUB -->|USB, camera data| D435
    HUB -->|USB serial, 1 Mbit/s| FRONT
    HUB -->|USB serial, 1 Mbit/s| REAR
    PSU -->|Servo voltage and GND| FRONT
    FRONT --> F
```

The following functions were verified on the bench.

- Android detected the D435 and two USB serial adapters concurrently.
- The D435 delivered 640 × 480 depth and color simultaneously at about 30 fps each.
- Three STS3215 servos were assigned IDs 1, 2, and 3.
- In a separate experiment each isolated servo received a 20° command and returned within 0.18° of its start. The chain benchmark leaves torque settings unchanged.
- The servo test used a 5.0 V external adapter. It did not use USB motor power.

## Power and data are separate

Keep these two paths distinct.

| Path | Carries | Source |
|---|---|---|
| Phone → USB hub → D435 | USB data and camera power | Phone or externally powered hub |
| Phone → USB hub → servo adapters | USB serial data | Phone or externally powered hub |
| Bench supply or robot battery → servo adapters | Motor power | External servo supply |

Never connect the servo supply to a USB power pin. Connect motor power only through the input provided by the servo adapter.

## Bench bring-up

1. Set the bench supply to the servo model's supported voltage.
2. Set a conservative current limit.
3. Switch the supply off.
4. Connect the matching servo supply to the adapter that will drive the chain. Leave the second adapter unpowered on its motor side.
5. Connect one servo directly to one powered adapter.
6. Connect the D435 and both adapters to the USB hub.
7. Connect the hub to the phone.
8. Switch on the servo supply.
9. Assign a unique servo ID before adding the next servo to the chain.
10. Read position, voltage, temperature, and error state before enabling torque.

Do not connect several factory-new servos before assigning IDs. New STS3215 servos commonly share ID 1. Duplicate IDs produce colliding and corrupt replies.

## Servo IDs for the 12-joint dog

The proposed arrangement follows OpenRoboticDog-RL's joint order.

| Leg | Hip | Thigh | Calf | USB adapter |
|---|---:|---:|---:|---|
| Front right | 1 | 2 | 3 | Front |
| Front left | 4 | 5 | 6 | Front |
| Rear right | 7 | 8 | 9 | Rear |
| Rear left | 10 | 11 | 12 | Rear |

This gives six servos per adapter. IDs must be unique within a bus. We also choose distinct IDs across the two buses. Unique IDs simplify diagnostics and preserve compatibility with the original joint map.

## Voltage limits

Check the full model suffix printed on every servo.

| Servo | Published operating voltage | Original OpenRoboticDog-RL |
|---|---:|---|
| STS3215-C001 | 4.0–7.4 V | No |
| STS3215-C018 | 12 V nominal | Yes, or an equivalent 12 V STS3215 |

OpenRoboticDog-RL documents twelve 12 V STS3215 servos and a 3S LiPo. The bench used a 5.0 V supply. Model number 777 alone does not establish a voltage suffix. Its voltage configuration and motor model therefore differ from the original robot.

Two Li-ion cells in series are about 7.2 V nominal and 8.4 V when fully charged. A 2S BMS protects cells but does not regulate 8.4 V down to 7.4 V. Do not treat a BMS as a voltage regulator.

## TTL-5264 8P Hub (A)

The TTL-5264 board is a passive signal and power distribution board. It has no USB interface and no voltage regulation. Its published documentation describes eight 5264-3P ports and grouped power distribution, but does not publish an adequate current rating for this 12-servo build.

Do not route the full robot current through this board until its copper, connectors, wiring, and temperature rise have been verified under load. Splitting power into two groups still requires a verified current rating for each path.

```mermaid
flowchart LR
    USB[SO-101 USB adapter]
    TTL[TTL-5264 8P Hub]
    PWR[Matched servo supply]
    S1[Servo group]

    USB -->|TTL signal and common GND| TTL
    PWR -->|External motor power| TTL
    TTL --> S1
```

When different supplies are involved, the TTL signal requires a common ground. Do not connect the positive rails of supplies with different voltages.

## Relationship to OpenRoboticDog-RL

The planned build follows the mechanical layout and joint ordering of [OpenRoboticDog](https://github.com/garciamathias/OpenRoboticDog) and takes inspiration from [OpenRoboticDog-RL](https://github.com/jounw/OpenRoboticDog-RL).

These upstream files provide the mechanical and electrical reference.

- [Printable robot parts](https://github.com/jounw/OpenRoboticDog-RL/tree/main/3D%20Files)
- [Original hardware and power notes](https://github.com/jounw/OpenRoboticDog-RL/blob/main/rl/docs/HARDWARE.md)
- [Original servo-to-joint map](https://github.com/jounw/OpenRoboticDog-RL/blob/main/rl/deploy/servo_map.yaml)
- [Original real-robot photo](https://raw.githubusercontent.com/jounw/OpenRoboticDog-RL/main/rl/docs/robot.jpg)

The implementation differs from upstream in several areas.

| Area | OpenRoboticDog-RL | This Android experiment |
|---|---|---|
| Main computer | Raspberry Pi 5 | Galaxy S24 FE |
| Servo interface | Waveshare HAT (A) | Two SO-101 USB adapters |
| Camera | None in the documented build | RealSense D435 |
| IMU | BNO055 | Phone sensors are under evaluation |
| Servos | Twelve 12 V STS3215 | C001 7.4 V-class servos under evaluation |
| Low-level control | 50 Hz policy plus optional 250 Hz host PD | USB timing proven only for bench reads and short moves |

The measurements cover USB enumeration, camera streaming, servo telemetry, and isolated short movements. Stable walking, battery sizing, thermal endurance, emergency stops and loaded operation still require testing.

## Safety checklist

- Keep the robot supported with its feet off the bench during first motion tests.
- Keep servo horns and linkages clear of hands, cables, and tools.
- Configure one new servo at a time.
- Use a fuse and a physical power switch in the final motor supply.
- Start with a current-limited bench supply.
- Remove torque after every diagnostic movement.
- Stop on undervoltage, overcurrent, excessive temperature, stale feedback, or USB loss.
- Measure full-system current before choosing a battery, BMS, regulator, connector, or distribution board.

## Reference documentation

- [Seeed Studio SO-101 wiring and supplied adapters](https://wiki.seeedstudio.com/sensecraft_robotics_so_arm101/)
- [Feetech STS3215-C001 datasheet](https://files.seeedstudio.com/products/Feetech/108090023_STS3215-C001_Datasheet.pdf)
- [Feetech register names and packet examples](https://github.com/ftservo/FTServo_Python/blob/main/scservo_sdk/sms_sts.py)
- [TTL-5264 distribution and power groups](https://lygionorganization.github.io/lygion-wiki/tutorials/power-grouping-and-decoupling/)
- [Android battery gauge properties](https://developer.android.com/reference/android/os/BatteryManager)
