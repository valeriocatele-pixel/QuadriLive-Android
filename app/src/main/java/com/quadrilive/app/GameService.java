package com.quadrilive.app;

import android.app.*;
import android.content.Intent;
import android.media.projection.*;
import android.os.*;
import java.io.*;
import java.lang.Process;
import java.util.concurrent.atomic.AtomicLong;

public final class GameService extends Service {
    static volatile boolean running;
    static volatile String status="Pronto para configurar";
    private volatile boolean stopping;
    private volatile Process sender;
    private MediaProjection projection;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final MediaProjection.Callback callback=new MediaProjection.Callback(){
        public void onStop(){ cancel("Compartilhamento encerrado pelo Android"); }
    };
    public IBinder onBind(Intent intent){return null;}

    private Notification notice() {
        int flag=PendingIntent.FLAG_IMMUTABLE;
        PendingIntent stop=PendingIntent.getService(this,10,new Intent(this,GameService.class)
            .setAction("STOP"),flag);
        PendingIntent view=PendingIntent.getActivity(this,11,new Intent(this,GameActivity.class),flag);
        return new Notification.Builder(this,"game")
            .setContentTitle("QuadriLive • Tela e áudio interno")
            .setSmallIcon(android.R.drawable.ic_media_play).setContentText(status)
            .setContentIntent(view).setOnlyAlertOnce(true).setOngoing(true)
            .addAction(new Notification.Action.Builder(null,"Encerrar",stop).build()).build();
    }

    private synchronized void cancel(String reason) {
        if(!stopping) status=reason;
        stopping=true;
        Process p=sender;
        if(p!=null) p.destroyForcibly();
    }

    public int onStartCommand(Intent i,int flags,int id) {
        if(i==null || "STOP".equals(i.getAction())) {
            cancel("Transmissão encerrada no tablet");
            if(!running) stopSelf();
            return START_NOT_STICKY;
        }
        if(running) return START_NOT_STICKY;
        String key=i.getStringExtra("key");
        Intent grant=i.getParcelableExtra("grant");
        if(LiveService.running || grant==null || key==null || !key.matches("[A-Za-z0-9_-]+")) {
            status="Confira a chave e encerre a outra live";
            stopSelf();
            return START_NOT_STICKY;
        }
        running=true;
        stopping=false;
        status="Preparando captura • abra o jogo";
        try {
            getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("game","Modo Gamer",NotificationManager.IMPORTANCE_LOW));
            startForeground(2,notice(),android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            projection=getSystemService(MediaProjectionManager.class)
                .getMediaProjection(Activity.RESULT_OK,grant);
            projection.registerCallback(callback,main);
            new Thread(()->send(key),"Gamer").start();
        } catch(RuntimeException e) {
            status="Falha na autorização. Tente de novo.";
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void monitor(Process p) {
        AtomicLong last=new AtomicLong(SystemClock.elapsedRealtime());
        Thread log=new Thread(()->{
            try(BufferedReader lines=new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                long previous=0;
                String line;
                while((line=lines.readLine())!=null) {
                    if(!line.startsWith("total_size=")) continue;
                    long size;
                    try {size=Long.parseLong(line.substring(11));}
                    catch(NumberFormatException ignored){continue;}
                    if(size<=previous) continue;
                    last.set(SystemClock.elapsedRealtime());
                    synchronized(GameService.this) {
                        if(stopping || sender!=p) break;
                        if(previous>0) {
                            status="Enviando • "+size/1024+" KiB • 720p";
                            getSystemService(NotificationManager.class).notify(2,notice());
                        }
                    }
                    previous=size;
                }
            } catch(IOException ignored) { }
        },"Gamer-progress");
        log.start();
        new Thread(()->{
            while(!stopping && p.isAlive() && sender==p) {
                if(SystemClock.elapsedRealtime()-last.get()>20000) {
                    cancel("Envio sem progresso. Verifique a rede e a chave.");
                    return;
                }
                SystemClock.sleep(500);
            }
        },"Gamer-watchdog").start();
    }

    private void send(String key) {
        String failure="Falha ao capturar tela ou áudio interno";
        try(GameCapture capture=new GameCapture()) {
            capture.open(projection,getResources().getDisplayMetrics().densityDpi);
            if(stopping) return;
            failure="Envio interrompido. Confira a chave, a rede e o YouTube Studio.";
            String bin=new File(getApplicationInfo().nativeLibraryDir,"libffmpeg.so").getPath();
            Process p=new ProcessBuilder(bin,"-nostdin","-hide_banner","-loglevel","error",
                "-nostats","-progress","pipe:1","-stats_period","1",
                "-probesize","65536","-analyzeduration","500000","-f","flv","-i","pipe:0",
                "-map","0:v:0","-map","0:a:0","-c:v","copy","-c:a","aac","-b:a","128k",
                "-flvflags","no_duration_filesize","-flush_packets","1","-f","flv",
                "-rw_timeout","8000000","rtmps://a.rtmps.youtube.com:443/live2/"+key)
                .redirectErrorStream(true).start();
            sender=p;
            monitor(p);
            capture.pump(p.getOutputStream(),()->!stopping && p.isAlive());
        } catch(Exception ignored) {
            // Never log command lines or exception text containing the stream key.
        } finally {
            cancel(failure);
            main.post(()->stopSelf());
        }
    }

    public void onDestroy() {
        cancel("Captura encerrada");
        if(projection!=null) {
            projection.unregisterCallback(callback);
            projection.stop();
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        running=false;
        super.onDestroy();
    }
}
