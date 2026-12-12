SUMMARY = "Rockchip Media Process Platform (hardware video encode/decode)"
HOMEPAGE = "https://github.com/rockchip-linux/mpp"
LICENSE = "Apache-2.0 & MIT"
LIC_FILES_CHKSUM = "file://LICENSES/Apache-2.0;md5=7f43e699e0a26fae98c2938092f008d2 \
                    file://LICENSES/MIT;md5=e8f57dd048e186199433be2c41bd3d6d"

SRC_URI = "git://github.com/rockchip-linux/mpp.git;protocol=https;nobranch=1"
# Tag 1.1.0
SRCREV = "c08762ebfadeb4e986d2fed993bc7a54862d3ebe"

inherit cmake pkgconfig

EXTRA_OECMAKE = "-DRKPLATFORM=ON -DHAVE_DRM=ON -DBUILD_TEST=ON"

PACKAGES =+ "${PN}-tests"
FILES:${PN}-tests = "${bindir}"
