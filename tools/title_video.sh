#!/bin/sh
# Menu clip (assets/wfcore/title_video/*.mp4) from any footage: title_video.sh <in> <out.mp4> [start s] [length s] [ffmpeg colour filter]
# 21:9 1080p, 30 fps, no sound; the menu fades 1 s into and out of each clip.
set -e
s=${3:-0} l=${4:-20} g=${5:-null}
ffmpeg -v error -y -ss "$s" -t "$l" -i "$1" -an -vf "fps=30,scale=2560:1080:force_original_aspect_ratio=increase:out_color_matrix=bt709:out_range=tv,crop=2560:1080,$g,format=yuv420p" \
  -c:v libx264 -profile:v main -bf 0 -slices 8 -pix_fmt yuv420p -crf 25 -preset slow -g 60 -colorspace bt709 -color_primaries bt709 -color_trc bt709 -color_range tv -movflags +faststart "$2"
