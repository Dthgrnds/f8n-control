package se.atelje.vag;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.util.AtomicFile;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import java.io.*;

import static se.atelje.vag.Words.t;

public final class MainActivity extends Activity {
    private static final int IMPORT=10,OPEN=11,SAVE=12,RENDER=13,RENDER_ALL=14;
    private static final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private AtomicFile local;
    private long saved=-1;
    private SharedPreferences prefs;
    private AudioManager manager;
    private AudioFocusRequest focus;
    private SoundOut audio;
    Engine engine;
    private Panel panel;
    private boolean foreground;
    private volatile boolean loading;
    private LinearLayout root;
    private BreakButton first,last;
    private final BroadcastReceiver unplugged=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){quiet();}};
    private final Runnable checkpoint=new Runnable(){public void run(){
        if(!foreground)return;saveLocal();ui.postDelayed(this,4500);
    }};
    private int prop(String name,int fallback){
        try{return Integer.parseInt(manager.getProperty(name));}catch(Exception x){return fallback;}
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        // After a restart of the process there is no pass. Liuku lies behind and comes forward.
        if(!BreakPass.valid()){finish();overridePendingTransition(0,0);return;}
        BreakPass.show(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        manager=(AudioManager)getSystemService(AUDIO_SERVICE);
        int sr=prop(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE,48000);
        if(sr<32000||sr>96000)sr=48000;
        File folder=new File(getFilesDir(),"vag");folder.mkdirs();
        local=new AtomicFile(new File(folder,"session.vag"));
        prefs=getSharedPreferences("vag_controls",MODE_PRIVATE);
        engine=new Engine(new Song(true),sr);
        for(int i=0;i<8;i++)engine.cc[i]=prefs.getInt("cc"+i,engine.cc[i]);
        for(int i=0;i<16;i++)engine.padNotes[i]=prefs.getInt("pad"+i,engine.padNotes[i]);
        engine.metronome=prefs.getBoolean("metronome",false);
        audio=new SoundOut(engine,prop(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER,192));
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener(change->{
                if(change<0)quiet(); // it stays silent until the user asks for sound again
            },ui).build();
        panel=new Panel(this);
        root=new LinearLayout(this);first=new BreakButton(this,-90);last=new BreakButton(this,90);
        arrange(getResources().getConfiguration());
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,in)->{
                Insets a=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(a.left,a.top,a.right,a.bottom);return in;
            });
        }
        setContentView(root);
        // Waits for the last save, if the user comes back at once.
        loading=true;
        io.execute(()->{
            try(InputStream f=local.openRead()){
                Song s=Song.read(f);
                ui.post(()->{engine.change(s);saved=engine.revision;loading=false;panel.invalidate();});
            }catch(FileNotFoundException x){ui.post(()->{loading=false;panel.invalidate();});}
            catch(Exception x){
                // Kept aside, so that the next save does not write over it.
                local.getBaseFile().renameTo(new File(folder,"unreadable.vag"));
                ui.post(()->{loading=false;toast("Kunde inte läsa föregående projekt.");});
            }
        });
    }
    /** BREAK OVER? EXIT HERE! at the top and the bottom, or at both ends when the phone lies down. */
    private void arrange(android.content.res.Configuration c){
        boolean flat=c.screenWidthDp>c.screenHeightDp;int size=dp(flat?68:60);
        root.removeAllViews();root.setOrientation(flat?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        LinearLayout.LayoutParams edge=flat?new LinearLayout.LayoutParams(size,-1):new LinearLayout.LayoutParams(-1,size);
        root.addView(first,edge);
        root.addView(panel,flat?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
        root.addView(last,new LinearLayout.LayoutParams(edge));
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c){
        super.onConfigurationChanged(c);if(root!=null)arrange(c);
    }
    /** All sound ends now, and nothing starts it again but the user. */
    void quiet(){
        if(audio==null)return;
        engine.stop();audio.stop();engine.stop();
        manager.abandonAudioFocusRequest(focus);panel.invalidate();
    }
    boolean sounding(){return audio!=null&&audio.sounding();}
    void shut(){quiet();for(int i=IMPORT;i<=RENDER_ALL;i++)finishActivity(i);finish();overridePendingTransition(0,0);}
    @Override protected void onResume(){
        super.onResume();
        if(!BreakPass.valid()||panel==null){finish();return;}
        foreground=true;registerReceiver(unplugged,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        ui.postDelayed(checkpoint,4500);panel.wake();
    }
    /** Only ever called by a press. */
    boolean resumeAudio(){
        if(!foreground||!BreakPass.valid())return false;
        if(audio.sounding())return true;
        if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){toast("Ljudet används av en annan app. Försök igen.");return false;}
        engine.stop();audio.start();panel.invalidate();return audio.sounding(); // nothing pressed while it was silent may sound now
    }
    @Override protected void onPause(){
        if(foreground){
            foreground=false;unregisterReceiver(unplugged);ui.removeCallbacks(checkpoint);panel.sleep();quiet();saveLocal();
        }
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(isFinishing()&&BreakPass.shows(this))BreakPass.done(); // closed by Android or from the list of apps
        super.onDestroy();
    }
    String error(){return loading?t("Öppnar projekt …"):t(audio.error);}
    @SuppressWarnings("deprecation") @Override public void onBackPressed(){
        if(panel!=null&&panel.page!=0)panel.navigate(0);else BreakPass.done();
    }
    private void saveLocal(){
        if(loading||saved==engine.revision)return;
        Engine e=engine;
        Song copy;
        synchronized(e){
            saved=e.revision;copy=e.song.snapshot();
            SharedPreferences.Editor edit=prefs.edit();
            for(int i=0;i<8;i++)edit.putInt("cc"+i,e.cc[i]);
            for(int i=0;i<16;i++)edit.putInt("pad"+i,e.padNotes[i]);
            edit.apply();
        }
        io.execute(()->{
            FileOutputStream out=null;
            try{out=local.startWrite();copy.write(out);local.finishWrite(out);}
            catch(IOException x){local.failWrite(out);ui.post(()->{saved=-1;toast("Det gick inte att spara lokalt.");});}
        });
    }
    void toast(String msg){Toast.makeText(this,t(msg),Toast.LENGTH_SHORT).show();}
    int styleMode(){return Math.max(0,Math.min(2,prefs.getInt("tilvikStyle",0)));}
    @SuppressWarnings("deprecation") void setBars(int background,boolean paper){
        Window w=getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(background));w.setStatusBarColor(background);w.setNavigationBarColor(background);
        int flags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        View root=w.getDecorView();int old=root.getSystemUiVisibility();
        root.setSystemUiVisibility(paper?old|flags:old&~flags);
    }
    AlertDialog.Builder dialog(String title){
        int theme=styleMode()==1?R.style.VagDialogPaper:styleMode()==2?R.style.VagDialogRed:R.style.VagDialogBlack;
        return new AlertDialog.Builder(this,theme).setTitle(t(title));
    }
    void appearance(){
        AlertDialog.Builder a=dialog("Utseende");
        Context ctx=a.getContext();
        LinearLayout row=new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);row.setPadding(dp(13),dp(14),dp(13),dp(10));
        String[] names=t(new String[]{"Svart","Ljust","Rött"});
        int[] fill={0xff000000,0xfff3f1ec,0xff160202}, ink={0xfff3f5f8,0xff0a0a0a,0xfff4382d};
        AlertDialog picker=a.setView(row).setNegativeButton(t("Stäng"),null).create();
        for(int i=0;i<3;i++){
            int id=i;
            Button b=new Button(ctx);
            b.setText(names[i]);b.setAllCaps(false);b.setTextSize(15);
            b.setTypeface(Typeface.DEFAULT_BOLD);b.setTextColor(ink[i]);b.setPadding(0,0,0,0);
            android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable();
            surface.setColor(fill[i]);surface.setCornerRadius(dp(8));
            surface.setStroke(dp(styleMode()==i?3:1),styleMode()==i?panel.valueInk(engine.track):0xff777777);
            b.setBackground(surface);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(66),1);
            lp.setMargins(dp(4),0,dp(4),0);row.addView(b,lp);
            b.setOnClickListener(v->{prefs.edit().putInt("tilvikStyle",id).apply();panel.applyStyle(id);picker.dismiss();});
        }
        picker.show();
    }
    void confirm(String title,String message,String action,Runnable run){
        dialog(title).setMessage(t(message)).setPositiveButton(t(action),(d,i)->{run.run();panel.invalidate();})
            .setNegativeButton(t("Avbryt"),null).show();
    }
    void menu(){
        String[] items={"Nytt tomt projekt","Öppna projekt …","Spara en kopia …","Exportera aktuell scen som WAV",
            "Exportera scener 1–8 som WAV","Läs in WAV i samplern",engine.metronome?"Stäng av metronomen":"Slå på metronomen","Så spelar du","Återställ demoprojekt","Tysta alla toner","Utseende"};
        dialog("våg   /   Tilvik    1.1").setItems(t(items),(d,i)->{
            switch(i){
                case 0:case 8:
                    confirm(i==0?"Nytt projekt?":"Öppna demot?","Det aktiva projektet ersätts. Spara en kopia först om du vill behålla det.","Fortsätt",
                        ()->{engine.change(new Song(i==8));panel.navigate(0);saveLocal();});break;
                case 1:confirm("Öppna ett projekt?","Ett inläst projekt ersätter den aktiva sessionen.","Välj fil",()->file(OPEN));break;
                case 2:file(SAVE);break;case 3:file(RENDER);break;case 4:file(RENDER_ALL);break;
                case 5:loadWav();break;case 6:metronome();break;case 7:guide();break;
                case 9:engine.stop();break;case 10:appearance();break;
            }
        }).setNegativeButton(t("Stäng"),null).show();
    }
    private void guide(){dialog("Spela med Våg").setMessage(t(Words.GUIDE)).setPositiveButton(t("Klar"),null).show();}
    void metronome(){
        engine.metronome=!engine.metronome;prefs.edit().putBoolean("metronome",engine.metronome).apply();
        toast(engine.metronome?"Metronom på":"Metronom av");panel.invalidate();
    }
    void pickPreset(int t){
        String[] list=Song.PATCH[t];
        dialog(t(Song.TRACK[t])+"  ·  "+t("Ljud")).setItems(t(list),(d,i)->{engine.preset(t,i);panel.invalidate();})
            .setNegativeButton(t("Avbryt"),null).show();
    }
    void adjust(int t,int k){
        Song s=engine.song;
        boolean tempo=k<0,shape=k==0&&t<2;
        int original=tempo?s.bpm:s.pot[t][k];
        AlertDialog.Builder a=dialog(tempo?"Tempo":Song.LABEL[t][k]);
        Context ctx=a.getContext();
        LinearLayout box=new LinearLayout(ctx);box.setOrientation(LinearLayout.VERTICAL);
        int p=dp(22);box.setPadding(p,p,p,p);
        TextView text=new TextView(ctx);text.setTextColor(panel.valueInk(t));text.setTextSize(20);text.setGravity(Gravity.CENTER);
        SeekBar slider=new SeekBar(ctx);slider.setMax(tempo?200:shape?5:127);
        slider.setProgress(tempo?original-40:shape?Engine.waveIndex(original):original);
        box.addView(text);box.addView(slider,-1,dp(60));
        LinearLayout buttons=new LinearLayout(ctx);box.addView(buttons);
        for(int sign:new int[]{-1,1}){
            Button b=new Button(ctx);b.setText(sign<0?"−":"+");
            b.setOnClickListener(v->slider.setProgress(slider.getProgress()+sign));
            buttons.addView(b,new LinearLayout.LayoutParams(0,dp(50),1));
        }
        Runnable update=()->text.setText(tempo?s.bpm+" BPM":t(Panel.value(t,k,s.pot[t][k])));
        update.run();
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int v,boolean user){
                if(tempo){s.bpm=v+40;engine.revision++;}
                else engine.set(t,k,shape?Math.round(v*127/5f):v);
                update.run();panel.invalidate();
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        a.setView(box).setPositiveButton(t("Klar"),null);
        if(tempo)a.setNeutralButton(t(engine.metronome?"Stäng av metronomen":"Slå på metronomen"),(d,i)->metronome());
        a.setNegativeButton(t("Ångra"),(d,i)->{if(tempo){s.bpm=original;engine.revision++;}else engine.set(t,k,original);}).show();
    }
    int dp(int d){return Math.round(getResources().getDisplayMetrics().density*d);}
    void loadWav(){file(IMPORT);}
    @SuppressWarnings("deprecation") private void file(int what){
        boolean create=what>=SAVE;
        Intent intent=new Intent(create?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(!create?"*/*":what==SAVE?"application/octet-stream":"audio/wav");
        if(create)intent.putExtra(Intent.EXTRA_TITLE,what==SAVE?"Vag.vag":what==RENDER?"Vag-scen.wav":"Vag-alla.wav");
        try{startActivityForResult(intent,what);}catch(ActivityNotFoundException ex){toast("Ingen filväljare hittades.");}
    }
    private String name(Uri u){
        try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)return c.getString(0);
        }catch(Exception ignored){}
        return t("Eget ljud");
    }
    @SuppressWarnings("deprecation") @Override protected void onActivityResult(int what,int result,Intent data){
        super.onActivityResult(what,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null||what<IMPORT||what>RENDER_ALL)return;
        Uri uri=data.getData();
        final Song copy;
        synchronized(engine){copy=what>=SAVE?engine.song.snapshot():null;}
        if(what<SAVE)loading=true;
        io.execute(()->{
            try{
                if(what<SAVE)try(InputStream f=getContentResolver().openInputStream(uri)){
                    if(f==null)throw new IOException();
                    if(what==OPEN){
                        Song s=Song.read(f);ui.post(()->{engine.change(s);loading=false;panel.navigate(0);saveLocal();toast("Projektet öppnades");});
                    }else{
                        Wave w=Wave.read(f,name(uri));ui.post(()->{engine.loadSample(w);engine.choose(2);loading=false;panel.navigate(0);saveLocal();toast("Sample inläst");});
                    }
                }else try(OutputStream f=getContentResolver().openOutputStream(uri,"wt")){
                    if(f==null)throw new IOException();
                    if(what==SAVE)copy.write(f);else Wave.export(copy,f,what==RENDER_ALL);
                    ui.post(()->toast(t("Sparade ")+name(uri)));
                }
            }catch(Exception e){ui.post(()->{loading=false;toast(t("Filfel. ")+t(e.getMessage()==null?"Kontrollera filformatet.":e.getMessage()));});}
        });
    }
}

