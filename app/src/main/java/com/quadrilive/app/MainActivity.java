package com.quadrilive.app;
import android.app.*; import android.os.Bundle; import android.content.*; import android.net.Uri; import android.view.*; import android.widget.*; import android.text.InputType; import java.io.*; import java.util.*;
public class MainActivity extends Activity {
 VideoView preview; EditText key; TextView status; Button start,stop,pick;  File video; boolean busy; final int PICK=42;
 void say(String s){runOnUiThread(()->status.setText(s));}
 Button button(LinearLayout l,String s,Runnable r){Button b=new Button(this);b.setText(s);l.addView(b);b.setOnClickListener(v->r.run());return b;}
 public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(24,24,24,24); ScrollView scroll=new ScrollView(this);scroll.addView(l);setContentView(scroll);TextView title=new TextView(this);title.setText("QuadriLive Gamer • 0.4");title.setTextSize(28);l.addView(title);if(android.os.Build.VERSION.SDK_INT>=29) {
 Button game=button(l,"Modo Gamer • Tela e som interno",()->{
 if(LiveService.running || copying){say("Encerre a transmissão de vídeo primeiro");return;}
 preview.pause();startActivity(new Intent(this,GameActivity.class));});
 game.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff65eed0));
 game.setTextColor(0xff08162b);
 }
 preview=new VideoView(this);l.addView(preview,new LinearLayout.LayoutParams(-1,300));pick=button(l,"Selecionar vídeo",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("video/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,PICK);});button(l,"Reproduzir / pausar prévia",()->{if(video!=null){if(preview.isPlaying())preview.pause();else preview.start();}});key=new EditText(this);key.setHint("Chave de transmissão do YouTube");key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);l.addView(key);start=button(l,"Iniciar transmissão",()->begin());stop=button(l,"Encerrar transmissão",()->startService(new Intent(this,LiveService.class).setAction("STOP")));stop.setEnabled(false);status=new TextView(this);status.setText("Selecione um vídeo. A live pode continuar em segundo plano.");status.setTextSize(18);l.addView(status);TextView info=new TextView(this);info.setText("O contador mostra a saída do app. Confirme no YouTube Studio se a live está no ar.");l.addView(info);refresh.run();}
 protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r!=PICK||c!=RESULT_OK||d==null)return;Uri u=d.getData();copying=true;pick.setEnabled(false);start.setEnabled(false);say("Copiando vídeo…");new Thread(()->{File f=new File(getCacheDir(),"input.video");try(InputStream in=getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(f)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);video=f;runOnUiThread(()->{preview.setVideoURI(Uri.fromFile(f));preview.seekTo(1);status.setText("Vídeo pronto");});}catch(Exception e){video=null;f.delete();say("Falha ao copiar vídeo");}finally{runOnUiThread(()->{copying=false;pick.setEnabled(true);start.setEnabled(true);});}}).start();}
 
 android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
 Runnable refresh=new Runnable(){public void run(){boolean active=LiveService.running; if(active||busy){status.setText(LiveService.status);busy=active;}stop.setEnabled(active);if(active){start.setEnabled(false);pick.setEnabled(false);key.setEnabled(false);}else if(!copying){start.setEnabled(true);pick.setEnabled(true);key.setEnabled(true);}handler.postDelayed(this,1000);}};
 boolean copying=false;
 void begin(){if(GameService.running){say("Encerre o modo Gamer primeiro");return;}if(LiveService.running||video==null){say("Selecione um vídeo primeiro");return;}String k=key.getText().toString().trim();if(!k.matches("[A-Za-z0-9_-]+")){say("Chave inválida ou vazia");return;}preview.pause();busy=true;startForegroundService(new Intent(this,LiveService.class).putExtra("path",video.getAbsolutePath()).putExtra("key",k));}
 protected void onDestroy(){handler.removeCallbacks(refresh);super.onDestroy();}
 }
