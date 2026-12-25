package com.quadrilive.app;
import java.lang.Process; import android.app.*; import android.content.*; import android.os.*; import java.io.*; import java.util.*;
public class LiveService extends Service {
 public static volatile boolean running=false; public static volatile String status="Selecione um vídeo"; private volatile boolean stopping; private volatile Process process; private PowerManager.WakeLock lock;
 private volatile long lastProgress;
 private void report(String message){status=message; if(stopping)return; NotificationManager nm=getSystemService(NotificationManager.class); PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE); PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,LiveService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE); nm.notify(1,new Notification.Builder(this,"live").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("QuadriLive").setContentText(message).setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,"Encerrar",stop).build()).build()); }
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int flags,int id){
 if(i==null){stopSelf();return START_NOT_STICKY;}
 if("STOP".equals(i.getAction())){stopping=true; Process p=process;if(p!=null)p.destroyForcibly();return START_NOT_STICKY;}
 if(running)return START_NOT_STICKY;
 String path=i.getStringExtra("path"),k=i.getStringExtra("key"); if(path==null||k==null){stopSelf();return START_NOT_STICKY;}
 NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("live","Transmissão",NotificationManager.IMPORTANCE_LOW));
 PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
 PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,LiveService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE);
 startForeground(1,new Notification.Builder(this,"live").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("QuadriLive").setContentText("Transmissão ativa").setContentIntent(open).setOngoing(true).addAction(new Notification.Action.Builder(null,"Encerrar",stop).build()).build());
 lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"QuadriLive:Live");lock.acquire();running=true;stopping=false;status="Conectando…";
 new Thread(()->{try{String bin=new File(getApplicationInfo().nativeLibraryDir,"libffmpeg.so").getAbsolutePath();String url="rtmps://a.rtmps.youtube.com:443/live2/"+k;List<String> args=Arrays.asList(bin,"-nostdin","-hide_banner","-loglevel","error","-stats","-re","-stream_loop","-1","-i",path,"-map","0:v:0","-map","0:a:0?","-vf","scale=1280:720:force_original_aspect_ratio=decrease,pad=1280:720:(ow-iw)/2:(oh-ih)/2,setsar=1","-r","30","-c:v","libx264","-preset","ultrafast","-threads","2","-pix_fmt","yuv420p","-b:v","2500k","-maxrate","2500k","-bufsize","5000k","-g","60","-c:a","aac","-b:a","128k","-ar","44100","-f","flv","-rw_timeout","15000000",url);
 if(!new File(path).isFile()||!new File(bin).canExecute())throw new IOException("Motor ou vídeo indisponível");
 int attempt=0;
 while(!stopping){
 attempt++;
 report(attempt==1?"Conectando…":"Reconectando — tentativa "+attempt);
 Process current=new ProcessBuilder(args).redirectErrorStream(true).start();
 process=current;
 lastProgress=android.os.SystemClock.elapsedRealtime();
 Thread watchdog=new Thread(()->{try{while(!stopping&&current.isAlive()){Thread.sleep(1000);if(android.os.SystemClock.elapsedRealtime()-lastProgress>30000){current.destroyForcibly();break;}}}catch(InterruptedException ignored){}});
 watchdog.start();
 if(stopping)current.destroyForcibly();
 boolean sending=false;
 try(BufferedReader rd=new BufferedReader(new InputStreamReader(current.getInputStream()))){
 String line;while((line=rd.readLine())!=null){if(line.contains("frame=")){lastProgress=android.os.SystemClock.elapsedRealtime();if(!sending){sending=true;report("Enviando vídeo — confira o Studio");}}}
 }catch(IOException ignored){}finally{current.destroyForcibly();watchdog.interrupt();}
 current.waitFor();process=null;
 if(stopping)break;
 if(sending)attempt=0;
 report("Conexão interrompida — nova tentativa em 5 s");
 for(int n=0;n<10&&!stopping;n++)Thread.sleep(500);
 }
 status="Transmissão encerrada";
 }catch(Exception e){status="Falha no motor de transmissão";}finally{Process p=process;if(p!=null)p.destroy();running=false;stopSelf();}}).start();return START_NOT_STICKY;}
 public void onDestroy(){stopping=true;Process p=process;if(p!=null)p.destroy();if(lock!=null&&lock.isHeld())lock.release();running=false;super.onDestroy();}
}