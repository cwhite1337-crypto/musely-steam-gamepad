# Controller compatibility

Musely does not require a controller-specific SDK. It reads the standard
controller events exposed by the operating system and translates them into the
shared Musely input protocol.

## Portable controllers

| Controller family | iOS | Android | Gyro expectation |
| --- | --- | --- | --- |
| GameSir G8 Galileo | Supported when exposed by iOS | Supported on compatible USB-C devices | Use phone gyro unless controller motion is exposed |
| Backbone One USB-C | Supported on compatible iPhones | Supported on compatible Android phones | Phone gyro; Backbone does not provide the primary gyro source |
| Backbone One Lightning | Supported on Lightning iPhones | Not applicable | Phone gyro |
| Razer Kishi | Standard controller input where supported | Standard controller input where supported | Usually phone gyro |
| 8BitDo mobile controllers | Depends on the selected iOS mode | Depends on Android input mode | Controller-specific; phone fallback |
| Xbox and PlayStation controllers | Bluetooth/USB controller profiles | Bluetooth/USB controller profiles | Depends on model; phone fallback |
| Nintendo Switch Pro and similar pads | Standard profile where exposed | Standard profile where exposed | Depends on model; phone fallback |

Backbone compatibility depends on the phone connector and operating-system
version. Backbone's current compatibility guidance lists iOS 15+ for supported
iPhones and Android 10+/11+ depending on the USB-C model. The Nexus 6P is
older than current Backbone Android requirements, so the GameSir G8 is the
more realistic controller for that test phone.

## Gyro behavior

Gyro is optional. Clients should choose the best available source in this
order:

1. Controller motion profile exposed by the operating system
2. Phone gyroscope and accelerometer
3. No motion input, with the profile showing gyro as unavailable

The app must expose calibration, deadzone, sensitivity, axis inversion, and
activation-button settings regardless of the controller brand.

## Implementation status

- iOS: standard `GameController` input path started.
- Android: standard key and joystick input path started.
- Linux: keyboard test input is available; native `/dev/input` controller
  support is planned.
- Controller-specific button names and layouts will be normalized into Musely
  controls rather than hard-coding a single device.
