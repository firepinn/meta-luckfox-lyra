#!/bin/sh
# Capture N processed NV12 frames from the ISP main path (1296x972).
N=${1:-60}; OUT=${2:-/home/root/isp.nv12}
S='"m00_b_ov5647 4-0036"'
media-ctl -d /dev/media0 --set-v4l2 "$S:0[fmt:SBGGR10_1X10/1296x972]"
media-ctl -d /dev/media1 --set-v4l2 '"rkisp-isp-subdev":0[fmt:SBGGR10_1X10/1296x972]'
media-ctl -d /dev/media1 --set-v4l2 '"rkisp-isp-subdev":0[crop:(0,0)/1296x972]'
media-ctl -d /dev/media1 --set-v4l2 '"rkisp-isp-subdev":2[crop:(0,0)/1296x972]'
rkaiq_3A_server > /run/rkaiq.log 2>&1 &
AIQ=$!
sleep 3
v4l2-ctl -d /dev/video12 --set-selection=target=crop,left=0,top=0,width=1296,height=972 --set-fmt-video=width=1296,height=972,pixelformat=NV12 \
    --stream-mmap=4 --stream-count=$N --stream-to=$OUT 2>&1 | tail -c 200 &
CAP=$!
i=0; while kill -0 $CAP 2>/dev/null && [ $i -lt 30 ]; do sleep 1; i=$((i+1)); done
kill $CAP 2>/dev/null
v4l2-ctl -d /dev/v4l-subdev2 --get-ctrl exposure,analogue_gain,vertical_blanking 2>/dev/null
kill $AIQ; wait $AIQ 2>/dev/null
ls -la $OUT
