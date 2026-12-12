SUMMARY = "Live view and capture scripts for the Luckfox Aura camera"
DESCRIPTION = "cam-live.sh streams ISP-processed NV12 to stdout, cam-h264.sh \
the same through the hardware H.264 encoder, cam-isp.sh captures N frames."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI = "file://cam-live.sh file://cam-h264.sh file://cam-isp.sh"
S = "${UNPACKDIR}"

COMPATIBLE_MACHINE = "^luckfox-aura$"

do_install() {
    install -d ${D}${bindir}
    install -m 0755 ${S}/cam-live.sh ${S}/cam-h264.sh ${S}/cam-isp.sh ${D}${bindir}/
}

RDEPENDS:${PN} = "v4l-utils media-ctl camera-engine-rkaiq rockchip-mpp-tests"
