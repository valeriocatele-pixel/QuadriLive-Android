package com.quadrilive.app;

import java.io.*;
import java.util.Arrays;

/** FLV over the private stdin pipe: AVC without B frames + stereo PCM at 44100 Hz. */
final class FlvInput {
    private final DataOutputStream out;
    private byte[] sps, pps;
    private boolean ready;

    FlvInput(OutputStream pipe) throws IOException {
        out = new DataOutputStream(new BufferedOutputStream(pipe,65536));
        out.writeBytes("FLV");
        out.writeByte(1);
        out.writeByte(5);
        out.writeInt(9);
        out.writeInt(0);
    }

    private void u24(int n) throws IOException {
        out.writeByte(n >>> 16);
        out.writeShort(n);
    }

    private void tag(int kind, int size, long ms) throws IOException {
        out.writeByte(kind);
        u24(size);
        u24((int)ms);
        out.writeByte((int)(ms >>> 24));
        u24(0);
    }

    private void end(int size) throws IOException {
        out.writeInt(11 + size);
        out.flush();
    }

    void audio(byte[] samples,int count,long ms) throws IOException {
        tag(8,count+1,ms);
        out.writeByte(0x3f);
        out.write(samples,0,count);
        end(count+1);
    }

    private static int start(byte[] b,int at) {
        for(int i=at;i+2<b.length;i++) {
            if(b[i]==0 && b[i+1]==0 && b[i+2]==1)
                return i>at && b[i-1]==0 ? i-1 : i;
        }
        return b.length;
    }

    private void config(long ms) throws IOException {
        if(sps==null || pps==null || sps.length<4) throw new IOException("AVC config");
        int size=16+sps.length+pps.length;
        tag(9,size,ms);
        out.writeByte(0x17);
        out.writeInt(0);
        out.writeByte(1);
        out.write(sps,1,3);
        out.writeShort(0xffe1);
        out.writeShort(sps.length);
        out.write(sps);
        out.writeByte(1);
        out.writeShort(pps.length);
        out.write(pps);
        end(size);
    }

    // Convert MediaCodec Annex B start codes to AVC length prefixes.
    void video(byte[] b,long ms) throws IOException {
        boolean key=false;
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(b.length+16);
        DataOutputStream packet=new DataOutputStream(bytes);
        int i=start(b,0);
        while(i<b.length) {
            int from=i+(b[i+2]==1?3:4);
            i=start(b,from);
            if(from>=i) continue;
            int type=b[from]&31;
            if(type==7) sps=Arrays.copyOfRange(b,from,i);
            else if(type==8) pps=Arrays.copyOfRange(b,from,i);
            else {
                if(type==5) key=true;
                packet.writeInt(i-from);
                packet.write(b,from,i-from);
            }
        }
        if(bytes.size()==0 || (!ready && !key)) return;
        if(!ready) { config(ms); ready=true; }
        int size=5+bytes.size();
        tag(9,size,ms);
        out.writeByte(key?0x17:0x27);
        out.writeInt(0x01000000);
        bytes.writeTo(out);
        end(size);
    }
}
