package com.quadrilive.app;
import java.nio.file.*;
public class Smoke {
 public static void main(String[] args)throws Exception {
  FlvInput f=new FlvInput(System.out);
  byte[] video=Files.readAllBytes(Paths.get("in.h264")),pcm=new byte[3528];
  int last=0,frame=0,a=0;
  for(int i=0;i<=video.length;i++){
   if(i==video.length||(i+4<video.length&&video[i]==0&&video[i+1]==0&&video[i+2]==0&&video[i+3]==1&&video[i+4]==9)){
    if(i>last){
      f.video(java.util.Arrays.copyOfRange(video,last,i),frame*1000/30);
      frame++;
      while(a*20<frame*1000/30){
       for(int n=0;n<882;n++){
        int s=(int)(1000*Math.sin(2*Math.PI*440*n/44100));
        pcm[n*4]=pcm[n*4+2]=(byte)s;pcm[n*4+1]=pcm[n*4+3]=(byte)(s>>8);
       }
       f.audio(pcm,pcm.length,a++*20);
      }
    }
    last=i;
   }
  }
 }
}
