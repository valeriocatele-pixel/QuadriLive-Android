set -e
ffmpeg -loglevel error -y -f lavfi -i testsrc2=size=1280x720:rate=30 -t 4 -c:v libx264 -preset ultrafast -profile:v baseline -x264-params aud=1 -g 60 -f h264 in.h264
mkdir -p testclasses
javac -d testclasses "$1/tools/Smoke.java" "$1/app/src/main/java/com/quadrilive/app/FlvInput.java"
java -cp testclasses com.quadrilive.app.Smoke > sample.flv
ffmpeg -y -nostdin -hide_banner -loglevel error -nostats -progress pipe:1 -stats_period 1 -probesize 65536 -analyzeduration 500000 -f flv -i pipe:0 -map 0:v:0 -map 0:a:0 -c:v copy -c:a aac -b:a 128k -flvflags no_duration_filesize -flush_packets 1 -f flv output.flv <sample.flv |grep total_size
ffprobe -v error -count_frames -show_entries stream=codec_name,width,height,nb_read_frames,sample_rate,channels:format=duration output.flv
ffmpeg -v error -xerror -i output.flv -f null -
