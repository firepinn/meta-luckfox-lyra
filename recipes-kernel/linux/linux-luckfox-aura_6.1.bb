# Rockchip vendor BSP kernel 6.1 for the Luckfox Aura (RV1126B).
#
# Mainline Linux has no RV1126B device tree or clock driver yet, so the kernel
# is Rockchip's public develop-6.1 tree. SRCREV is the commit the Luckfox Aura
# SDK (202611) branched from: its kernel is this commit plus Luckfox's board
# files, and the diff is exactly those files plus the changes carried below.
# Luckfox's other changes (DSI panel touch and backlight drivers, an MIA1321
# sensor driver, a configfs DT-overlay driver, boot logos) are not needed to
# boot the board and are left out.

SUMMARY = "Rockchip vendor BSP kernel 6.1 for the Luckfox Aura (RV1126B)"
HOMEPAGE = "https://github.com/rockchip-linux/kernel"

LICENSE = "GPL-2.0-only"
LIC_FILES_CHKSUM = "file://COPYING;md5=6bc538ed5bd9a7fc9398086aedcd7e46"

SRC_URI = " \
    git://github.com/rockchip-linux/kernel.git;protocol=https;nobranch=1 \
    file://aura/rv1126b_luckfox_defconfig \
    file://aura/rv1126b-luckfox-aura.dts \
    file://aura/rv1126b-luckfox-aura.dtsi \
    file://aura/rv1126b-luckfox-aura-cam-csi0.dtsi \
    file://aura/rv1126b-luckfox-aura-cam-csi1.dtsi \
    file://aura/rv1126b-luckfox-aura-dual-cam.dtsi \
    file://aura/rv1126b-luckfox-aura-dsi.dtsi \
    file://aura/rv1126b-luckfox-aura-hdmiin.dtsi \
    file://aura/rv1126b-luckfox-aura-cam-ov5647.dtsi \
    file://aura/rv1126b-luckfox-aura-uart4.dtsi \
    file://aura/0001-arm64-dts-rockchip-rv1126b-raise-sdmmc1-drive-strength.patch \
    file://aura/0002-usb-typec-husb311-drive-an-optional-sw-gpio.patch \
    file://aura/0003-media-i2c-ov5647-work-with-the-Rockchip-camera-pipeline.patch \
    file://aura/usb-gadget.cfg \
    file://aura/camera.cfg \
    file://aura/encoder.cfg \
    file://aura/rauc.cfg \
    file://aura/preempt.cfg \
    file://systemd.cfg \
"
SRCREV = "18a1dd9d033bb89ec7f7f1587b6caa3563661746"

# Must match the tree's Makefile, or modules install under the wrong
# /lib/modules/<ver> (see linux-luckfox-lyra).
LINUX_VERSION ?= "6.1.141"
PV = "${LINUX_VERSION}+git"

DEPENDS += "openssl-native util-linux-native lz4-native u-boot-tools-native dtc-native python3-native"

inherit kernel python3native

S = "${UNPACKDIR}/${BP}"

COMPATIBLE_MACHINE = "^luckfox-aura$"

INSANE_SKIP:${PN}-src += "buildpaths"

do_configure:prepend() {
    # The vendor scripts (mkimg and friends) call "python"; as Rockchip's own
    # layer does, point them at python3.
    for f in $(grep -rIl '^#!.*python' ${S}/scripts); do
        sed -i -e '1s|^#!.*python[23]*|#!/usr/bin/env python3|' "$f"
    done

    dtsdir="${S}/arch/arm64/boot/dts/rockchip"
    [ -f "$dtsdir/rv1126b.dtsi" ] || bbfatal "rv1126b.dtsi missing at SRCREV ${SRCREV}"
    install -m 0644 ${UNPACKDIR}/aura/*.dts ${UNPACKDIR}/aura/*.dtsi "$dtsdir/"
}

LUCKFOX_KERNEL_CFGS = "systemd.cfg aura/usb-gadget.cfg aura/camera.cfg aura/encoder.cfg aura/rauc.cfg aura/preempt.cfg"

do_configure() {
    install -d ${B}
    cp ${UNPACKDIR}/aura/rv1126b_luckfox_defconfig ${B}/.config
    for cfg in ${LUCKFOX_KERNEL_CFGS}; do
        ${S}/scripts/kconfig/merge_config.sh -m -O ${B} ${B}/.config "${UNPACKDIR}/$cfg"
    done
    oe_runmake -C ${S} O=${B} olddefconfig

    for sym in CONFIG_EXT4_FS CONFIG_MMC_DW_ROCKCHIP CONFIG_STMMAC_ETH CONFIG_DEVTMPFS \
               CONFIG_CGROUPS CONFIG_FHANDLE CONFIG_USB_CONFIGFS_NCM CONFIG_VIDEO_OV5647 \
               CONFIG_DM_VERITY CONFIG_BLK_DEV_LOOP CONFIG_SQUASHFS CONFIG_PREEMPT; do
        grep -q "^${sym}=y" ${B}/.config || bbfatal "$sym must be built in for ${MACHINE}"
    done
}

# Rockchip's boot.img: a FIT of Image.lz4, the board DTB and the resource
# image, made by the vendor tree's scripts/mkimg (the "<dtb>.img" target).
# Each RAUC slot carries it in /boot (package kernel-bootimg); the A/B boot
# script (aura-rauc-boot) loads it from the slot it boots and runs boot_fit.
do_compile:append() {
    oe_runmake -C ${S} O=${B} MAKE_MODULES=n MKIMAGE=mkimage BOOT_ITS=${S}/boot.its rv1126b-luckfox-aura.img
    [ -f ${B}/boot.img ] || bbfatal "scripts/mkimg did not produce boot.img"
    # Without BOOT_ITS mkimg silently falls back to an Android boot image,
    # which this U-Boot's boot_fit cannot load.
    [ "$(head -c 4 ${B}/boot.img | od -An -tx1 | tr -d ' ')" = "d00dfeed" ] || \
        bbfatal "boot.img is not a FIT image"
}

do_install:append() {
    install -D -m 0644 ${B}/boot.img ${D}/${KERNEL_IMAGEDEST}/boot.img
}

PACKAGES =+ "${KERNEL_PACKAGE_NAME}-bootimg"
FILES:${KERNEL_PACKAGE_NAME}-bootimg = "/${KERNEL_IMAGEDEST}/boot.img"

do_deploy:append() {
    install -m 0644 ${B}/boot.img ${DEPLOYDIR}/boot.img
}
