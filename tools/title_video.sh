#!/bin/sh
# Menu clip (assets/wfcore/title_video/*.mp4) from any footage: title_video.sh <in> <out.mp4> [start s] [length s] [fade s] [ffmpeg colour filter]
# 21:9 1080p, 30 fps, no sound; the last [fade] seconds dissolve into the first frames, the clip loops.
set -e
s=${3:-0} l=${4:-20} f=${5:-1} g=${6:-null}
ffmpeg -v error -y -ss "$s" -t "$(echo "$l + $f" | bc)" -i "$1" -an -filter_complex "[0:v]fps=30,scale=2560:1080:force_original_aspect_ratio=increase:out_color_matrix=bt709:out_range=tv,crop=2560:1080,$g,format=yuv420p,split[a][b];[a]trim=start=$f,setpts=PTS-STARTPTS[body];[b]trim=end=$f,setpts=PTS-STARTPTS[head];[body][head]xfade=transition=fade:duration=$f:offset=$(echo "$l - $f" | bc)" \
  -c:v libx264 -profile:v main -bf 0 -slices 8 -pix_fmt yuv420p -crf 25 -preset slow -g 60 -colorspace bt709 -color_primaries bt709 -color_trc bt709 -color_range tv -movflags +faststart "$2"
