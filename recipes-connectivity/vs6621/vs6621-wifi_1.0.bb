SUMMARY = "Seekwave SWT6621S (VS6621S80) SDIO Wi-Fi driver and firmware, Luckfox Aura"
DESCRIPTION = "Out-of-tree Seekwave platform (skw_sdio_lite) and Wi-Fi \
(swt6621s_wifi) modules plus the chip firmware, as shipped in the Luckfox \
Aura SDK (sysdrv/drv_ko/wifi, vs6621/). The sources are not published by \
Seekwave or Luckfox, so they are not fetched here: point \
LUCKFOX_VS6621_TARBALL at a tarball of that directory (top folder vs6621/), \
e.g. made with \
'git archive --prefix=vs6621/ <rev>:vs6621 | gzip -n > vs6621.tar.gz' \
in the SDK's drv_ko/wifi project."
LICENSE = "GPL-2.0-only & Proprietary"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/GPL-2.0-only;md5=801f80980d171dd6425610833a22dbe6"

LUCKFOX_VS6621_TARBALL ??= ""

python () {
    if not d.getVar('LUCKFOX_VS6621_TARBALL'):
        raise bb.parse.SkipRecipe("set LUCKFOX_VS6621_TARBALL to the Luckfox SDK's vs6621 tarball")
}

SRC_URI = "file://${LUCKFOX_VS6621_TARBALL}"
S = "${UNPACKDIR}/vs6621"

COMPATIBLE_MACHINE = "^luckfox-aura$"

inherit module

# Same switches as the SDK's vs6621/Makefile (skw_bsp + skw_wifi targets).
SKW_FLAGS = "-I${S}/include/linux/platform_data -DCONFIG_SWT6621S_REGD_SELF_MANAGED -DCONFIG_SEEKWAVE_PLD_RELEASE"

do_configure() {
    # Stale build output committed to the SDK tree.
    rm -f ${S}/drivers/seekwaveplatform_lite/built-in.a ${S}/drivers/seekwaveplatform_lite/modules.builtin
}

do_compile() {
    unset CFLAGS CPPFLAGS CXXFLAGS LDFLAGS
    # The log macros use __FILE__: keep build paths out of the modules.
    export KCFLAGS="${DEBUG_PREFIX_MAP} -ffile-prefix-map=${STAGING_KERNEL_DIR}=/usr/src/kernel -ffile-prefix-map=${STAGING_KERNEL_BUILDDIR}=/usr/src/kernel"
    oe_runmake -C ${STAGING_KERNEL_DIR} O=${STAGING_KERNEL_BUILDDIR} \
        M=${S}/drivers/seekwaveplatform_lite \
        skw_extra_flags="${SKW_FLAGS}" \
        CONFIG_SEEKWAVE_BSP_DRIVERS=m CONFIG_SKW_BT=m CONFIG_SKW_BSP_UCOM=m CONFIG_SKW_SDIOHAL=m \
        modules
    oe_runmake -C ${STAGING_KERNEL_DIR} O=${STAGING_KERNEL_BUILDDIR} \
        M=${S}/drivers/swt6621s_wifi \
        skw_extra_flags="${SKW_FLAGS}" \
        skw_extra_symbols=${S}/drivers/seekwaveplatform_lite/Module.symvers \
        KBUILD_EXTRA_SYMBOLS=${S}/drivers/seekwaveplatform_lite/Module.symvers \
        CONFIG_WLAN_VENDOR_SWT6621S=m \
        modules
}

do_install() {
    install -d ${D}${nonarch_base_libdir}/modules/${KERNEL_VERSION}/extra
    install -m 0644 ${S}/drivers/seekwaveplatform_lite/skw_sdio_lite.ko \
        ${S}/drivers/swt6621s_wifi/swt6621s_wifi.ko \
        ${D}${nonarch_base_libdir}/modules/${KERNEL_VERSION}/extra/

    # The driver requests these by bare name. As the SDK's insmod_wifi.sh
    # does, the stand-alone (no shared antenna) NV file is the default.
    install -d ${D}${nonarch_base_libdir}/firmware
    install -m 0644 ${S}/firmware/SDIO-Firmware/SWT6621S_DRAM_SDIO.bin \
        ${S}/firmware/SDIO-Firmware/SWT6621S_IRAM_SDIO.bin \
        ${S}/firmware/SDIO-Firmware/SWT6621S_SEEKWAVE_R*.bin \
        ${S}/firmware/SDIO-Firmware/SWT6621S_SEEKWAVE_R*.ini \
        ${D}${nonarch_base_libdir}/firmware/
    install -m 0644 ${S}/firmware/SDIO-Firmware/SWT6621S_NV_SDIO_ALONE.bin \
        ${D}${nonarch_base_libdir}/firmware/SWT6621S_NV_SDIO.bin
}

PACKAGES =+ "${PN}-firmware"
FILES:${PN}-firmware = "${nonarch_base_libdir}/firmware"
LICENSE:${PN}-firmware = "Proprietary"
RDEPENDS:${PN} += "${PN}-firmware"
