# Luckfox Aura RAUC A/B bootchooser (U-Boot script, RAUC's uboot scheme).
#
# U-Boot runs this from partition 3 (patch 0005 of u-boot-luckfox-aura).
# Slot A = partition 4 (rootfs_a), slot B = partition 5 (rootfs_b); each slot
# carries its own kernel FIT (Image, DTB, resource) in /boot/boot.img.
# BOOT_ORDER lists slots by priority; each try of a slot costs one BOOT_x_LEFT.
# setexpr stores the counters in hex (0x2) and test reads base 10, so the
# counters are compared with itest, which reads hex.
# rauc-mark-good.service resets the counter once Linux is up, so a slot that
# keeps failing runs out of tries and the next one boots.

test -n "${BOOT_ORDER}" || setenv BOOT_ORDER "A B"
test -n "${BOOT_A_LEFT}" || setenv BOOT_A_LEFT 3
test -n "${BOOT_B_LEFT}" || setenv BOOT_B_LEFT 3

setenv bootpart
setenv raucslot
for BOOT_SLOT in "${BOOT_ORDER}"; do
  if test "x${bootpart}" = "x"; then
    if test "x${BOOT_SLOT}" = "xA"; then
      if itest ${BOOT_A_LEFT} -gt 0; then
        echo "RAUC: trying slot A, ${BOOT_A_LEFT} tries left"
        setexpr BOOT_A_LEFT ${BOOT_A_LEFT} - 1
        setenv bootpart 4
        setenv raucslot A
      fi
    elif test "x${BOOT_SLOT}" = "xB"; then
      if itest ${BOOT_B_LEFT} -gt 0; then
        echo "RAUC: trying slot B, ${BOOT_B_LEFT} tries left"
        setexpr BOOT_B_LEFT ${BOOT_B_LEFT} - 1
        setenv bootpart 5
        setenv raucslot B
      fi
    fi
  fi
done

if test -n "${bootpart}"; then
  saveenv
else
  echo "RAUC: no slot has tries left, resetting the counters"
  setenv BOOT_A_LEFT 3
  setenv BOOT_B_LEFT 3
  saveenv
  reset
fi

# The board device tree names no root (the vendor U-Boot would let it replace
# this one): root is the chosen slot's PARTUUID. panic=10 turns a slot that
# cannot mount its root into a reboot, and so into a spent try.
setenv rauc_fit_addr 0x50000000
part uuid ${devtype} ${devnum}:${bootpart} rauc_rootuuid || reset
ext4load ${devtype} ${devnum}:${bootpart} ${rauc_fit_addr} /boot/boot.img || reset
setenv bootargs "${bootargs} root=PARTUUID=${rauc_rootuuid} rauc.slot=${raucslot} panic=10"
boot_fit ${rauc_fit_addr}
reset
