package com.quadrilive.app;

import android.app.*;
import android.content.Intent;
import android.net.*;
import android.os.*;
import java.io.*;
import java.lang.Process;
import java.util.*;

public class LiveService extends Service {
    public static volatile boolean running;
    public static volatile String status = "Selecione um vídeo";
    private volatile boolean stopping;
    private volatile Process process;
    private PowerManager.WakeLock lock;
    private ConnectivityManager connectivity;
    private NotificationManager notifications;

    private Notification notification(String message) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
            new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1,
            new Intent(this, LiveService.class).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "live")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("QuadriLive").setContentText(message)
            .setStyle(new Notification.BigTextStyle().bigText(message))
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(null, "Encerrar", stop).build()).build();
    }

    private synchronized void report(String message) {
        if (stopping || message.equals(status)) return;
        status = message;
        notifications.notify(1, notification(message));
    }

    public IBinder onBind(Intent i) { return null; }

    public int onStartCommand(Intent i, int flags, int id) {
        if (i == null || "STOP".equals(i.getAction())) {
            cancel();
            if (!running) stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;
        if (GameService.running) { stopSelf(); return START_NOT_STICKY; }
        String path = i.getStringExtra("path"), key = i.getStringExtra("key");
        if (path == null || key == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        notifications = getSystemService(NotificationManager.class);
        connectivity = getSystemService(ConnectivityManager.class);
        notifications.createNotificationChannel(new NotificationChannel(
            "live", "Transmissão", NotificationManager.IMPORTANCE_LOW));
        status = "Verificando internet…";
        startForeground(1, notification(status));
        lock = getSystemService(PowerManager.class).newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK, "QuadriLive:Live");
        lock.acquire();
        stopping = false;
        running = true;
        new Thread(() -> stream(path, key), "QuadriLive").start();
        return START_NOT_STICKY;
    }

    private Network online() {
        Network net = connectivity.getActiveNetwork();
        if (net == null) return null;
        NetworkCapabilities caps = connectivity.getNetworkCapabilities(net);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? net : null;
    }

    // Each process has independent counters. Never display FFmpeg errors containing the key.
    private static final class Output {
        volatile long bytes;
        void read(Process p) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("total_size=")) continue;
                    try {
                        long value = Long.parseLong(line.substring("total_size=".length()));
                        if (value > bytes) bytes = value;
                    } catch (NumberFormatException ignored) { /* N/A */ }
                }
            } catch (IOException ignored) { /* Process stopped or pipe closed */ }
        }
    }

    private void transmit(List<String> args, Network network) throws Exception {
        Process p = new ProcessBuilder(args).redirectErrorStream(true).start();
        process = p;
        try {
            Output output = new Output();
            new Thread(() -> output.read(p), "FFmpeg-progress").start();
            long last = SystemClock.elapsedRealtime(), previous = 0;
            boolean sending = false;
            while (!stopping && p.isAlive()) {
                if (!network.equals(online())) {
                    report("Rede interrompida ou alterada");
                    break;
                }
                long now = SystemClock.elapsedRealtime(), bytes = output.bytes;
                if (bytes > previous) {
                    // Ignore the first sample, which may be just the FLV header.
                    if (previous > 0) {
                        sending = true;
                        report("Enviando via RTMPS • " + bytes / 1024 + " KiB nesta conexão");
                    }
                    previous = bytes;
                    last = now;
                } else if (now - last >= (sending ? 8000 : 20000)) {
                    report("Sem progresso no envio");
                    break;
                } else if (sending && now - last >= 3000) {
                    report("Envio parado • verificando conexão…");
                }
                Thread.sleep(500);
            }
        } finally {
            p.destroyForcibly();
            p.waitFor();
            process = null;
        }
    }

    private void stream(String path, String key) {
        String result = "Transmissão encerrada no aparelho";
        try {
            String bin = new File(getApplicationInfo().nativeLibraryDir, "libffmpeg.so").getAbsolutePath();
            String url = "rtmps://a.rtmps.youtube.com:443/live2/" + key;
            List<String> args=Arrays.asList(bin,
            "-nostdin",
            "-hide_banner",
            "-loglevel","error",
            "-nostats",
            "-stats_period","1",
            "-progress","pipe:1",
            "-re",
            "-stream_loop",
            "-1",
            "-i",path,
            "-map","0:v:0",
            "-map","0:a:0?",
            "-vf","scale=1280:720:force_original_aspect_ratio=decrease,pad=1280:720:(ow-iw)/2:(oh-ih)/2,setsar=1",
            "-r","30",
            "-c:v","libx264",
            "-preset","ultrafast",
            "-threads","2",
            "-pix_fmt","yuv420p",
            "-b:v","2500k",
            "-maxrate","2500k",
            "-bufsize","5000k",
            "-g","60",
            "-c:a","aac",
            "-b:a","128k",
            "-ar","44100",
            "-flush_packets","1",
            "-f","flv",
            "-rw_timeout","8000000",url);
            int attempt = 0;
            while (!stopping) {
                if (!new File(path).isFile() || !new File(bin).canExecute()) {
                    result = "Vídeo ou motor indisponível";
                    break;
                }
                Network network = online();
                if (network == null) {
                    report("Sem internet validada • aguardando rede…");
                    Thread.sleep(500);
                    continue;
                }
                report(attempt == 0 ? "Conectando ao YouTube…" : "Reconectando • tentativa " + attempt);
                attempt++;
                transmit(args, network);
                if (stopping) break;
                report("Envio interrompido • nova tentativa em até 5 s");
                for (int n = 0; !stopping && n < 10 && network.equals(online()); n++) {
                    Thread.sleep(500);
                }
            }
        } catch (Exception e) {
            result = "Falha ao executar o motor de transmissão";
        } finally {
            String message = result;
            new Handler(Looper.getMainLooper()).post(() -> {
                if (running && lock != null && lock.isHeld()) {
                    status = message;
                    stopSelf();
                }
            });
        }
    }

    private synchronized void cancel() {
        stopping = true;
        Process p = process;
        if (p != null) p.destroyForcibly();
    }

    public void onDestroy() {
        cancel();
        if (lock != null && lock.isHeld()) lock.release();
        running = false;
        super.onDestroy();
    }
}

