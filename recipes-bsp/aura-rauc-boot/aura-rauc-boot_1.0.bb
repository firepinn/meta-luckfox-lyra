SUMMARY = "RAUC A/B boot glue for the Luckfox Aura"
DESCRIPTION = "The U-Boot boot.scr that picks root filesystem slot A or B from \
the BOOT_ORDER/BOOT_x_LEFT environment and boots that slot's kernel FIT, and \
the fw_env.config through which RAUC (fw_setenv) changes those counters."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI = " \
    file://boot.cmd \
    file://boot.its \
    file://fw_env.config \
"
S = "${UNPACKDIR}"
B = "${WORKDIR}/build"
do_compile[cleandirs] = "${B}"

DEPENDS = "u-boot-tools-native dtc-native"

inherit deploy

COMPATIBLE_MACHINE = "^luckfox-aura$"
PACKAGE_ARCH = "${MACHINE_ARCH}"

do_configure[noexec] = "1"

do_compile() {
    # The vendor U-Boot (2017.09) runs a script's comment lines as commands
    # ("Unknown command '('"), so the comments stay in boot.cmd only.
    sed -e '/^[[:space:]]*#/d' -e '/^[[:space:]]*$/d' ${S}/boot.cmd > ${B}/boot.cmd.out
    ! grep -q '#' ${B}/boot.cmd.out || bbfatal "boot.cmd has a '#' outside a comment line"
    # It has no legacy image support either: boot.scr is a FIT, and U-Boot
    # runs its image "script" (source ${scriptaddr}:script, patch 0005).
    cp ${S}/boot.its ${B}/boot.its
    cd ${B}
    mkimage -f boot.its boot.scr
}

do_install() {
    install -D -m 0644 ${S}/fw_env.config ${D}${sysconfdir}/fw_env.config
}

do_deploy() {
    install -D -m 0644 ${B}/boot.scr ${DEPLOYDIR}/boot.scr
}
addtask deploy after do_compile before do_build

FILES:${PN} = "${sysconfdir}/fw_env.config"
