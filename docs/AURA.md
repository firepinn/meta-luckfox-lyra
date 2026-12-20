# Luckfox Aura

Machine: `luckfox-aura` · SoC: Rockchip RV1126B (4x Cortex-A53, NPU, ISP) ·
Device tree: `rv1126b-luckfox-aura.dts`

Mainline Linux and U-Boot do not support the RV1126B yet, so this machine
builds Rockchip's public vendor trees at the commits the Luckfox Aura SDK
branched from:

| Part | Source |
|---|---|
| Kernel | [rockchip-linux/kernel](https://github.com/rockchip-linux/kernel) `develop-6.1`, 6.1.141, with Luckfox's board DTS and defconfig (`recipes-kernel/linux/files/aura/`) and three patches |
| U-Boot | [rockchip-linux/u-boot](https://github.com/rockchip-linux/u-boot) `next-dev`, `rv1126b_defconfig` |
| Loader, TF-A, OP-TEE | [rockchip-linux/rkbin](https://github.com/rockchip-linux/rkbin) |
| Hardware video encoder | [rockchip-linux/mpp](https://github.com/rockchip-linux/mpp) 1.1.0 |

## One part comes from the Luckfox SDK

The camera's 3A engine is only published inside the Luckfox Aura SDK, so this
layer holds just the build logic for it. Make a tarball from the SDK and point
`local.conf` at it; without it the image builds and boots, but without camera
tuning.

| local.conf variable | Recipe | Make the tarball with |
|---|---|---|
| `LUCKFOX_RKAIQ_TARBALL` | `camera-engine-rkaiq` (rkaiq 3A library and `rkaiq_3A_server`) | `git --git-dir=<sdk>/.repo/projects/media/isp/camera_engine_rkaiq.git archive --prefix=camera_engine_rkaiq/ refs/remotes/m/luckfox-release \| gzip -n > camera_engine_rkaiq-<rev>.tar.gz` |

## Wi-Fi driver

`vs6621-wifi` builds the Seekwave driver and installs the firmware from
KickPi's RK356x Linux SDK (driver `2.0.260303.eb237de`, firmware
`rev40549-rev40826`, built 2026-03-07), fetched from a pristine copy on
GitHub ([sormy/swt6621s](https://github.com/sormy/swt6621s), branch
`kickpi-rk356x-linux-2026092909`). The driver and firmware in the Luckfox
Aura SDK (firmware `rev35676-rev35713`, 2025-04-18) stop receiving after
10-15 minutes idle: the chip goes into power save and no longer picks up the
frames the access point buffers for it, while it still transmits. Seen
against a Qualcomm ath11k access point on 5 GHz (802.11ax, DTIM 2); turning
off the TWT request in the driver did not help. With the KickPi release the
same setup ran 36 minutes idle without a stall, with round trips of 4-6 ms instead of 70-80 ms.

## Boot chain

```
BootROM
  -> idblock @ 32 KiB (rkbin DDR init + vendor SPL, Rockchip "RKNS" format)
  -> partition "uboot" @ 2 MiB: FIT with U-Boot, TF-A and OP-TEE
  -> partition "boot": Rockchip boot.img (Image + dtb + resource)
  -> rootfs (found by PARTUUID) -> systemd
```

Layout (`files/wic/luckfox-aura.wks.in`), GPT as in the Luckfox SDK: the raw
idblock, then `uboot`, `boot`, `rootfs` (2 GiB) and `data`, which grows to
fill the medium on first boot. The image is a `.wic` for the eMMC or a
microSD card.

## Flashing

Over the USB-C OTG port, in maskrom mode, with
[`rkdeveloptool`](https://github.com/rockchip-linux/rkdeveloptool):

1. Hold **BOOT** and tap **RST**. The board shows up as `Loader` (U-Boot's
   rockusb); from a running image, `reboot loader` does the same.
2. `rkdeveloptool rd 3` switches it to `Maskrom`. Go through maskrom every
   time: rockusb only writes the first 32 MiB correctly.
3. `rkdeveloptool db loader.bin` (from the deploy directory).
4. `rkdeveloptool wl 0 luckfox-image-luckfox-aura.rootfs.wic`, then
   `rkdeveloptool rd`.

To replace only the kernel, write `boot.img` to the `boot` partition
instead: `rkdeveloptool wl 12288 boot.img`.

Or write the `.wic` to a microSD card with `bmaptool`.

## Logging in

The OTG cable also carries a network link (USB NCM gadget): the board is
`192.168.7.1` and hands the host an address. The debug UART
runs at 1500000 baud.

## Status

| Function | State |
|---|---|
| eMMC boot | Works |
| Network over the OTG cable | Works |
| Wi-Fi (VS6621S80 on SDIO) | Works, with KickPi's driver 2.0.260303 and firmware rev40549-40826 (see below) |
| Camera: OV5647 module on CSI0 through the ISP | Works, see below |
| Hardware H.264/H.265 encoder | Works: 1296x972 H.264 at about 125 fps |
| UART4 on header pins 8 (TX) and 10 (RX) | Enabled as `/dev/ttyS4` |
| Gigabit Ethernet | Not working yet: the kernel logs `cannot get clock clk_mac_speed`; links come up but pass no traffic |
| Display (DSI), HDMI-in, NPU | Not tested |

## Fixes carried by this layer

- Three kernel patches in `recipes-kernel/linux/files/aura/`: a higher drive
  strength for the eMMC/SD controller and the USB-C data switch, both from
  the Luckfox Aura SDK, and the OV5647 driver on Rockchip's camera pipeline
  (below).
- Two vendor build traps fail the build instead of producing an image that
  does not boot: the idblock must be the new "RKNS" format (the U-Boot
  recipe checks it), and the kernel's `boot.img` must be a FIT image, which
  needs `BOOT_ITS` set (the kernel recipe checks it).
- U-Boot falls back to rockusb when booting fails, so a broken image shows
  up as `Loader` on USB and can be reflashed without buttons.

## Camera

`rv1126b-luckfox-aura-cam-ov5647.dtsi` describes an OV5647 module (tested
with an Arducam UC-439, 2 lanes, IR-cut) on CSI0, and patch 0003 makes the
mainline `ov5647` driver work with Rockchip's camera pipeline.

There is no Rockchip tuning for the OV5647, so `ov5647-iq.py` derives one
at build time from the SC450AI's tuning in the rkaiq tree. It swaps in the
OV5647's sensor values, black level and white balance (from Raspberry Pi's
OV5647 tuning), shifts the noise reduction two ISO steps and turns down the
processing that amplifies the sensor's faint column pattern. The script's
docstring has the measurements behind each choice.

`aura-camera-tools` installs three scripts:

| Script | Does |
|---|---|
| `cam-live.sh [w h [sensor_w sensor_h]]` | streams ISP-processed NV12 to stdout |
| `cam-h264.sh [w h [kbit/s [sensor_w sensor_h]]]` | the same through the hardware H.264 encoder |
| `cam-isp.sh [frames [file]]` | captures N processed frames to a file |

Live view on a Linux host, over the OTG link:

```bash
ssh root@192.168.7.1 cam-h264.sh | mpv --demuxer-lavf-format=h264 --profile=low-latency --untimed -
```

## Provenance

The board DTS, kernel defconfig and two of the kernel patches come from the
Luckfox Aura SDK (202611). Kernel, U-Boot, `rkbin` and the video encoder
library ([`rockchip-linux/mpp`](https://github.com/rockchip-linux/mpp)) are
Rockchip's public repositories. The OV5647 black level and white balance come
from Raspberry Pi's tuning in libcamera.
