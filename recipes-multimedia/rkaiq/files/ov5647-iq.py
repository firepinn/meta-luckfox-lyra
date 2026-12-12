#!/usr/bin/env python3
# SPDX-License-Identifier: MIT
"""Derive an ISP35 rkaiq IQ file for the OV5647 from another sensor's file.

There is no Rockchip-tuned IQ file for the OV5647. This takes a tuned one
(by default the SC450AI's, which has day and night scenes) and replaces
everything that describes the sensor itself with the OV5647's values, as the
mainline ov5647 driver exposes them:

- V4L2_CID_ANALOGUE_GAIN is linear, 16 = 1x
- V4L2_CID_EXPOSURE is in lines, minimum 4, at most VTS - 4
- no HDR, no mirror/flip controls

Two image values come from Raspberry Pi's OV5647 tuning (libcamera
src/ipa/rpi/vc4/data/ov5647.json), confirmed on the Aura's sensor:

- black level 1024 at 16 bits, i.e. 64 at the ISP's 12 bits
- white balance: the donor's AWB white points belong to a sensor with much
  weaker blue; the OV5647's whites fall outside all of them and AWB falls
  back to a strong blue cast. So white balance is manual, at the gains of
  Raspberry Pi's AWB curve for 5000 K (daylight and most indoor light).

Noise reduction: the donor's per-ISO tables, shifted two ISO steps, so the
OV5647 gets at each gain what the donor uses at 4x that gain. Measured on a
static indoor scene at 2.6x gain: temporal luma noise 2.5-4.9 -> 1.0,
chroma 0.7-1.6 -> 0.25, detail kept; three steps starts to smear.

Vertical lines: the OV5647 has a faint fixed column pattern (about 0.3 DN
in raw). The donor's local contrast enhancement and histogram equalisation,
its dark-region detail boost in DRC and its full sharpening amplify it into
visible lines. Those two modules are off, the DRC boost is 0 and sharpening
is at 70 %. Measured on a static indoor scene: column pattern in a plain
wall 0.55 % -> 0.27 % of the signal, edge detail 45 -> 31 (p95 gradient).

The rest of the tuning (colour matrix, lens shading, tone curves) stays
the donor's: a starting point, not a calibration.

Usage: ov5647-iq.py <donor.json> <out.json> [--black-level N] [--nr-iso-shift N]
                     [--sharpen F]
"""

import argparse
import copy
import json

# Analogue gain the AE may use. The register goes to 63.9x, but above ~16x
# the OV5647 only adds noise.
MAX_AGAIN = 16.0
GAIN_STEP = 16          # V4L2 gain code for 1x
EXPOSURE_MIN = 4        # lines
VTS_MARGIN = 4          # lines
BLACK_LEVEL = 64        # 12-bit
# [R, Gr, Gb, B], Raspberry Pi's OV5647 AWB curve at 5000 K
WB_GAINS = [1.43, 1.0, 1.0, 1.24]
NR_ISO_SHIFT = 2        # ISO steps, x2 each
SHARPEN = 0.7           # scale of the donor's sharpening strengths


def sensor_calib(sc):
    sc["resolution"] = {"width": 2592, "height": 1944}
    sc["Gain2Reg"]["GainMode"] = "EXPGAIN_MODE_LINEAR"
    # [gain min, gain max, code per 1x, code offset, ?, code min, code max]
    sc["Gain2Reg"]["GainRange"] = [1, MAX_AGAIN, GAIN_STEP, 0, 1,
                                   GAIN_STEP, int(MAX_AGAIN * GAIN_STEP)]
    sc["Gain2Reg"]["GainRange_len"] = 7
    gs = sc["CISGainSet"]
    gs["CISAgainRange"] = {"Min": 1, "Max": MAX_AGAIN}
    gs["CISExtraAgainRange"] = {"Min": 1, "Max": 1}
    gs["CISDgainRange"] = {"Min": 1, "Max": 1}
    gs["CISHdrGainIndSetEn"] = 0
    lin = sc["CISTimeSet"]["Linear"]
    lin["CISTimeRegMin"] = EXPOSURE_MIN
    lin["CISLinTimeRegMaxFac"] = {"fCoeff": [1, VTS_MARGIN]}
    lin["CISTimeRegOdevity"] = {"fCoeff": [1, 0]}
    lin["CISTimeLinePerReg"] = 1
    sc["CISHdrSet"]["hdr_en"] = 0
    for mode in ("Linear", "Hdr"):
        sc["CISDcgSet"][mode]["support_en"] = 0
    sc["CISFlip"] = 0


