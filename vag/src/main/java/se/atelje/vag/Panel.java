package se.atelje.vag;

import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.util.Arrays;
import java.util.Locale;

import static se.atelje.vag.Words.t;

/** A single multitouch panel. All geometry is in logical units relative to the safe viewport. */
final class Panel extends View {
    // Tilvik family controls. The high-contrast accent is for text, the vivid
    // channel colour is for dials, number plates, selected steps and strips.
    private int BG,INK,SUB,DIM,FACE,EDGE,HOLE,RED,CAP,ON,KEYFILL,KEYINK,PLAYHEAD,ACTIVE,WELL;
    private static final int[] CHANNEL={0xff17b0a8,0xffef7f1a,0xff378add,0xffe24b4a};
    private static final int[] DAYTEXT={0xff006960,0xff934000,0xff0a5592,0xffaa2522};
    private static final int[] NIGHTTEXT={0xff47cec3,0xffffa551,0xff73bafb,0xffff7673};
    private final int[] ACC=CHANNEL.clone(), TINT=new int[4];
    private android.graphics.drawable.Drawable wordmark;
    private BitmapShader pattern;
    private final Matrix tileMatrix=new Matrix();
    private int mode;
    private static final int THEME=26,SOUND=27;
    private static final int MENU=1,CLICK=2,TEMPO=3,PLAY=4,REC=5,TAB=6,NAV=7,PREV=8,NEXT=9,
        PRESET=10,LOAD=11,POT=12,OCT=13,KEY=14,PAD=15,STEP=16,LENGTH=17,CLEAR=18,SCENE=19,
        MUTE=20,PAT=21,CHAIN=22,COPY=23,SEL=24,TRACKPAT=25;
    private static final String[] NAVS={"Scener","Instrument","Sequencer"};
    private static final String[] NOTES={"C","C♯","D","D♯","E","F","F♯","G","G♯","A","A♯","B"};
    private static final String[] WHITE={"C","D","E","F","G","A","B"};
    private static final int[] WHITE_N={0,2,4,5,7,9,11};
    private static final int[] BLACK_N={1,3,-1,6,8,10,-1};
    private static final Typeface MED=Typeface.create("sans-serif-medium",Typeface.NORMAL),
        BOLD=Typeface.create("sans-serif",Typeface.BOLD), MONO=Typeface.MONOSPACE,
        HEAVY=Typeface.create("sans-serif-black",Typeface.NORMAL);
    final MainActivity host;
    final Engine e;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final Path path=new Path();
    private final RectF rect=new RectF();
    private Canvas c;
    private float scale=1,W,H,top,bottom;
    private int accent,t;
    private boolean wide,awake;
    int page=0;
    private int gate=1;
    private long lastRev=-1,until;
    private int prevStep=-2;
    private boolean prevSound;
    private String prevError="";
    private static final class Hit{
        int type,value;float x,y,w,h;
        boolean inside(float a,float b){return a>=x&&a<=x+w&&b>=y&&b<=y+h;}
    }
    private final Hit[] hits=new Hit[100];
    private int used;
    private static final class Finger {
        int type,value,origin,track;
        float x,y;
        long at;
        boolean adjusting,sideways;
    }
    private final Finger[] fingers=new Finger[32];
    Panel(MainActivity a){
        super(a);host=a;e=a.engine;
        for(int i=0;i<hits.length;i++)hits[i]=new Hit();
        wordmark=a.getDrawable(R.drawable.vag_wordmark).mutate();
        applyStyle(a.styleMode());
        setFocusable(true);setClickable(true);
        setContentDescription(t("Våg, synthesizer med fyra spår"));
    }
    void applyStyle(int idx){
        mode=idx;
        boolean paper=idx==1,red=idx==2;
        BG=paper?0xfff3f1ec:0xff000000;
        INK=red?0xfff0382c:paper?0xff0c0f13:0xfff3f5f8;
        FACE=red?0xff160202:paper?0xffffffff:0xff15181d;
        EDGE=red?0xff6a1812:paper?0xffb6b5b1:0xff3a414c;
        SUB=red?0xffdb372b:paper?0xff54585e:0xffa4adb8;
        DIM=red?0xff96241b:paper?0xff6f747b:0xff818996;
        HOLE=red?0xff060000:paper?0xfff9f8f5:0xff080a0c;
        WELL=red?0xff1d0303:paper?0xffe5e3dd:0xff222831;
        RED=red?0xffe5261c:paper?0xffd9291e:0xffe5281e;
        CAP=red?0xffb81f17:paper?0xff2a313b:0xffdde2e9;
        ON=0xff000000;KEYFILL=red?0xffbc2b20:0xfffafafa;KEYINK=red?0xff070000:0xff0a0a0a;
        PLAYHEAD=red?0xffff4336:paper?0xff916d39:0xfff2c21a;
        ACTIVE=red?0xffeb3026:paper?0xff238b3e:0xff35b558;
        for(int i=0;i<4;i++){ACC[i]=red?0xffe5261c:CHANNEL[i];TINT[i]=red?INK:paper?DAYTEXT[i]:NIGHTTEXT[i];}
        wordmark.setTint(INK);pattern=null;
        setBackgroundColor(BG);
        host.setBars(BG,paper);invalidate();
    }
    int valueInk(int track){return TINT[track];}
    // Seamless four-row fragment of the Tilvik tile. Shared edges are drawn once.
    private void texture(){
        if(pattern==null){
            Bitmap bmp=Bitmap.createBitmap(540,312,Bitmap.Config.ARGB_8888);
            Canvas sheet=new Canvas(bmp);
            Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeJoin(Paint.Join.ROUND);pen.setStrokeCap(Paint.Cap.ROUND);
            Path hex=new Path();hex.moveTo(-45,26);hex.lineTo(-45,-26);hex.lineTo(0,-52);hex.lineTo(45,-26);
            for(int j=-1;j<5;j++)for(int i=-1;i<=6;i++){
                sheet.save();sheet.translate(i*90+(j%2==0?45:0),j*78+39);
                pen.setColor(INK);pen.setStrokeWidth(3.3f);sheet.drawPath(hex,pen);
                sheet.rotate((i*120+j*180)%360);
                pen.setStrokeWidth(6);sheet.drawLine(-19,-14,19,-14,pen);sheet.drawLine(0,-14,0,20,pen);
                sheet.restore();
            }
            pattern=new BitmapShader(bmp,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);
            tileMatrix.setScale(.3333333f,.3333333f);pattern.setLocalMatrix(tileMatrix);
        }
        color(INK);p.setShader(pattern);p.setFilterBitmap(true);
        p.setAlpha(mode==1?16:mode==2?23:19);
        c.drawRect(0,0,W,H,p);p.setShader(null);p.setAlpha(255);
    }
    private final Runnable clock=new Runnable(){@Override public void run(){
        if(!awake)return;
        long now=SystemClock.uptimeMillis();
        if(prevStep!=e.step||e.revision!=lastRev||prevSound!=host.sounding()||!prevError.equals(host.error())){
            prevStep=e.step;lastRev=e.revision;prevSound=host.sounding();
            prevError=host.error();until=now+460;invalidate();
        }else if(until>0&&now>=until){until=0;invalidate();}
        postDelayed(this,e.running?24:105);
    }};
    void wake(){removeCallbacks(clock);awake=true;post(clock);invalidate();}
    void sleep(){awake=false;removeCallbacks(clock);clearPointers();}
    void navigate(int dest){
        page=Math.min(1,Math.max(-1,dest));clearPointers();invalidate();
    }
    private void hit(int type,int val,float x,float y,float w,float h){
        Hit a=hits[used++];a.type=type;a.value=val;a.x=x;a.y=y;a.w=w;a.h=h;
    }
    private Hit find(float x,float y){for(int i=used-1;i>=0;i--)if(hits[i].inside(x,y))return hits[i];return null;}
    private static int alpha(int color,int a){return color&0xffffff|a<<24;}
    private void color(int col){p.setShader(null);p.setColor(col);p.setStyle(Paint.Style.FILL);}
    private void stroke(int col,float width){color(col);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeWidth(width);}
    private void box(float x,float y,float w,float h,float r,int col){
        color(col);c.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    private void outline(float x,float y,float w,float h,float r,int col,float thickness){
        stroke(col,thickness);c.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    private void circle(float x,float y,float r,int col){color(col);c.drawCircle(x,y,r,p);}
    private void ring(float x,float y,float r,float width,int col){stroke(col,width);c.drawCircle(x,y,r,p);}
    private void line(float x,float y,float xx,float yy,int col,float width){stroke(col,width);c.drawLine(x,y,xx,yy,p);}
    private void arc(float x,float y,float r,float deg,float len,int col,float width){
        rect.set(x-r,y-r,x+r,y+r);stroke(col,width);c.drawArc(rect,deg,len,false,p);
    }
    private void label(String s,float x,float y,float size,int col,Typeface font,Paint.Align a,float max){
        s=t(s);color(col);p.setTypeface(font);p.setTextAlign(a);p.setTextSize(size);
        float len=p.measureText(s);
        if(len>max&&max>0){float factor=max/len;
            if(factor<.72f){
                int num=p.breakText(s,true,max-p.measureText("…"),null);
                s=s.substring(0,Math.max(0,num))+"…";
            }else p.setTextSize(size*factor);
        }
        c.drawText(s,x,y-(p.descent()+p.ascent())/2,p);
    }
    private void mid(String s,float x,float y,float size,int col,Typeface f,float max){label(s,x,y,size,col,f,Paint.Align.CENTER,max);}
    private void left(String s,float x,float y,float size,int col,Typeface f,float max){label(s,x,y,size,col,f,Paint.Align.LEFT,max);}
    private void right(String s,float x,float y,float size,int col,Typeface f,float max){label(s,x,y,size,col,f,Paint.Align.RIGHT,max);}
    private void arrow(float x,float y,int d,int col){
        line(x-2.6f*d,y-5.2f,x+2.6f*d,y,col,1.9f);line(x+2.6f*d,y,x-2.6f*d,y+5.2f,col,1.9f);
    }
    private void sign(float x,float y,boolean plus,int col){
        line(x-5,y,x+5,y,col,1.9f);if(plus)line(x,y-5,x,y+5,col,1.9f);
    }
    private void button(String text,int type,int val,float x,float y,float w,float h,boolean on,int tint){
        box(x,y,w,h,7,on?tint:FACE);
        if(!on)outline(x+.5f,y+.5f,w-1,h-1,7,EDGE,1);
        mid(text,x+w/2,y+h/2,Math.min(14,h*.43f),on?ON:INK,BOLD,w-10);
        hit(type,val,x,y,w,h);
    }
    private static String noteName(int n){return NOTES[n%12]+(n/12-1);}
    private static String pat(int p){return String.valueOf((char)('A'+p));}
    private static String two(int v){return v<10?"0"+v:""+v;}
    static String value(int t,int k,int v){
        if(t<2&&k==0)return Song.WAVE[Engine.waveIndex(v)];
        if((t<2&&k==1)||(t==2&&k==2)||(t==3&&k==2)){
            double hz=Engine.hz(v)*(t==1?.72:1);
            return hz<1000?Math.round(hz)+" Hz":String.format(Locale.ROOT,"%.1f kHz",hz/1000);
        }
        if(t<3&&(k==4||k==5||k==7)){
            double sec=k==4?Engine.attack(v):k==5?Engine.decay(v):Engine.release(v);
            return sec<1?Math.round(sec*1000)+" ms":String.format(Locale.ROOT,"%.2f s",sec);
        }
        if(t==3&&k==0)return String.format(Locale.ROOT,"%+.1f st",(v-64)*12./64);
        return Math.round(v*100/127f)+" %";
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float width=getWidth()-getPaddingLeft()-getPaddingRight(),height=getHeight()-getPaddingTop()-getPaddingBottom();
        if(width<20||height<20)return;
        c=canvas;used=0;
        wide=width>height*1.07f;
        W=wide?Math.min(875,Math.max(736,width/height*361)):400;
        scale=width/W;H=height/scale;
        c.save();c.translate(getPaddingLeft(),getPaddingTop());c.scale(scale,scale);
        t=e.track;accent=ACC[t];texture();
        float head=wide?Math.min(56,H*.164f):Math.min(66,H*.089f);
        float tabs=wide?head:Math.min(49,H*.07f);
        header(wide?W*.465f:W,head);
        tracks(wide?W*.465f:0,wide?0:head,wide?W*.535f:W,tabs);
        float navH=wide?Math.min(51,H*.14f):Math.min(66,H*.092f);
        footer(H-navH,navH);
        float pad=wide?Math.min(10,H*.032f):Math.min(10,H*.014f);
        top=head+(wide?0:tabs)+pad;bottom=H-navH-pad;
        if(page==0)instrument();
        else if(page==1)sequencer();
        else scenes();
        String error=host.error();
        if(!error.isEmpty()){
            box(W/2-145,top+6,290,36,9,HOLE);mid(error,W/2,top+24,14,INK,BOLD,275);
        }else if(!host.sounding()){
            // Våg opens silent, and is silent after each interruption, until the user asks for sound.
            box(W/2-145,top+4,290,44,9,INK);mid("Ljudet är av. Tryck här för ljud.",W/2,top+26,15,BG,BOLD,275);
            hit(SOUND,0,W/2-145,top,290,52);
        }
        c.restore();c=null;
    }
    private void brand(float x,float y,float a){
        c.save();c.translate(x,y);c.scale(a,a);
        path.reset();path.moveTo(0,-16);path.lineTo(13.85f,-8);path.lineTo(13.85f,8);
        path.lineTo(0,16);path.lineTo(-13.85f,8);path.lineTo(-13.85f,-8);path.close();
        stroke(INK,1.55f);c.drawPath(path,p);
        line(-6,-4.3f,6,-4.3f,INK,2.4f);line(0,-4.3f,0,6.2f,INK,2.4f);
        c.translate(25,-15.8f);wordmark.setBounds(0,0,53,32);wordmark.draw(c);
        c.restore();
    }
    private void header(float w,float h){
        float k=w/400f;
        // Keep the Tilvik mark and transport circles round at every aspect ratio.
        float hitHeight=h;
        h/=k;
        float y=h/2;
        c.save();c.scale(k,k);
        box(0,0,400,h,0,BG);
        brand(28,y,Math.min(1,h/52f));
        // Half-lit disk, as in the other Tilvik utilities.
        ring(133,y,9.3f,1.7f,INK);
        color(INK);rect.set(123.7f,y-9.3f,142.3f,y+9.3f);c.drawArc(rect,-90,180,true,p);
        // The dot flashes on each beat.
        boolean link=e.metronome,beat=link&&(!e.running||(e.step&3)==0);
        float badge=Math.min(24,h*.5f);
        outline(156,y-badge/2,52,badge,4,link?ACTIVE:DIM,1.2f);
        circle(165,y,3,beat?ACTIVE:DIM);
        mid("KLICK",186.5f,y,12.4f,link?INK:SUB,BOLD,33);
        mid(""+e.song.bpm,237,y-5.8f,Math.min(22,h*.46f),INK,HEAVY,48);
        mid("BPM",237,y+11.4f,10,SUB,BOLD,42);
        float r=Math.min(22,h*.375f);
        if(e.record)ring(286,y,r+2.7f,1.5f,INK);
        circle(286,y,r,RED);
        mid("REC",286,y,r*.625f,mode==2?ON:0xffffffff,HEAVY,1.68f*r);
        box(340-r,y-r,2*r,2*r,4,INK);
        if(e.running)box(340-r*.37f,y-r*.37f,r*.74f,r*.74f,1.5f,BG);
        else{
            path.reset();path.moveTo(340-r*.24f,y-r*.397f);path.lineTo(340+r*.405f,y);
            path.lineTo(340-r*.24f,y+r*.397f);path.close();color(BG);c.drawPath(path,p);
            stroke(BG,2.1f);c.drawPath(path,p);
        }
        for(int i=-1;i<=1;i++)circle(382,y+i*6.4f,1.85f,INK);
        c.restore();
        h=hitHeight;
        hit(MENU,0,0,0,111*k,h);hit(THEME,0,111*k,0,43*k,h);hit(CLICK,0,154*k,0,56*k,h);
        hit(TEMPO,0,210*k,0,50*k,h);hit(REC,0,260*k,0,53*k,h);
        hit(PLAY,0,313*k,0,52*k,h);hit(MENU,0,365*k,0,35*k,h);
    }
    private void tracks(float x,float y,float w,float h){
        float gap=4,cw=(w-12-gap*3)/4,hh=Math.min(46,h-2),cy=y+h/2;
        box(x,y,w,h,0,BG);
        for(int i=0;i<4;i++){
            boolean active=i==t;
            float xx=x+6+i*(cw+gap);
            box(xx,cy-hh/2,cw,hh,6,active?ACC[i]:FACE);
            if(!active)outline(xx+.5f,cy-hh/2+.5f,cw-1,hh-1,6,EDGE,1);
            float bh=Math.min(22,hh*.64f);
            float bx=xx+5;
            box(bx,cy-bh/2,19,bh,3.8f,active?ON:ACC[i]);
            mid(""+(i+1),bx+9.5f,cy,14,active?ACC[i]:ON,HEAVY,17);
            mid(Song.TRACK[i],xx+cw/2+11,cy,14.2f,active?ON:INK,BOLD,cw-31);
            hit(TAB,i,xx-2,y,cw+4,h);
        }
    }
    private void footer(float y,float h){
        float cw=(W-24)/3;
        float hh=h-(wide?7:10);
        box(0,y,W,h,0,BG);
        for(int i=0;i<3;i++){
            float xx=6+i*(cw+6),x=xx+cw/2,cy=y+hh/2+2;
            boolean on=i-1==page;
            int col=on?BG:INK;
            box(xx,y+2,cw,hh,7,on?INK:FACE);
            if(!on)outline(xx+.5f,y+2.5f,cw-1,hh-1,7,EDGE,1);
            float ix=wide?x-50:x,iy=wide?cy:cy-hh*.17f;
            c.save();c.translate(ix,iy);float a=Math.min(1,hh/48f);c.scale(a,a);
            if(i==0){
                for(int j=0;j<4;j++)outline(-9+11*(j%2),-9+11*(j/2),7,7,1.4f,col,1.7f);
            }else if(i==1){
                for(int j=-1;j<=1;j++){
                    float y0=j==0?4:-3;line(j*8,-8,j*8,8,col,1.55f);
                    box(j*8-3.4f,y0-2.2f,6.8f,4.4f,.9f,col);
                }
            }else{
                for(int j=0;j<3;j++){float xx0=j==0?-9:j==1?0:-6;box(xx0,4-j*6,10,3.8f,1,col);}
            }
            c.restore();
            mid(NAVS[i],wide?x+7:x,wide?cy:cy+hh*.229f,wide?14.5f:13.6f,col,BOLD,cw-8);
            hit(NAV,i-1,x-W/6,y,W/3,h);
        }
    }

    private void instrument(){
        float h=bottom-top;
        if(wide){
            float w=W*.523f-14,head=Math.min(h*.29f,Math.max(46,h-212));
            screen(7,top,w,head);
            dials(5,top+head+5,w+4,h-head-5);
            performance(W*.523f+4,top,W*.477f-11,h);
        }else{
            float k=t==3?h*.412f:h*.321f;
            float head=t==3?h*.131f:h*.222f;
            screen(6,top,W-12,head);
            dials(4,top+head+5,W-8,h-k-head-10);
            performance(6,bottom-k,W-12,k);
        }
    }
    private void screen(float x,float y,float w,float h){
        Song s=e.song;int index=s.patch[t];
        boolean compact=h<87;
        float bar=compact?h:Math.min(49,h*.428f);
        int heading=e.record?RED:FACE,body=e.record?(mode==2?ON:0xffffffff):INK;
        box(x,y,w,h,7,alpha(HOLE,134));
        box(x,y,w,bar,compact?7:6,heading);
        if(!compact)box(x,y+bar/2,w,bar/2,0,heading);
        float yy=y+bar/2;
        String preset=t==2?s.sample.name:Song.PATCH[t][index];
        float offset=12;
        String number=t==2&&s.sample.external?"WAV":two(index+1);
        float nx=number.length()==2?29:39;
        outline(x+offset,yy-10,nx,20,3.8f,body,1.1f);
        mid(number,x+offset+nx/2,yy,12.5f,body,HEAVY,nx-4);
        float nameX=x+offset+nx+9;
        float max=x+w-nameX-(t==2?178:182);
        left(preset,nameX,yy,compact?20:22,body,HEAVY,Math.max(66,max));
        hit(PRESET,0,x,y,w-(t==2?174:92),bar);
        if(t==2){
            float hh=Math.min(34,bar-4);
            button("Läs WAV",LOAD,0,x+w-167,yy-hh/2,75,hh,true,accent);
        }else if(compact){
            wave(x+w-178,y+bar*.22f,78,bar*.56f,false);
        }else{
            right(t("Scen ")+(s.scene+1),x+w-133,yy,14.4f,body,BOLD,63);
            box(x+w-124,yy-11,23,22,4,body);
            mid(pat(s.pat(t)),x+w-112.5f,yy,14,heading,HEAVY,20);
            hit(NAV,-1,x+w-191,y,97,bar);
        }
        line(x+w-86,yy-10,x+w-86,yy+10,alpha(body,78),1);
        for(int i=0;i<2;i++){
            float xx=x+w-64+i*42;
            arrow(xx,yy,i==0?-1:1,body);hit(i==0?PREV:NEXT,0,xx-21,y,42,bar);
        }
        if(!compact)wave(x+12,y+bar+5,w-24,h-bar-11,true);
    }
    private void wave(float x,float y,float w,float h,boolean grid){
        float cy=y+h/2;
        int trace=!grid&&e.record?(mode==2?ON:0xffffffff):TINT[t];
        if(grid){
            for(int i=0;i<=12;i++)line(x+i*w/12,y,x+i*w/12,y+h,alpha(SUB,53),.7f);
            for(int i=0;i<=4;i++)line(x,y+h*i/4,x+w,y+h*i/4,alpha(SUB,i==2?109:50),.7f);
        }
        if(t==2||t==3){
            for(int i=0;i<90;i++){
                float xx=x+w*(i+.5f)/90;
                float amp;
                if(t==2)amp=e.song.sample.peaks[i*2]*h*.44f;
                else{
                    float[] data=Kit.data[e.selected[3]-36];
                    amp=0;for(int a=0;a<15;a++)amp=Math.max(amp,Math.abs(data[(int)((i+a/15f)*data.length/90)]));
                    amp*=h*.47f;
                }
                boolean on=t==3||(i*127>=90*e.song.pot[2][0]&&i*127<=90*e.song.pot[2][1]);
                line(xx,cy-Math.max(.7f,amp),xx,cy+Math.max(.7f,amp),on?trace:DIM,w/135);
            }
            return;
        }
        int shape=Engine.waveIndex(e.song.pot[t][0]);
        // Display a repeatable oscillator trace with a faint detuned second trace.
        for(int pass=grid?0:1;pass<2;pass++){
            path.reset();int segments=grid?448:106;
            for(int i=0;i<=segments;i++){
                double z=i/(double)segments*(t==0?3.4:2.35)+(pass==1?0:.075);
                double a=(z+.04)%1,b=(z*1.065+.135)%1;
                double v=Engine.osc(shape,a,b,.012);
                float yy=(float)(cy-v*h*(pass==1?.415:.34));
                float xx=x+i*w/segments;
                if(i==0)path.moveTo(xx,yy);else path.lineTo(xx,yy);
            }
            stroke(pass==1?trace:alpha(trace,54),pass==1?(grid?2.45f:1.75f):1.25f);c.drawPath(path,p);
        }
    }
    private void dials(float x,float y,float w,float h){
        float cw=w/4,ch=h/2,r=Math.min(cw*.36f,ch*.277f);
        for(int i=0;i<8;i++){
            float cx=x+(i%4+.5f)*cw,cy=y+(i/4+.5f)*ch;
            int raw=e.song.pot[t][i];float v=raw/127f;
            if(t<2&&i==0)v=Engine.waveIndex(raw)/5f;
            boolean adjusting=false;
            for(Finger f:fingers)if(f!=null&&f.type==POT&&f.track==t&&f.value==i)adjusting=true;
            float bx=cx-cw/2+2,by=cy-ch/2+1,bw=cw-4,bh=ch-2;
            box(bx,by,bw,bh,6.5f,FACE);
            if(adjusting)outline(bx+1,by+1,bw-2,bh-2,6,accent,2);
            float lsize=Math.min(14.8f,ch*.129f),vsize=Math.min(14.7f,ch*.127f);
            float oy=Math.min(ch*.378f,r*1.52f);
            mid(Song.LABEL[t][i],cx,cy-oy,lsize,INK,BOLD,bw-3);
            dial(cx,cy+r*.075f,r,v);
            mid(value(t,i,raw),cx,cy+oy,vsize,TINT[t],HEAVY,bw-4);
            hit(POT,i,cx-cw*.423f,cy-r*1.04f,cw*.846f,r*2.15f);
        }
    }
    private void dial(float x,float y,float r,float value){
        float start=135,sweep=270,angle=start+sweep*value;
        for(int j=0;j<=20;j++){
            double a=Math.toRadians(start+sweep*j/20);
            float dx=(float)Math.cos(a),dy=(float)Math.sin(a);
            float l=j%5==0?1.17f:1.10f;
            line(x+dx*r*1.04f,y+dy*r*1.04f,x+dx*r*l,y+dy*r*l,j%5==0?SUB:DIM,j%5==0?1.5f:.87f);
        }
        arc(x,y,r*.92f,start,sweep,EDGE,r*.128f);
        if(value>0)arc(x,y,r*.92f,start,sweep*value,accent,r*.128f);
        // Flat dial with a radial T. The crossbar gives the same datum as a Liuku cap.
        circle(x,y,r*.747f,CAP);
        c.save();c.translate(x,y);c.rotate(angle+90);
        line(0,-r*.643f,0,-r*.118f,FACE,r*.136f);
        line(-r*.15f,-r*.612f,r*.15f,-r*.612f,FACE,r*.111f);
        c.restore();
    }

    private void performance(float x,float y,float w,float h){
        if(t==3){pads(x,y,w,h);return;}
        float bar=Math.min(wide?48:45,h*.278f),cy=y+bar/2;
        float keyH=h-bar-4;
        String name=noteName(e.selected[t]);
        if(page==1){
            left("Vald ton",x+2,cy,13,SUB,MED,65);left(name,x+68,cy,16,TINT[t],BOLD,55);
        }else{
            for(int i=0;i<7;i++)box(x+1+i*3.35f,cy-6,2.4f,12,1,INK);
            for(int i=0;i<6;i++)if(i!=2)box(x+3.1f+i*3.35f,cy-6,1.9f,7,.6f,BG);
            left(name,x+35,cy,15,TINT[t],HEAVY,44);
            if(t==1)left("−2 okt",x+81,cy,12,SUB,MED,64);
        }
        right("Oktav",x+w-130,cy,13,SUB,MED,55);
        for(int i=0;i<2;i++){
            float xx=x+w-100+i*81;
            float bh=Math.min(33,bar-3);
            box(xx-19,cy-bh/2,38,bh,6,FACE);
            outline(xx-19,cy-bh/2,38,bh,6,EDGE,1);
            sign(xx,cy,i==1,INK);
            hit(OCT,i==0?-1:1,xx-22,y,44,bar);
        }
        mid(""+e.oct[t],x+w-59,cy,16,INK,BOLD,34);
        y+=bar+4;
        int n=wide&&w>406?10:8,base=(e.oct[t]+1)*12;
        float u=w/n;
        for(int i=0;i<n;i++){
            int note=base+12*(i/7)+WHITE_N[i%7];
            float xx=x+u*i;boolean on=e.down[t][note]>0||e.lit[t][note]>e.clock;
            box(xx+.8f,y,u-1.6f,keyH,4,on?accent:KEYFILL);
            if(mode==1)outline(xx+.8f,y,u-1.6f,keyH,4,KEYINK,1.25f);
            String nm=WHITE[i%7]+(i%7==0?""+(e.oct[t]+i/7):"");
            mid(nm,xx+u/2,y+keyH-15,13,KEYINK,BOLD,u-5);
            if(page==1&&e.selected[t]==note)box(xx+u*.21f,y+keyH-7,u*.58f,3,1.5f,KEYINK);

            hit(KEY,note,xx,y,u,keyH);
        }
        for(int i=0;i<n-1;i++)if(BLACK_N[i%7]>=0){
            int note=base+12*(i/7)+BLACK_N[i%7];
            boolean on=e.down[t][note]>0||e.lit[t][note]>e.clock;
            float xx=x+(i+1)*u,bw=u*.6f,bh=keyH*.604f;
            box(xx-bw/2,y,bw,bh,3.6f,KEYINK);
            if(on)box(xx-bw/2+2,y,bw-4,bh-3,2,accent);
            if(page==1&&e.selected[t]==note)circle(xx,y+bh-11,2.5f,on?KEYINK:accent);

            hit(KEY,note,xx-bw/2,y,bw,bh);
        }
    }
    private void pads(float x,float y,float w,float h){
        float gap=Math.min(8,h/29),ph=(h-gap*3)/4,pw=(w-3*gap)/4;
        for(int i=0;i<16;i++){
            int note=i+36;
            float xx=x+(i%4)*(pw+gap),yy=y+(3-i/4)*(ph+gap);
            boolean on=e.lit[3][note]>e.clock,sel=note==e.selected[3];
            box(xx,yy,pw,ph,6,on?accent:FACE);
            if(sel&&!on)box(xx,yy,pw,ph,6,alpha(accent,35));
            if(!on&&!sel)outline(xx+.5f,yy+.5f,pw-1,ph-1,6,EDGE,1);
            if(sel)outline(xx+.5f,yy+.5f,pw-1,ph-1,6,accent,1.75f);
            if(ph>39){
                left(""+(i+36),xx+8,yy+11,10.5f,on?ON:SUB,BOLD,pw-15);
                box(xx+pw-18,yy+9,10,3,1.5f,on?ON:alpha(accent,sel?255:132));
            }
            mid(Song.PAD[i],xx+pw/2,yy+ph*(ph>39?.64f:.50f),Math.min(14.5f,ph*.4f),on?ON:INK,BOLD,pw-6);
            hit(PAD,note,xx,yy,pw,ph);
        }
    }

    private void sequencer(){
        float x=16,y=top,h=bottom-top,w=wide?W*.515f-22:W-32;
        float perf=wide?0:h*(t==3?.4f:.296f);
        float g=h-perf;
        float bar=Math.min(48,g*.147f),info=Math.min(38,g*.113f);
        left("Sequencer",x,y+bar/2,Math.min(23,bar*.64f),INK,BOLD,w*.38f);
        button("Pattern "+pat(e.song.pat(t)),TRACKPAT,0,x+w*.41f,y,w*.305f,bar-1,true,accent);
        button("Rensa",CLEAR,0,x+w*.741f,y,w*.259f,bar-1,false,RED);
        y+=bar+g*.023f;
        String nm=t==3?Song.PAD[e.selected[3]-36]:noteName(e.selected[t]);
        left(t(nm)+"    ·    1/16",x,y+info/2,Math.min(info*.48f,14),TINT[t],BOLD,w*.48f);
        if(t!=3){
            right("Längd",x+w-123,y+info/2,13,SUB,MED,57);
            button(gate+t(" steg  ›"),LENGTH,0,x+w-112,y,112,info,false,accent);
        }
        y+=info+g*.026f;
        float label=wide?0:Math.min(40,g*.11f),gap=Math.min(8,g*.024f);
        float cw=(w-gap*3)/4,ch=(top+g-label-y-gap*3)/4;
        for(int i=0;i<16;i++){
            int[] row=e.song.step(t,i);
            float xx=x+(i%4)*(cw+gap),yy=y+(i/4)*(ch+gap);
            boolean selected=row[e.selected[t]]>0,now=e.running&&e.step==i;
            int first=-1,num=0;
            for(int j=0;j<128;j++)if(row[j]!=0){if(first<0)first=j;num++;}
            boolean filled=num>0;
            int color=selected?accent:FACE;
            int text=selected?ON:filled?TINT[t]:SUB;
            box(xx,yy,cw,ch,6,color);
            if(!selected){if(filled)box(xx,yy,cw,ch,6,alpha(accent,34));outline(xx+.5f,yy+.5f,cw-1,ch-1,6,filled?accent:EDGE,1);}
            if(now)outline(xx+1,yy+1,cw-2,ch-2,6,PLAYHEAD,2.4f);
            float iy=yy+(filled?ch*.275f:ch*.50f);
            if(filled&&ch>43)left(two(i+1),xx+8,iy,11.8f,text,MONO,30);
            else if(!filled)mid(two(i+1),xx+cw/2,iy,Math.min(15,ch*.4f),i%4==0?INK:SUB,MONO,cw-8);
            if(filled){
                int n=selected?e.selected[t]:first;
                String name=(t==3?t(Song.PAD[n-36]):noteName(n))+(num>1?" +"+(num-1):"");
                mid(name,xx+cw/2,yy+ch*(ch>43?.65f:.50f),Math.min(ch*.38f,15),text,BOLD,cw-8);
                if(ch>43&&t!=3)box(xx+cw-9-Math.min(32,(row[n]>>8)*5),iy-1,Math.min(32,(row[n]>>8)*5),2,1,text);
            }
            if(now)box(xx+7,yy+ch-6,cw-14,3,1.5f,selected?ON:PLAYHEAD);
            hit(STEP,i,xx,yy,cw,ch);
        }
        if(!wide)mid(t==3?"Välj trumma och tryck på steg. Håll för att rensa.":"Välj ton och tryck på steg. Håll för att rensa.",W/2,top+g-label/2,12.4f,SUB,MED,w);
        if(wide)performance(W*.515f+8,top,W*.485f-24,h);
        else performance(16,bottom-perf,w,perf);
    }
    private void scenes(){
        float h=bottom-top,side=wide?W*.405f:W-32;
        float area=wide?h:h*.351f;
        float bar=Math.min(49,area*.244f),y=top,x=16;
        Song s=e.song;
        left("Scener",x,y+bar/2,Math.min(24,bar*.66f),INK,BOLD,side*.4f);
        button(s.chain?"Kedja på":"Kedja av",CHAIN,0,x+side-108,y,108,bar,s.chain,accent);
        y+=bar+area*.077f;
        float gap=Math.min(9,area*.042f);
        float cw=(side-3*gap)/4;
        float ch=(top+area-y-gap-(wide?37:0))/2;
        for(int i=0;i<8;i++){
            float xx=x+(i%4)*(cw+gap),yy=y+(i/4)*(ch+gap);
            boolean on=s.scene==i,wait=e.pending==i;
            box(xx,yy,cw,ch,6,FACE);
            if(!on&&!wait)outline(xx+.5f,yy+.5f,cw-1,ch-1,6,EDGE,1);
            if(on||wait)outline(xx+.8f,yy+.8f,cw-1.6f,ch-1.6f,6,wait?PLAYHEAD:INK,2);
            mid(wait?"I kö":two(i+1),xx+cw/2,yy+ch*.385f,Math.min(21,ch*.4f),on?INK:SUB,HEAVY,cw-8);
            for(int j=0;j<4;j++){
                boolean active=!s.muted[i][j]&&s.count(j,s.scenes[i][j])>0;
                box(xx+cw*(.18f+j*.166f),yy+ch*.733f,cw*.125f,3.8f,1.9f,active?ACC[j]:EDGE);
            }
            hit(SCENE,i,xx,yy,cw,ch);
        }
        if(wide)mid("En takt per scen",x+side/2,bottom-13,13,SUB,MED,side);
        x=wide?W*.405f+37:16;y=wide?top:top+area+h*.049f;
        float w=W-16-x,rest=bottom-y;
        bar=Math.min(46,rest*.15f);
        left("Pattern  /  "+t("Scen ")+(s.scene+1),x,y+bar/2,Math.min(19,bar*.58f),INK,BOLD,w*.64f);
        button("Kopiera …",COPY,0,x+w-109,y,109,bar,false,accent);
        y+=bar+rest*.044f;
        float first=w*.272f;cw=(w-first)/4;
        gap=Math.min(9,rest*.027f);
        float help=wide?23:Math.min(55,rest*.16f);
        ch=(bottom-y-gap*3-help)/4;
        for(int j=0;j<4;j++){
            float yy=y+j*(ch+gap);boolean mute=s.muted[s.scene][j];
            circle(x+6,yy+ch/2,4.2f,mute?DIM:ACC[j]);
            left(Song.TRACK[j],x+17,yy+ch/2,14.4f,mute?DIM:INK,BOLD,first-22);
            if(mute)line(x+14,yy+ch/2,x+first-12,yy+ch/2,SUB,1.4f);
            hit(MUTE,j,x,yy,first,ch);
            for(int i=0;i<4;i++){
                float xx=x+first+i*cw+3,ww=cw-6;
                boolean selected=s.pat(j)==i;
                int col=selected&&!mute?ACC[j]:selected?DIM:FACE;
                box(xx,yy,ww,ch,6,col);
                if(!selected)outline(xx+.5f,yy+.5f,ww-1,ch-1,6,EDGE,1);
                mid(pat(i),xx+ww/2,yy+ch*.435f,Math.min(18,ch*.46f),selected?ON:INK,HEAVY,ww-8);
                int filled=s.count(j,i);
                float bw=ww*.56f;
                box(xx+ww*.22f,yy+ch*.77f,bw,2.6f,1.3f,selected?alpha(ON,49):EDGE);
                if(filled>0)box(xx+ww*.22f,yy+ch*.77f,bw*filled/16,2.6f,1.3f,selected?ON:ACC[j]);
                hit(PAT,j*4+i,xx-2,yy,ww+4,ch);
            }
        }
        mid("Tryck på spårnamnet för att tysta spåret.",x+w/2,bottom-help*.42f,12.5f,SUB,MED,w);
    }
    private void copyPattern(){
        host.dialog("Kopiera pattern från").setItems(t(Song.TRACK),(d,j)->{
            Song s=e.song;int src=s.pat(j);
            String[] options={"A","B","C","D"};
            host.dialog(t(Song.TRACK[j])+"   "+pat(src)+"   →").setItems(options,(a,to)->{
                if(to==src)return;
                Runnable copy=()->{
                    synchronized(e){s.copy(j,src,to);s.scenes[s.scene][j]=to;e.revision++;}
                    invalidate();host.toast(t("Kopierat till ")+pat(to));
                };
                if(s.count(j,to)>0)host.confirm(t("Skriv över ")+pat(to)+"?","Det ersätter alla steg i valt pattern.","Ersätt",copy);
                else copy.run();
            }).show();
        }).show();
    }
    private void dispatch(int type,int arg,boolean hold){
        Song s=e.song;final int track=e.track,pa=s.pat(track);
        switch(type){
            case MENU:host.menu();break;
            case THEME:host.appearance();break;
            case CLICK:host.metronome();break;
            case SOUND:host.resumeAudio();break;
            case TEMPO:host.adjust(track,-1);break;
            case REC:if(host.resumeAudio())e.toggleRecord();break;
            case PLAY:if(e.running)e.stop();else if(host.resumeAudio())e.start();break;
            case TAB:e.choose(arg);break;
            case NAV:navigate(arg);break;
            case PRESET:host.pickPreset(track);break;
            case PREV:case NEXT:
                int count=Song.PATCH[track].length;
                e.preset(track,(s.patch[track]+(type==PREV?-1:1)+count)%count);break;
            case LOAD:host.loadWav();break;
            case POT:host.adjust(track,arg);break;
            case OCT:e.oct[track]=Math.max(0,Math.min(7,e.oct[track]+arg));break;
            case STEP:
                if(hold){synchronized(e){Arrays.fill(s.events[track][pa][arg],0);e.revision++;}performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);}
                else e.toggle(track,arg,e.selected[track],track==3?1:gate);
                break;
            case LENGTH:
                host.dialog("Tonlängd i sextondelar").setItems(t(new String[]{"1 steg","2 steg","3 steg","4 steg","6 steg","8 steg","12 steg","16 steg"}),
                    (d,i)->{gate=new int[]{1,2,3,4,6,8,12,16}[i];invalidate();}).show();break;
            case CLEAR:
                host.confirm(t("Rensa")+" "+t(Song.TRACK[track])+" "+pat(pa)+"?","Detta pattern rensas i alla scener som använder det.","Rensa",()->{
                    synchronized(e){s.clear(track,pa);e.revision++;}
                });break;
            case SCENE:e.scene(arg);break;
            case MUTE:synchronized(e){s.muted[s.scene][arg]=!s.muted[s.scene][arg];e.revision++;}break;
            case PAT:synchronized(e){s.scenes[s.scene][arg/4]=arg%4;e.revision++;}break;
            case CHAIN:s.chain=!s.chain;e.revision++;break;
            case COPY:copyPattern();break;
            case TRACKPAT:
                host.dialog(t(Song.TRACK[track])+"   ·   "+t("Scen ")+(s.scene+1)).setItems(new String[]{"Pattern A","Pattern B","Pattern C","Pattern D"},
                    (d,i)->{synchronized(e){s.scenes[s.scene][track]=i;e.revision++;}invalidate();}).show();break;
        }
        invalidate();
    }
    private void clearPointers(){Arrays.fill(fingers,null);e.releaseTouches();}
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public boolean onTouchEvent(MotionEvent event){
        int action=event.getActionMasked(),idx=event.getActionIndex();
        if(action==MotionEvent.ACTION_CANCEL){clearPointers();invalidate();return true;}
        if(action==MotionEvent.ACTION_MOVE){
            for(int j=0;j<event.getPointerCount();j++){
                int id=event.getPointerId(j);Finger f=fingers[id];if(f==null)continue;
                float x=(event.getX(j)-getPaddingLeft())/scale,y=(event.getY(j)-getPaddingTop())/scale;
                if(f.type==KEY||f.type==PAD){
                    Hit next=find(x,y);int key=next!=null&&next.type==f.type?next.value:-1;
                    if(key!=f.value&&e.track==f.track){
                        e.off(Engine.TOUCH+id);
                        if(key>=0)e.note(f.track,key,103,Engine.TOUCH+id);
                        f.value=key;invalidate();until=SystemClock.uptimeMillis()+160;
                    }
                }else if(f.type==POT||f.type==TEMPO){
                    float dy=f.y-y,dx=x-f.x;
                    if(!f.adjusting&&!f.sideways&&Math.max(Math.abs(dx),Math.abs(dy))>7){
                        if(Math.abs(dx)>Math.abs(dy)*1.1)f.sideways=true;else f.adjusting=true;
                    }
                    if(f.adjusting){
                        int val=f.origin+Math.round(dy*.84f);
                        if(f.type==POT)e.set(f.track,f.value,val);
                        else {e.song.bpm=Math.max(40,Math.min(240,val));e.revision++;}
                        invalidate();
                    }
                }
            }
            return true;
        }
        int id=event.getPointerId(idx);
        float x=(event.getX(idx)-getPaddingLeft())/scale,y=(event.getY(idx)-getPaddingTop())/scale;
        if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_POINTER_DOWN){
            Finger f=new Finger();fingers[id]=f;
            f.x=x;f.y=y;f.at=event.getEventTime();f.track=e.track;
            Hit a=find(x,y);if(a!=null){f.type=a.type;f.value=a.value;}
            if(f.type==POT)f.origin=e.song.pot[f.track][f.value];
            if(f.type==TEMPO)f.origin=e.song.bpm;
            if(f.type==KEY||f.type==PAD){
                e.note(f.track,f.value,106,Engine.TOUCH+id);until=SystemClock.uptimeMillis()+160;invalidate();
            }
            return true;
        }
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP){
            Finger f=fingers[id];fingers[id]=null;if(f==null)return true;
            if(f.type==KEY||f.type==PAD){e.off(Engine.TOUCH+id);until=SystemClock.uptimeMillis()+170;invalidate();return true;}
            if(f.adjusting){invalidate();return true;}
            float dx=x-f.x,dy=y-f.y;
            if(Math.abs(dx)>39&&Math.abs(dx)>Math.abs(dy)*1.12f){
                e.choose((e.track+(dx<0?1:3))%4);clearPointers();invalidate();return true;
            }
            if(Math.abs(dy)>36&&Math.abs(dy)>Math.abs(dx)*1.12f){navigate(page+(dy<0?1:-1));return true;}
            if(Math.abs(dx)<15&&Math.abs(dy)<15&&f.type!=0){
                dispatch(f.type,f.value,event.getEventTime()-f.at>500);
            }
            return true;
        }
        return true;
    }
}

