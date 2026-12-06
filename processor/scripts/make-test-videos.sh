#!/usr/bin/env bash
# Makes three test videos for two-color tracking (the main goal's backup plan).
# Each one is 10 seconds, 1280x720, 25 fps: two colored circles moving on a white
# background. The circles never overlap, so the tracker should find them in every frame.
#
# Run it from the processor folder:  bash scripts/make-test-videos.sh
# It needs ffmpeg. The videos go in sampleInput/ (git ignores .mp4 files, so they
# are never committed).
#
# Colors to track (threshold 60 works for all of them):
#   test-red-blue.mp4       red e53936 (slides right)     blue 1d62e8 (goes in a circle)
#   test-green-orange.mp4   green 2f7d33 (orbits)         orange fb8c00 (orbits the other way)
#   test-purple-yellow.mp4  purple 8e23a9 (swings L/R)    yellow fdd735 (down, stops 4-6 s, up)
# These are the colors after video compression, so they are a little different
# from the colors drawn below.

set -e
cd "$(dirname "$0")/../sampleInput"

# A 100x100 picture with a solid circle of color (R, G, B), see-through outside the circle
circle() {
    echo "color=black@0:s=100x100:r=25:d=10,format=rgba,geq=r=${1}:g=${2}:b=${3}:a='255*lte(hypot(X-49.5\,Y-49.5)\,50)'"
}

# Draws two circles on a white background.
# The x and y formulas use t (seconds) and give the circle's top-left corner,
# so the circle's center is at x+50, y+50.
make_video() {
    local name=$1 circle1=$2 x1=$3 y1=$4 circle2=$5 x2=$6 y2=$7
    ffmpeg -v error -y \
        -f lavfi -i "color=white:s=1280x720:r=25:d=10" \
        -f lavfi -i "$circle1" \
        -f lavfi -i "$circle2" \
        -filter_complex "[0][1]overlay=x='$x1':y='$y1':eval=frame[a];[a][2]overlay=x='$x2':y='$y2':eval=frame,format=yuv420p" \
        -c:v libx264 -crf 18 -t 10 "$name"
    echo "made sampleInput/$name"
}

make_video test-red-blue.mp4 \
    "$(circle 229 57 53)" "100+100*t" "150" \
    "$(circle 30 99 233)" "590+150*cos(0.8*t)" "450+150*sin(0.8*t)"

make_video test-green-orange.mp4 \
    "$(circle 46 125 50)" "350+200*cos(t)" "310+200*sin(t)" \
    "$(circle 251 140 0)" "900+200*cos(-1.3*t)" "310+200*sin(-1.3*t)"

# yellow moves down for 4 s, stops for 2 s (speed 0), then moves back up
make_video test-purple-yellow.mp4 \
    "$(circle 142 36 170)" "590+400*sin(1.2*t)" "150" \
    "$(circle 253 216 53)" "1130" "if(lt(t\,4)\,100+100*t\,if(lt(t\,6)\,500\,500-100*(t-6)))"
