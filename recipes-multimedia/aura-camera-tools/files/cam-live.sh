#!/bin/sh
# Stream ISP-processed NV12 video to stdout.
# Usage: cam-live.sh [out_w out_h [sensor_w sensor_h]]
#   default 640x480 out of the 1296x972 binned mode; 2592 1944 2592 1944 = native.
#   Output width must be a multiple of 16.
W=${1:-640}; H=${2:-480}; SW=${3:-1296}; SH=${4:-972}
S='"m00_b_ov5647 4-0036"'
media-ctl -d /dev/media0 --set-v4l2 "$S:0[fmt:SBGGR10_1X10/${SW}x${SH}]"
media-ctl -d /dev/media1 --set-v4l2 "\"rkisp-isp-subdev\":0[fmt:SBGGR10_1X10/${SW}x${SH}]"
media-ctl -d /dev/media1 --set-v4l2 "\"rkisp-isp-subdev\":0[crop:(0,0)/${SW}x${SH}]"
media-ctl -d /dev/media1 --set-v4l2 "\"rkisp-isp-subdev\":2[crop:(0,0)/${SW}x${SH}]"
killall rkaiq_3A_server 2>/dev/null
rkaiq_3A_server > /run/rkaiq.log 2>&1 &
AIQ=$!
trap 'kill $AIQ 2>/dev/null' EXIT INT TERM HUP PIPE
sleep 3
v4l2-ctl -d /dev/video12 --set-selection=target=crop,left=0,top=0,width=$SW,height=$SH --set-fmt-video=width=$W,height=$H,pixelformat=NV12 \
    --stream-mmap=4 --stream-count=0 --stream-to=- 2>/dev/null
