#!/usr/bin/env bash
# Monta il video dimostrativo (dalla cartella lampo-android):
#   ./gradlew testDebugUnitTest -Pstore --tests 'app.lampo.store.*'
#   python3 store/tools/make_store_assets.py && store/tools/make_video.sh
set -euo pipefail
V=app/build/store/video
for lang in it en; do
  mkdir -p "store/$lang"
  ffmpeg -y -loglevel error \
    -loop 1 -t 2.2 -framerate 30 -i "$V/intro-$lang.png" \
    -framerate 20 -i "$V/$lang/f%04d.jpg" \
    -loop 1 -t 2.8 -framerate 30 -i "$V/outro-$lang.png" \
    -filter_complex "\
[0:v]scale=1080:1920,fps=30,format=yuv420p,setsar=1[a];\
[1:v]scale=1080:1920,fps=30,format=yuv420p,setsar=1[b];\
[2:v]scale=1080:1920,fps=30,format=yuv420p,setsar=1[c];\
[a][b]xfade=transition=fade:duration=0.4:offset=1.8[ab];\
[ab][c]xfade=transition=fade:duration=0.4:offset=$(python3 -c "import glob;print(round(1.8+len(glob.glob('$V/$lang/f*.jpg'))/20-0.4,2))")[v]" \
    -map "[v]" -c:v libx264 -preset slow -crf 20 -pix_fmt yuv420p -movflags +faststart "store/$lang/lampo-demo-$lang.mp4"
done
echo ok
