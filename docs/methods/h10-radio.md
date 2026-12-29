# Polar H10 transmission settings

Open the remembered H10 under Profile and choose **H10 transmission settings**. Reading requires
a connected H10 with its recording status available. Each switch applies just that setting to
the strap. Other apps using the same strap can see the change. The sensor can broadcast heart
rate independently of Athlete, including to nearby gym equipment without pairing. See
[Polar's H10 settings reference](https://support.polar.com/e_manuals/h10-heart-rate-sensor/polar-h10-user-manual-english/sensor-settings.htm).

Polar BLE SDK 9.0.0 manages the sensor connection. Its public API exposes dual BLE, but lacks
controls for several other transmitters. Athlete opens a temporary Android GATT client on
the connected strap address for the Polar Features Configuration service. It subscribes to
the control point only. Closing this client leaves the SDK's heart rate subscription alone.
The command mapping was cross-checked against the SDK's BlePfcClient and
[Gadgetbridge's H10 implementation](https://codeberg.org/Freeyourgadget/Gadgetbridge/src/commit/14db12c10c8d881a6d031edffd3670f5bec4404f/app/src/main/java/nodomain/freeyourgadget/gadgetbridge/service/devices/polar/PolarH10DeviceSupport.java).

| Setting | Query | Set |
| --- | --- | --- |
| Public heart rate broadcast | 02 | 01 |
| GymLink (5 kHz) | 04 | 03 |
| Two Bluetooth connections | 09 | 08 |
| ANT+ | 0B | 0A |

Commands are hexadecimal. Each set command has one additional byte, 00 or 01. A query must
return F0, the matching opcode, success 01 and one boolean byte. A failed query leaves its
switch unavailable. Before a change, Athlete reads the setting again and skips an unnecessary
write. It requires both an acknowledgement and matching readback. A timeout or disconnect
can leave a change unverified. Read settings again to check the actual value. Reconnection
never replays a command.

## Hardware checks pending

1. Compare the four initial settings with Polar Flow on the same H10. Record the firmware version.
2. With no workout or other receiver active, change one setting at a time. Read again, reconnect
   and compare with Flow. Restore the initial state before testing the next setting.
3. Check that opening and closing the panel leaves heart rate and RR reception active. During a
   recording on the phone or strap, check that the panel refuses changes.
4. Check that a connection loss leaves no usable stale switches and reconnecting performs no write.
