SUMMARY = "Seekwave SWT6621S (VS6621S80) SDIO Wi-Fi driver and firmware, Luckfox Aura"
DESCRIPTION = "Out-of-tree Seekwave platform (skw_sdio_lite) and Wi-Fi \
(swt6621s_wifi) modules plus the chip firmware, driver 2.0.260303.eb237de \
with firmware rev40549-40826 (2026-03-07), from KickPi's RK356x Linux SDK. \
The Luckfox Aura SDK's older driver and firmware (rev35676-35713) stop \
receiving unicast after 10-15 minutes idle in power save; this release \
does not."
LICENSE = "GPL-2.0-only & Proprietary"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/GPL-2.0-only;md5=801f80980d171dd6425610833a22dbe6"

# A pristine copy of the driver and firmware from KickPi's SDK tarball
# rk356x-linux-2026092909; its README names the source and how to check it.
SRC_URI = "git://github.com/sormy/swt6621s.git;protocol=https;branch=kickpi-rk356x-linux-2026092909 \
    file://0001-swt6621s_wifi-sta-he-parameter.patch"
SRCREV = "baed8df8972ca06e21c376a521e18c069e774cd1"
S = "${UNPACKDIR}/${BB_GIT_DEFAULT_DESTSUFFIX}/external/rkwifibt/drivers/ea6x21qx"

COMPATIBLE_MACHINE = "^luckfox-aura$"

inherit module

# Same switches as the driver's top Makefile (skw_bsp + skw_wifi targets).
SKW_FLAGS = "-I${S}/include/linux/platform_data -DCONFIG_SWT6621S_REGD_SELF_MANAGED -DCONFIG_SEEKWAVE_PLD_RELEASE"

do_configure() {
    # Stale build output in the Luckfox SDK's tree; harmless when absent.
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

    # The driver requests these by bare name. The NV file is the shared-antenna
    # one, unlike the SDK's insmod_wifi.sh: with the stand-alone file Bluetooth
    # listens on the module's pin 5 (socket ANT1) and hears nothing, on either
    # firmware and with either antenna; shared, it hears through ANT2.
    install -d ${D}${nonarch_base_libdir}/firmware
    install -m 0644 ${S}/firmware/SDIO-Firmware/SWT6621S_DRAM_SDIO.bin \
        ${S}/firmware/SDIO-Firmware/SWT6621S_IRAM_SDIO.bin \
        ${S}/firmware/SDIO-Firmware/SWT6621S_NV_SDIO.ini \
        ${S}/firmware/SDIO-Firmware/SWT6621S_SEEKWAVE_R*.ini \
        ${D}${nonarch_base_libdir}/firmware/
    # The R00001 RF file and its .ini as a pair, from RF_BIN: the .ini one
    # folder up belongs to another RF file.
    install -m 0644 ${S}/firmware/SDIO-Firmware/RF_BIN/SWT6621S_SEEKWAVE_R00001.bin \
        ${S}/firmware/SDIO-Firmware/RF_BIN/SWT6621S_SEEKWAVE_R00001.ini \
        ${D}${nonarch_base_libdir}/firmware/
    install -m 0644 ${S}/firmware/SDIO-Firmware/NV_BIN/SWT6621S_NV_SDIO_SHARE.bin \
        ${D}${nonarch_base_libdir}/firmware/SWT6621S_NV_SDIO.bin
}

PACKAGES =+ "${PN}-firmware"
FILES:${PN}-firmware = "${nonarch_base_libdir}/firmware"
LICENSE:${PN}-firmware = "Proprietary"
RDEPENDS:${PN} += "${PN}-firmware"
