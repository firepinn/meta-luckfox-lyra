#!/bin/sh
# Stream ISP-processed video, H.264-encoded by the hardware encoder, to stdout.
# Usage: cam-h264.sh [out_w out_h [kbit/s [sensor_w sensor_h]]]
#   default 1296x972 at 3000 kbit/s from the 1296x972 binned mode.
#   Width and height must be multiples of 16 for the ISP width / encoder.
W=${1:-1296}; H=${2:-972}; KBPS=${3:-3000}; SW=${4:-1296}; SH=${5:-972}
F=/run/cam-h264.fifo
rm -f $F; mkfifo $F
cam-live.sh $W $H $SW $SH > $F &
CAM=$!
trap 'kill $CAM 2>/dev/null; killall v4l2-ctl rkaiq_3A_server 2>/dev/null; rm -f $F' EXIT INT TERM HUP PIPE
mpi_enc_test -i $F -o /dev/stdout -w $W -h $H -hstride $W -vstride $H -f 0 -t 7 \
    -n 0 -rc 0 -bps $((KBPS * 1000)) -fps 30 -g 0:30:0 -v q 2>/dev/null
