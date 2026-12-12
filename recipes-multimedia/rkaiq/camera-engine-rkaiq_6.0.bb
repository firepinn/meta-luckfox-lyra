SUMMARY = "Rockchip ISP 3A engine (rkaiq) and its 3A server, for the RV1126B ISP35"
DESCRIPTION = "Builds librkaiq and rkaiq_3A_server from the camera_engine_rkaiq \
tree of the Luckfox Aura SDK. The source is a local tarball that you make \
from the SDK; nothing of it lives in this layer: \
\
  git --git-dir=<sdk>/.repo/projects/media/isp/camera_engine_rkaiq.git \
      archive --prefix=camera_engine_rkaiq/ refs/remotes/m/luckfox-release \
      | gzip -n > camera_engine_rkaiq-<rev>.tar.gz \
\
and point LUCKFOX_RKAIQ_TARBALL at it in local.conf. Without it the recipe \
is skipped."
HOMEPAGE = "https://github.com/rockchip-linux"
# Apache-2.0 sources; the 3A algorithms come as prebuilt static libraries.
LICENSE = "Apache-2.0 & Proprietary"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/Apache-2.0;md5=89aea4e17d99a7cacdbeed46a0096b10"

LUCKFOX_RKAIQ_TARBALL ??= ""

python () {
    if not d.getVar('LUCKFOX_RKAIQ_TARBALL'):
        raise bb.parse.SkipRecipe("set LUCKFOX_RKAIQ_TARBALL to a camera_engine_rkaiq tarball from the Luckfox Aura SDK")
}

SRC_URI = "file://${LUCKFOX_RKAIQ_TARBALL} \
           file://ov5647-iq.py"
S = "${UNPACKDIR}/camera_engine_rkaiq"

COMPATIBLE_MACHINE = "^luckfox-aura$"

# m4 and xxd run in its IQ code generation.
DEPENDS = "m4-native xxd-native"

inherit cmake python3native

# Build-system fixes to the SDK tree. A postfunc of do_unpack, so a change
# here re-unpacks and they never apply twice.
rkaiq_adapt_source() {
    # Only the engine and the 3A server; the SDK's top-level CMakeLists also
    # pulls in demos and tools that need RGA, DRM and more.
    sed -i -E '/add_subdirectory\((rkisp_demo|IspFec|smart_ir|media_enquiry|rk_stream|rkaiq_tool_server)\)/d' ${S}/CMakeLists.txt
    # The IQ header preprocessing calls the bare cross compiler, without the
    # sysroot that OE passes in the compiler flags.
    grep -q -- '--sysroot' ${S}/rkaiq/iq_parser_v2/CMakeLists.txt || \
        sed -i 's|^\(    COMMAND ${CMAKE_C_COMPILER}\)$|\1 --sysroot=${STAGING_DIR_TARGET}|' ${S}/rkaiq/iq_parser_v2/CMakeLists.txt
    grep -q -- '--sysroot' ${S}/rkaiq/iq_parser_v2/CMakeLists.txt || bbfatal "could not add the sysroot to the IQ header preprocessing"
    # header_strip.sh drops everything up to the last libc header, which it
    # expects under /usr/ (here: <sysroot>/usr/), and reverses lines with tac,
    # which is not a host tool. awk instead: sed's hold-space idiom made
    # different output on every run on the build host.
    strip=${S}/rkaiq/tools/iq_check/script/header_strip.sh
    sed -i -e "s#tac #awk '{l[NR]=\$0} END {for (i = NR; i > 0; i--) print l[i]}' #g" \
        -e 's|"\\/usr\\/|"[^"]*sysroot\\/usr\\/|' $strip
    ! grep -q 'tac ' $strip && grep -q 'sysroot' $strip || bbfatal "could not adapt header_strip.sh"
}
do_unpack[postfuncs] += "rkaiq_adapt_source"

# The SDK's options for the RV1126B: ISP35, 64-bit glibc prebuilt algorithms,
# no libdrm. IQ files are read as JSON at runtime, so the host-built
# JSON-to-binary converter (j2s4b) is not needed.
EXTRA_OECMAKE = " \
    -DRKAIQ_TARGET_SOC=rv1126b \
    -DISP_HW_VERSION=-DISP_HW_V35 \
    -DARCH=aarch64 \
    -DCMAKE_SYSTEM_PROCESSOR=aarch64 \
    -DRKAIQ_ENABLE_LIBDRM=OFF \
    -DRKAIQ_BUILD_BINARY_IQ=OFF \
    -DCMAKE_BUILD_TYPE=Release \
    -DCMAKE_SKIP_RPATH=TRUE \
    -DCMAKE_POLICY_VERSION_MINIMUM=3.5 \
"

# rkaiq calls mmap64(), which glibc only declares with _LARGEFILE64_SOURCE.
CFLAGS += "-D_LARGEFILE64_SOURCE"
CXXFLAGS += "-D_LARGEFILE64_SOURCE"

# IQ file for the OV5647 module in rv1126b-luckfox-aura-cam-ov5647.dtsi, named
# <sensor>_<module>_<lens>.json after its rockchip,camera-module-* properties.
OV5647_IQ_NAME ?= "ov5647_UC439_IRCUT.json"
OV5647_IQ_DONOR ?= "sc450ai_default_default.json"

do_install:append() {
    # rkaiq_3A_server installs relative to the prefix as usr/bin.
    if [ -d ${D}${prefix}/usr ]; then
        cp -a ${D}${prefix}/usr/. ${D}${prefix}/
        rm -rf ${D}${prefix}/usr
    fi
    rm -rf ${D}${sysconfdir}/init.d ${D}${prefix}/etc
    rm -f ${D}${libdir}/librkaiq.a

    install -d ${D}${sysconfdir}/iqfiles
    python3 ${UNPACKDIR}/ov5647-iq.py ${S}/rkaiq/iqfiles/isp35/common/${OV5647_IQ_DONOR} \
        ${D}${sysconfdir}/iqfiles/${OV5647_IQ_NAME}
}

# Prebuilt algorithm archives are linked in as they are.
INSANE_SKIP:${PN} += "already-stripped"

PACKAGES =+ "${PN}-iqfiles"
FILES:${PN}-iqfiles = "${sysconfdir}/iqfiles"
RRECOMMENDS:${PN} += "${PN}-iqfiles"
FILES_SOLIBSDEV = ""
FILES:${PN} += "${libdir}/librkaiq.so"
INSANE_SKIP:${PN} += "dev-so"
