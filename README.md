# meta-luckfox-lyra

Yocto BSP layer for three Luckfox boards. Each machine builds `luckfox-image`:
a bootable image with OpenSSH, systemd and drivers for the board's peripherals.

| Board | SoC | Machines | Kernel | U-Boot | Board page |
|---|---|---|---|---|---|
| Lyra Pi | Rockchip RK3506B (3x Cortex-A7 + Cortex-M0) | `luckfox-lyra-pi-a`, `luckfox-lyra-pi-b` | Rockchip vendor 6.6 | mainline 2026.04 | [docs/LYRA-PI.md](docs/LYRA-PI.md) |
| Lyra PLC | Rockchip RK3506B | `luckfox-lyra-plc` | Rockchip vendor 6.6 | mainline 2026.04 | [docs/LYRA-PLC.md](docs/LYRA-PLC.md) |
| Aura | Rockchip RV1126B (4x Cortex-A53, ISP, NPU) | `luckfox-aura` | Rockchip vendor 6.1 | Rockchip vendor 2017.09 | [docs/AURA.md](docs/AURA.md) |

The Lyra Pi and Lyra PLC share the RK3506 kernel, U-Boot and most fixes; the
PLC adds its field buses, LCD and RAUC A/B updates. The Aura is a separate
platform built from Rockchip's RV1126B vendor trees, with a camera pipeline
and the hardware video encoder. Each board page covers flashing, boot chain,
peripheral status and the fixes this layer carries for that board.

Self-contained: the layer pins its own dependencies and carries its own build
templates, so you can delete everything except this repository, re-clone, and
rebuild.

## Quick start

```bash
git clone <this-repo> meta-luckfox-lyra
./meta-luckfox-lyra/scripts/setup.sh        # clones pinned deps, generates build/conf
. ./openembedded-core/oe-init-build-env build
bitbake luckfox-image
```

The template builds the Lyra Pi B. For another board, set `MACHINE` in
`build/conf/local.conf` to one of the machines above. The Aura's camera tuning
and Wi-Fi driver come from the Luckfox Aura SDK as two local tarballs, set in
`local.conf` as well; [docs/AURA.md](docs/AURA.md) says how to make them.
Without them the Aura image still builds and boots.

`setup.sh` clones bitbake, openembedded-core, meta-yocto, meta-openembedded,
meta-arm and meta-rauc as siblings at **pinned revisions** (Yocto 6.0
"wrynose"; there is no poky combined repository any more) and generates
`build/conf` from `conf/templates/default/`. It is idempotent, and it will not overwrite an existing `build/conf`.

This is a **pure BSP layer** (machines + recipes, no distro of its own), which
is what `yocto-check-layer` wants and keeps it easy to drop into an existing
distro. The distro-level policy the image needs — systemd, no x11/wayland, no
ptest — therefore lives in `conf/templates/default/local.conf.sample`, which is
part of the layer, so regenerating `build/conf` reproduces it exactly.

Prefer kas? `kas build meta-luckfox-lyra/kas/luckfox-lyra-pi.yml` — same
revisions (Lyra Pi only).

Resulting layout:

```
<workspace>/
  bitbake/              pinned (yocto-6.0.4)
  openembedded-core/    pinned (yocto-6.0.4)
  meta-yocto/           pinned (yocto-6.0.4; meta-poky)
  meta-openembedded/    pinned (wrynose)
  meta-arm/             pinned (wrynose; meta-arm-toolchain)
  meta-rauc/            pinned (wrynose)
  meta-luckfox-lyra/    this layer
  build/                generated from conf/templates/default/
```

Host packages needed (Fedora/Nobara): `gawk make wget tar bzip2 gzip python3
unzip perl patch diffutils diffstat git cpp gcc gcc-c++ glibc-devel texinfo
chrpath ccache socat python3-pexpect findutils which file cpio python3-pip xz
python3-GitPython python3-jinja2 SDL-devel rpcgen mesa-libGL-devel zstd lz4
libacl rsync bc dtc` plus the usual `perl-*` modules.

## Logging in

| Board | Serial console | Network |
|---|---|---|
| Lyra Pi | UART0 on the 40-pin header, **115200 8N1**, `ttyS0` | Ethernet (DHCP) |
| Lyra PLC | UART0 on the debug header, `ttyS0`: U-Boot at 1500000, the kernel at 115200 | Ethernet (DHCP); USB-C network gadget, board at `192.168.7.1` |
| Aura | debug connector, **1500000 8N1**, `ttyFIQ0` | USB-C network gadget, board at `192.168.7.1`; Wi-Fi |

On the Lyra boards the DTS leaves Rockchip's fiq-debugger disabled, so the
console is a plain 8250 port and *not* `ttyFIQ0`; the Aura keeps the vendor's
fiq-debugger. The USB network gadget gives the host an address by DHCP.

**SSH:** `ssh root@<ip>` with a key: set
`LUCKFOX_ROOT_AUTHORIZED_KEYS = "/path/to/key.pub"` in `conf/local.conf`.

