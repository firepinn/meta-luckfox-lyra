# Rockchip vendor U-Boot (next-dev, 2017.09) for the Luckfox Aura (RV1126B).
#
# Mainline U-Boot has no RV1126B support. SRCREV is the public next-dev commit
# the Luckfox Aura SDK (202611) branched from; Luckfox's own changes on top
# (a DSI backlight driver and logo ordering) are display-only and left out, so
# the board boots from the stock rv1126b_defconfig, without the SDK's IPC
# fragment (that one keeps the partition table in a raw environment block
# instead of a GPT).
#
# Built the way Rockchip's own Yocto layer (JeffyCN/meta-rockchip,
# u-boot-rockchip.bb, MIT) builds it: OE's u-boot.inc compiles U-Boot, then
# the tree's make.sh, stripped of its own build steps, packs
#   idblock.img -- rkbin DDR init + U-Boot SPL, raw at 32 KiB
#   uboot.img   -- FIT of U-Boot + TF-A (bl31) + OP-TEE (bl32) for SPL
#   loader.bin  -- maskrom download loader for rkdeveloptool/upgrade_tool

require recipes-bsp/u-boot/u-boot.inc
require recipes-bsp/u-boot/u-boot-common.inc

inherit python3-dir

SUMMARY = "Rockchip vendor U-Boot 2017.09 for the Luckfox Aura (RV1126B)"
HOMEPAGE = "https://github.com/rockchip-linux/u-boot"

PROVIDES = "virtual/bootloader"

LIC_FILES_CHKSUM = "file://Licenses/README;md5=a2c678cfd4a4d97135585cad908541c6"

SRC_URI = " \
    git://github.com/rockchip-linux/u-boot.git;protocol=https;nobranch=1 \
    git://github.com/rockchip-linux/rkbin.git;protocol=https;branch=master;name=rkbin;destsuffix=rkbin \
    file://aura/0001-kbuild-use-fmacro-prefix-map-to-make-__FILE__-a-rela.patch \
    file://aura/0002-Revert-Makefile-enable-Werror-option.patch \
"
SRCREV = "148e45c531d1c923ac3dda50c5d608beadab5b85"
# The rkbin commit the Luckfox Aura SDK (202611) pins.
SRCREV_rkbin = "094fb0b6147a8f74a54705b23e27fd240ba3bce4"
SRCREV_FORMAT = "default_rkbin"

PV = "2017.09+git"

COMPATIBLE_MACHINE = "^luckfox-aura$"

UBOOT_MACHINE = "rv1126b_defconfig"
RK_SOC_FAMILY = "rv1126b"

DEPENDS += "bc-native dtc-native ${PYTHON_PN}-native coreutils-native ${PYTHON_PN}-pyelftools-native"

# The rkbin blobs are prebuilt.
LICENSE_FLAGS = "commercial"

do_configure:prepend() {
    # make.sh expects rkbin at ../rkbin relative to where it runs (${B}).
    ln -rsfn ${UNPACKDIR}/rkbin ${B}/../rkbin

    for s in $(grep -rIl python ${S}); do
        sed -i -e '1s|^#!.*python[23]*|#!/usr/bin/env ${PYTHON_PN}|' $s
    done

    # make.sh: keep only the packing; OE builds U-Boot itself.
    sed -i -e '/^select_tool/d' -e '/^clean/d' -e '/^\t*make/d' \
        -e '/which python2/{n;n;s/exit 1/true/}' ${S}/make.sh
    sed -i "s/PLAT=.*/PLAT=${RK_SOC_FAMILY}/" ${S}/make.sh

    [ ! -e "${S}/.config" ] || make -C ${S} mrproper

    # If the kernel cannot be booted, fall back to rockusb instead of hanging:
    # the board then shows up as "Loader" on the OTG port and can be reflashed
    # without the BOOT button.
    grep -q 'rockusb 0' ${S}/include/configs/rv1126b_common.h || \
        sed -i 's|^\(\t"boot_android ${devtype} ${devnum};"\)$|\1 "rockusb 0 ${devtype} ${devnum};"|' \
            ${S}/include/configs/rv1126b_common.h
    grep -q 'rockusb 0' ${S}/include/configs/rv1126b_common.h || bbfatal "could not add the rockusb fallback"
}

do_compile:append() {
    cd ${B}
    for d in make.sh scripts configs arch/arm/mach-rockchip; do
        cp -rT ${S}/$d $d
    done

    # The IPC loader ini is the one with CREATE_IDB=true: boot_merger then also
    # writes the new-format (RKNS) idblock the RV1126B bootrom needs. The SDK
    # picks the same ini through rv1126b-ipc.config; --spl-new swaps in our SPL.
    ./make.sh ${RK_SOC_FAMILY} --spl-new ${B}/../rkbin/RKBOOT/RV1126BMINIALL_IPC.ini
    [ -f uboot.img ] || bbfatal "make.sh did not produce uboot.img"
    ls *_download_*.bin >/dev/null 2>&1 || bbfatal "make.sh did not produce the USB loader"
    ls *_idblock_*.img >/dev/null 2>&1 || bbfatal "make.sh did not produce idblock.img"
    ln -sf *_download_*.bin loader.bin
    ln -sf *_idblock_*.img idblock.img
    [ "$(head -c 4 idblock.img)" = "RKNS" ] || bbfatal "idblock.img is not a new-format (RKNS) idblock"
}

UBOOT_BINARY = "uboot.img"

do_deploy:append() {
    cd ${B}
    for f in idblock.img loader.bin; do
        install -m 0644 "$(readlink -f $f)" ${DEPLOYDIR}/$f
    done
}