def module_calib(mc):
    sm = mc["sensor_module"]
    sm["PixelSize"] = 1.4


def black_level(scene, level):
    """Set the optical black level (12-bit) in every BLC entry of a scene."""
    def walk(o):
        if isinstance(o, dict):
            for k in list(o):
                if k in ("hw_blcC_obR_val", "hw_blcC_obGr_val",
                         "hw_blcC_obGb_val", "hw_blcC_obB_val"):
                    o[k] = level
                else:
                    walk(o[k])
        elif isinstance(o, list):
            for v in o:
                walk(v)
    walk(scene["blc"])


def white_balance(scene, gains):
    wb = scene["wb"]["wbGainCtrl"]
    wb["opMode"] = "RK_AIQ_OP_MODE_MANUAL"
    wb["manualPara"]["mode"] = "mwb_mode_wbgain"
    wb["manualPara"]["cfg"]["manual_wbgain"] = gains


# Modules whose per-ISO tables follow the sensor's noise.
NR_MODULES = ("bayertnr", "bayertnr2", "ynr", "cnr", "sharp", "texEst")


def shift_iso_tables(scene, n_iso, steps):
    """Give each ISO step the donor's parameters for `steps` ISO steps higher.

    The OV5647 is far noisier per ISO than the donor sensor, so at a given
    gain it needs the noise reduction the donor uses at a higher gain.
    """
    if steps <= 0:
        return

    def walk(o):
        if isinstance(o, dict):
            for k, v in o.items():
                if (isinstance(v, list) and len(v) == n_iso
                        and all(isinstance(e, dict) for e in v)):
                    o[k] = [copy.deepcopy(v[min(i + steps, n_iso - 1)])
                            for i in range(n_iso)]
                else:
                    walk(v)

    for m in NR_MODULES:
        if m in scene:
            walk(scene[m].get("stAuto", {}))


def column_pattern(scene, sharpen):
    """Stop the ISP from amplifying the sensor's fixed column pattern."""
    for m in ("enh", "histEQ"):
        scene[m]["en"] = 0
    for e in scene["drc"]["stAuto"]["dyn"]:
        e["drcProc"]["hw_drcT_hfDarkRegion_strg"] = 0
    for e in scene["sharp"]["stAuto"]["dyn"]:
        for blk, keys in (("detailShp", ("hw_shpT_detailPos_strg",
                                         "hw_shpT_detailNeg_strg")),
                          ("edgeShp", ("hw_shpT_edgePos_strg",
                                       "hw_shpT_edgeNeg_strg")),
                          ("eHfDetailShp", ("hw_shpT_eHfDetail_strg",))):
            g = e[blk]["glbShpStrg"]
            for k in keys:
                g[k] *= sharpen


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("donor")
    ap.add_argument("out")
    ap.add_argument("--black-level", type=int, default=BLACK_LEVEL,
                    help="optical black level, 12-bit")
    ap.add_argument("--nr-iso-shift", type=int, default=NR_ISO_SHIFT,
                    help="ISO steps (x2 each) to shift the noise tables by")
    ap.add_argument("--sharpen", type=float, default=SHARPEN,
                    help="scale of the donor's sharpening strengths")
    a = ap.parse_args()

    with open(a.donor) as f:
        iq = json.load(f)

    sensor_calib(iq["sensor_calib"])
    module_calib(iq["module_calib"])

    # Linear mode only.
    iq["main_scene"] = [s for s in iq["main_scene"] if s["name"] == "normal"]
    iq["main_scene_len"] = len(iq["main_scene"])
    for main in iq["main_scene"]:
        for sub in main["sub_scene"]:
            black_level(sub["scene_isp35"], a.black_level)
            white_balance(sub["scene_isp35"], WB_GAINS)
            shift_iso_tables(sub["scene_isp35"],
                             len(iq["sensor_calib"]["iso_list"]),
                             a.nr_iso_shift)
            column_pattern(sub["scene_isp35"], a.sharpen)

    with open(a.out, "w") as f:
        json.dump(iq, f, indent=1)
        f.write("\n")


if __name__ == "__main__":
    main()
