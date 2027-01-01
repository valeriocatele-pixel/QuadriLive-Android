package com.quadrilive.app;

import android.app.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.InputType;

public final class GameActivity extends Activity {
    private final Handler main=new Handler(Looper.getMainLooper());
    private EditText key;
    private Button start,stop;
    private TextView status;
    private boolean pending;
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView label(LinearLayout box,String text,int size,int color) {
        TextView v=new TextView(this);
        v.setText(text); v.setTextSize(size); v.setTextColor(color);
        v.setPadding(0,dp(4),0,dp(5)); box.addView(v); return v;
    }
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("game","Modo Gamer",NotificationManager.IMPORTANCE_LOW));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(0xff101628);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(28),dp(12),dp(28),dp(12));
        scroll.addView(box);setContentView(scroll);
        label(box,"QUADRILIVE    /    GAMER     0.4",14,0xff65eed0);
        label(box,"Transmitir a corrida",26,0xffffffff);
        label(box,"720p  •  Até 30 fps  •  Som interno  •  Sem microfone",16,0xffafc7fa);
        label(box,"Deixe o jogo aberto em paisagem e ative Não perturbe. Ao autorizar, a tela inteira, incluindo notificações, poderá aparecer na live. Volte ao jogo pelos Recentes.",15,0xffd7dfef);
        key=new EditText(this);
        key.setSingleLine(true);key.setSaveEnabled(false);
        key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        key.setHint("Chave de transmissão do YouTube");
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(key);
        LinearLayout buttons=new LinearLayout(this);box.addView(buttons);
        start=new Button(this);start.setText("Autorizar e transmitir");
        start.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff65eed0));
        start.setTextColor(0xff08162b);
        buttons.addView(start,new LinearLayout.LayoutParams(0,dp(54),1));
        stop=new Button(this);stop.setText("Encerrar");
        buttons.addView(stop,new LinearLayout.LayoutParams(0,dp(54),1));
        status=label(box,"",16,0xff65eed0);
        label(box,"Confira o sinal no Studio. Para parar, use a notificação ou volte aqui. Se a conexão cair, inicie novamente.",14,0xffafc7fa);
        start.setOnClickListener(v->begin());
        stop.setOnClickListener(v->startService(new Intent(this,GameService.class).setAction("STOP")));
    }
    private String value(){return key.getText().toString().trim();}
    private void begin() {
        if(!value().matches("[A-Za-z0-9_-]+")) {
            key.setError("Informe apenas a chave");return;
        }
        pending=true;start.setEnabled(false);
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},10);
        else ask();
    }
    private void ask() {
        startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),11);
    }
    public void onRequestPermissionsResult(int request,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(request,permissions,result);
        if(request!=10) return;
        if(result.length>0 && result[0]==PackageManager.PERMISSION_GRANTED) ask();
        else {pending=false;GameService.status="Autorize o áudio para capturar o som interno.";}
    }
    protected void onActivityResult(int request,int result,Intent grant) {
        super.onActivityResult(request,result,grant);
        if(request!=11) return;
        pending=false;
        if(result!=RESULT_OK || grant==null || value().isEmpty() || LiveService.running) {
            GameService.status="Início cancelado";return;
        }
        startForegroundService(new Intent(this,GameService.class).putExtra("grant",grant)
            .putExtra("key",value()));
        key.setText("");
        main.postDelayed(()->{if(GameService.running && !isFinishing() && hasWindowFocus()) moveTaskToBack(true);},600);
    }
    private final Runnable refresh=new Runnable(){
        public void run(){
            boolean active=GameService.running;
            key.setEnabled(!active && !pending);
            start.setEnabled(!active && !pending && !LiveService.running);
            stop.setEnabled(active);
            status.setText(LiveService.running?"Encerre a live de vídeo primeiro":GameService.status);
            main.postDelayed(this,500);
        }
    };
    protected void onResume(){super.onResume();refresh.run();}
    protected void onPause(){main.removeCallbacks(refresh);super.onPause();}
}
