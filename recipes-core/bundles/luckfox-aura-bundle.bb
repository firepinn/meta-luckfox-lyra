# RAUC update bundle for the Luckfox Aura: the whole root filesystem (with its
# /boot/boot.img kernel FIT) for the inactive A/B slot.
#
#   bitbake luckfox-aura-bundle
#   scp -O tmp/deploy/images/luckfox-aura/luckfox-aura-bundle-luckfox-aura.raucb root@aura:/data/
#   ssh root@aura 'rauc install /data/luckfox-aura-bundle-luckfox-aura.raucb && reboot'
#
# Signing: RAUC_KEY_FILE / RAUC_CERT_FILE are set in the build's local.conf and
# must chain to the CA installed on the target (/usr/lib/rauc/ca.cert.pem).

SUMMARY = "Luckfox Aura RAUC update bundle"
LICENSE = "MIT"

inherit bundle

COMPATIBLE_MACHINE = "^luckfox-aura$"

RAUC_BUNDLE_COMPATIBLE = "luckfox-aura"
RAUC_BUNDLE_FORMAT = "verity"
RAUC_BUNDLE_DESCRIPTION = "Luckfox Aura root filesystem"
RAUC_BUNDLE_VERSION = "${DISTRO_VERSION}-${DATETIME}"
RAUC_BUNDLE_VERSION[vardepsexclude] = "DATETIME"

RAUC_BUNDLE_SLOTS = "rootfs"
RAUC_SLOT_rootfs = "luckfox-image"
RAUC_SLOT_rootfs[fstype] = "ext4"
