package com.quadrilive.app;
import java.lang.Process; import android.app.*; import android.content.*; import android.os.*; import java.io.*; import java.util.*;
public class LiveService extends Service {
 public static volatile boolean running=false; public static volatile String status="Selecione um vídeo"; private volatile boolean stopping; private volatile Process process; private PowerManager.WakeLock lock;
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int flags,int id){
 if(i==null){stopSelf();return START_NOT_STICKY;}
 if("STOP".equals(i.getAction())){stopping=true; Process p=process;if(p!=null)p.destroy();return START_NOT_STICKY;}
 if(running)return START_NOT_STICKY;
 String path=i.getStringExtra("path"),k=i.getStringExtra("key"); if(path==null||k==null){stopSelf();return START_NOT_STICKY;}
 NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("live","Transmissão",NotificationManager.IMPORTANCE_LOW));
 PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
 PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,LiveService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE);
 startForeground(1,new Notification.Builder(this,"live").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("QuadriLive").setContentText("Transmissão ativa").setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,"Encerrar",stop).build()).build());
 lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"QuadriLive:Live");lock.acquire();running=true;stopping=false;status="Conectando…";
 new Thread(()->{try{String bin=new File(getApplicationInfo().nativeLibraryDir,"libffmpeg.so").getAbsolutePath();String url="rtmps://a.rtmps.youtube.com:443/live2/"+k;List<String> args=Arrays.asList(bin,"-nostdin","-hide_banner","-loglevel","error","-stats","-re","-stream_loop","-1","-i",path,"-map","0:v:0","-map","0:a:0?","-vf","scale=1280:720:force_original_aspect_ratio=decrease,pad=1280:720:(ow-iw)/2:(oh-ih)/2,setsar=1","-r","30","-c:v","libx264","-preset","ultrafast","-threads","2","-pix_fmt","yuv420p","-b:v","2500k","-maxrate","2500k","-bufsize","5000k","-g","60","-c:a","aac","-b:a","128k","-ar","44100","-f","flv",url);
 for(int attempt=0;attempt<4&&!stopping;attempt++){process=new ProcessBuilder(args).redirectErrorStream(true).start();if(stopping)process.destroy();try(BufferedReader rd=new BufferedReader(new InputStreamReader(process.getInputStream()))){String line;while((line=rd.readLine())!=null){if(line.contains("frame="))status="Enviando vídeo — confira o Studio";}}int code=process.waitFor();process=null;if(stopping)break;status="Reconectando (código "+code+")";if(attempt<3)Thread.sleep(3000);}
 status=stopping?"Transmissão encerrada":"Transmissão interrompida após tentativas";
 }catch(Exception e){status="Falha no motor de transmissão";}finally{Process p=process;if(p!=null)p.destroy();running=false;stopSelf();}}).start();return START_NOT_STICKY;}
 public void onDestroy(){stopping=true;Process p=process;if(p!=null)p.destroy();if(lock!=null&&lock.isHeld())lock.release();running=false;super.onDestroy();}
}