Root login follows the Yocto defaults: root has no password, so neither the
console nor ssh accepts a password for it, and OpenSSH lets root in with a key
only. For a bench board, Yocto's development features open it up:

```
EXTRA_IMAGE_FEATURES += "allow-empty-password empty-root-password allow-root-login"
```

(root with an empty password on the console and over ssh -- never on an
untrusted network).

## How much is mainline?

| Component | Lyra Pi, Lyra PLC (RK3506) | Aura (RV1126B) |
|---|---|---|
| Build system | Yocto **6.0 wrynose** (OE-Core + meta-poky) + meta-openembedded: upstream | same |
| U-Boot | **v2026.04** + in-flight RK3506 board support: mainline-based | Rockchip vendor **2017.09** (`next-dev`): vendor BSP |
| Kernel | Rockchip vendor **6.6.89** (`rockchip-linux/kernel`): vendor BSP | Rockchip vendor **6.1.141** (`develop-6.1`): vendor BSP |
| DDR init / TF-A / OP-TEE | Rockchip `rkbin` blobs: proprietary (unavoidable) | same |
| Camera 3A, Wi-Fi driver | — | from the Luckfox Aura SDK (local tarballs, not in this layer) |

Nothing upstream boots the RK3506 yet: mainline Linux has its drivers but no
device tree, while mainline U-Boot has the SoC port, so the Lyra boards run
mainline U-Boot on Rockchip's vendor kernel
([docs/LYRA-PI.md](docs/LYRA-PI.md#how-much-is-mainline)). Mainline has no
RV1126B support yet (only pinctrl patches in review for Linux, nothing in
U-Boot), so the Aura builds Rockchip's public vendor kernel and U-Boot at the
commits the Luckfox Aura SDK branched from, with Luckfox's board files carried
in this layer.

## Documentation

| Page | Covers |
|---|---|
| [docs/LYRA-PI.md](docs/LYRA-PI.md) | Lyra Pi: machines, flashing, boot chain, peripherals, fixes, provenance |
| [docs/LYRA-PLC.md](docs/LYRA-PLC.md) | Lyra PLC: hardware map, field buses, fixes, recovery, RAUC A/B updates |
| [docs/AURA.md](docs/AURA.md) | Aura: sources, SDK tarballs, flashing, status, camera and encoder |
| [docs/CORTEX-M0.md](docs/CORTEX-M0.md) | The RK3506's Cortex-M0 sidecar: remoteproc driver, firmware, status block |

## Maintainer and patches

Maintainer: firepinn

Open a pull request or an issue.
Please keep the layer's existing conventions:

- One logical change per patch, with the commit message saying *why* rather
  than restating the diff.
- Anything carried against an upstream project goes in as a real patch file in
  `recipes-*/*/files/`, with a commit message stating the symptom, the cause and
  the evidence -- not as a `sed` in a recipe task. The three patches under
  `recipes-kernel/rk3506-rproc/files/` are the pattern to follow.
- Hardware claims need hardware evidence. Every fix listed above was verified on
  a board, and several earlier attempts were discarded because measurement
  contradicted them; the register dumps and timings in the commit messages and
  in `docs/` are there so the next person can re-check rather than re-derive.
- Run `yocto-check-layer` before sending. It needs the dependency layers passed
  explicitly and its own build directory:

      yocto-check-layer --dependency \
          ../meta-openembedded/meta-oe ../meta-arm/meta-arm-toolchain \
          -- ../meta-luckfox-lyra

  Do not set `MACHINE` in the environment when running it: it builds `world`
  for the default machine first, and a board `MACHINE` makes that baseline
  fail before the layer is even tested.

## License

Layer metadata is MIT (`COPYING.MIT`). Three things in the tree are not:

- `recipes-kernel/linux/files/*.dts*`, `rk3506_luckfox_defconfig` and the
  Aura's `recipes-kernel/linux/files/aura/` (DTS, `rv1126b_luckfox_defconfig`,
  kernel patches) are derived from Rockchip / Luckfox sources and carry their
  original licenses: `GPL-2.0-or-later OR MIT` where the file says so, the
  kernel's GPL-2.0 otherwise.
- `recipes-kernel/linux/files/ch182h.c` is `GPL-2.0-only`, as a Linux driver
  must be.
- `recipes-connectivity/aic8800dc/files/` holds redistributable-at-best
  proprietary AIC8800DC firmware blobs, vendored so that wireless works out of
  the box on the `-W` board variants.

The Aura's proprietary parts (the rkaiq 3A libraries and the Wi-Fi driver
firmware) are not in the layer at all: their recipes build from tarballs you
make from the Luckfox SDK.

The AIC8800DC blobs are the main thing that keeps this layer from being
upstream-ready: the blobs
have no clear redistribution grant, and vendoring binaries into layer metadata
is not how upstream layers ship firmware. The fix is to fetch them from a
declared upstream URL with checksums instead, at the cost of the recipe needing
network access. Nothing else in the layer depends on them -- the non-wireless
A and B boards never pull that recipe in.
