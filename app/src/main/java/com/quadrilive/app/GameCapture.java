package com.quadrilive.app;

import android.hardware.display.*;
import android.media.*;
import android.media.projection.MediaProjection;
import android.os.*;
import android.view.Surface;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.function.BooleanSupplier;

final class GameCapture implements AutoCloseable {
    private MediaCodec encoder;
    private AudioRecord audio;
    private Surface surface;
    private VirtualDisplay display;

    void open(MediaProjection projection,int density) throws IOException {
        MediaFormat f=MediaFormat.createVideoFormat("video/avc",1280,720);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        f.setInteger(MediaFormat.KEY_PROFILE,MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline);
        f.setInteger(MediaFormat.KEY_BIT_RATE,2500000);
        f.setInteger(MediaFormat.KEY_FRAME_RATE,30);
        f.setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER,30f);
        f.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER,200000L);
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,2);
        encoder=MediaCodec.createEncoderByType("video/avc");
        encoder.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
        surface=encoder.createInputSurface();
        encoder.start();
        AudioPlaybackCaptureConfiguration playback=new AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build();
        AudioFormat pcm=new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).setSampleRate(44100).build();
        audio=new AudioRecord.Builder().setAudioFormat(pcm).setBufferSizeInBytes(65536)
            .setAudioPlaybackCaptureConfig(playback).build();
        display=projection.createVirtualDisplay("QuadriLive Gamer",1280,720,density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,surface,null,null);
        if(display==null) throw new IOException("Display");
        audio.startRecording();
        if(audio.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING) throw new IOException("Audio");
    }

    private static byte[] bytes(ByteBuffer data) {
        byte[] packet=new byte[data.remaining()];
        data.get(packet);
        return packet;
    }

    void pump(OutputStream pipe,BooleanSupplier active) throws IOException {
        FlvInput flv=new FlvInput(pipe);
        MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
        byte[] pcm=new byte[4096];
        long start=System.nanoTime(),audioBytes=0,base=-1,previous=-1;
        while(active.getAsBoolean()) {
            int index=encoder.dequeueOutputBuffer(info,5000);
            if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat format=encoder.getOutputFormat();
                for(String name:new String[]{"csd-0","csd-1"}) {
                    ByteBuffer data=format.getByteBuffer(name);
                    if(data!=null) flv.video(bytes(data),0);
                }
            } else if(index>=0) {
                try {
                    if(info.size>0) {
                        byte[] packet=bytes(encoder.getOutputBuffer(index));
                        if((info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)!=0) flv.video(packet,0);
                        else {
                            long pts=info.presentationTimeUs/1000;
                            if(base==-1) base=pts-(System.nanoTime()-start)/1000000;
                            previous=Math.max(previous+1,pts-base);
                            flv.video(packet,previous);
                        }
                    }
                } finally { encoder.releaseOutputBuffer(index,false); }
                if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) break;
            }
            int n=audio.read(pcm,0,pcm.length,AudioRecord.READ_NON_BLOCKING);
            if(n<0) throw new IOException("PCM");
            if(n>0) {
                flv.audio(pcm,n,audioBytes*1000/176400);
                audioBytes+=n;
            }
        }
    }

    public void close() {
        if(display!=null) display.release();
        if(audio!=null) audio.release();
        if(surface!=null) surface.release();
        if(encoder!=null) encoder.release();
    }
}
