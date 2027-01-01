package se.atelje.vag;

import java.util.Arrays;

/** The sample clock drives sequencing, quantisation, gates and scene changes.
 * Audio, touchscreen and USB input share this engine. render() allocates no objects. */
final class Engine {
    static final int SEQ=-1, PREVIEW=-2, TOUCH=2048;
    static final int[] DEFAULT_CC={21,22,23,24,25,26,27,28};
    private static final float[] SINE=new float[4096];
    private static final double[] FREQ=new double[128];
    static {
        for(int i=0;i<4096;i++) SINE[i]=(float)Math.sin(i*Math.PI/2048);
        for(int i=0;i<128;i++) FREQ[i]=440*Math.pow(2,(i-69)/12.);
    }
    private static final class Voice {
        boolean on, held;
        int track,key,source,pad,recStep,recPat,stage;
        long age,started,gate;
        double phase,phase2,pos,ratio,stop;
        float[] data;
        float velocity,env,tail;
    }
    private static final class Part {
        int wave;
        float level,atk,dec,sus,rel,g,a,k,bp,lp;
        double pitch,fade;
        void update(int t,int[] p,int sr,double mod,double bend,boolean fresh) {
            double cutoff=hz(p[t==2?2:t==3?2:1]);
            if(t<2)cutoff*=1+mod*2;
            if(t==1)cutoff*=.72;
            float target=(float)Math.tan(Math.PI*Math.min(.418,cutoff/sr));
            g+= (target-g)*(fresh?1f:.3f);
            k=t<2?1.87f-p[2]*.0134f:1.45f;
            a=1/(1+g*(g+k));
            float gain=p[3]/127f;
            level+=(gain-level)*(fresh?1f:.3f);
            if(t==3){
                pitch=Kit.RATE/(double)sr*Math.pow(2,(p[0]-64)/64.);
                fade=Math.exp(-((127-p[1])*(127-p[1])*.003)/sr);
            }else{
                wave=waveIndex(p[0]);atk=1f/(sr*attack(p[4]));dec=1f/(sr*decay(p[5]));
                sus=p[6]/127f;rel=1f/(sr*release(p[7]));pitch=bend;
            }
        }
        float filter(float x){
            float v=(bp+g*(x-lp))*a;
            float y=lp+g*v;
            bp=2*v-bp;lp=2*y-lp;
            if(Math.abs(bp)<1e-18f)bp=0;
            if(Math.abs(lp)<1e-18f)lp=0;
            return y*level;
        }
    }
    final int rate;
    volatile Song song;
    private final Voice[] voices=new Voice[32];
    private final Part[] part={new Part(),new Part(),new Part(),new Part()};
    private final float[] mix=new float[4];
    private final boolean[] pedal=new boolean[16];
    final int[] cc=DEFAULT_CC.clone(), padNotes=new int[16];
    final int[] selected={69,57,60,36}, oct={4,3,4,0};
    final long[][] lit=new long[4][128];
    final int[][] down=new int[4][128];
    volatile int track,melody,step=-1,pending=-1,learn=-1;
    volatile boolean running,record;
    /** A click on each beat, higher on the first. Only heard: it is never recorded, saved or exported. */
    volatile boolean metronome;
    private static final float[] CLICK_HZ={1000,1600};
    private int clickAge=Integer.MAX_VALUE,clickHigh;
    volatile long clock,revision,midiCount;
    volatile int lastStatus,lastData,lastValue;
    private long serial;
    private double untilStep,period,bend=1,mod;
    private boolean fresh=true;

    Engine(Song song,int rate) {
        this.song=song;this.rate=rate;
        for(int i=0;i<voices.length;i++)voices[i]=new Voice();
        for(int i=0;i<16;i++)padNotes[i]=36+i;
        Kit.init();
        period=rate*15./song.bpm;
    }
    static int waveIndex(int x){return (x*5+63)/127;}
    static float attack(int x){return .002f+x*x*x*(2.5f/(127*127*127));}
    static float decay(int x){return .02f+x*x*(2.5f/(127*127));}
    static float release(int x){return .025f+x*x*(4f/(127*127));}
    static double hz(int x){return 60*Math.pow(290,x/127.);}
    synchronized void choose(int t){track=t;if(t<3)melody=t;}
    synchronized void change(Song s){stop();song=s;fresh=true;revision++;}
    synchronized void start(){
        if(running)return;
        untilStep=0;step=-1;serial=-1;pending=-1;running=true;
    }
    synchronized void stop(){
        record=running=false;step=pending=-1;panic();
    }
    synchronized void panic(){
        for(Voice v:voices){if(v.on)finish(v);v.on=false;}
        for(Part p:part)p.bp=p.lp=0;
        for(int t=0;t<4;t++){Arrays.fill(down[t],0);Arrays.fill(lit[t],0);}
        Arrays.fill(pedal,false);bend=1;mod=0;clickAge=Integer.MAX_VALUE;
    }
    synchronized void scene(int index){
        if(running)pending=pending==index?-1:index;
        else {song.scene=index;pending=-1;revision++;}
    }
    synchronized void toggleRecord(){
        if(!running)start();
        record=!record;
        if(!record)for(Voice v:voices)if(v.on)finish(v);
    }
    synchronized void set(int t,int i,int value){song.setPot(t,i,value);revision++;}
    synchronized void toggle(int t,int s,int key,int length) {
        int[] row=song.step(t,s);
        if(row[key]==0){row[key]=99+(length<<8);trigger(t,key,99,PREVIEW,Math.min(length,2));}
        else row[key]=0;
        revision++;
    }
    synchronized void preset(int t,int p){song.preset(t,p);revision++;}
    synchronized void loadSample(Wave w){
        song.sample=w;song.pot[2][0]=0;song.pot[2][1]=127;revision++;
    }
    synchronized void note(int t,int key,int vel,int source) {
        if(t<0||t>3||key<0||key>127||(t==3&&(key<36||key>51)))return;
        if(source>=0)off(source);
        selected[t]=key;
        trigger(t,key,vel,source,0);
    }
    synchronized void off(int src) {
        for(Voice v:voices)if(v.on&&v.source==src && v.held){
            v.held=false;
            if(v.track!=3){
                down[v.track][v.key]=Math.max(0,down[v.track][v.key]-1);
                if(src>=TOUCH||src<0||!pedal[src>>7])releaseVoice(v);
            }
        }
    }
    synchronized void releaseTouches(){
        for(Voice v:voices)if(v.on&&v.source>=TOUCH&&v.held)off(v.source);
    }
    private void finish(Voice v){
        if(v.recStep<0)return;
        int len=(int)Math.max(1,Math.min(16,Math.round((clock-v.started)/period)));
        int[] row=song.events[v.track][v.recPat][v.recStep];
        if(row[v.key]!=0)row[v.key]=(row[v.key]&127)+(len<<8);
        v.recStep=-1;revision++;
    }
    private void releaseVoice(Voice v){
        if(v.stage==3)return;
        finish(v);v.stage=3;v.tail=v.env*part[v.track].rel;
        if(v.tail<=0)v.on=false;
    }
    private void end(Voice v){
        if(v.held&&v.track!=3&&v.source>=0)down[v.track][v.key]=Math.max(0,down[v.track][v.key]-1);
        finish(v);v.on=false;
    }
    private void trigger(int t,int note,int vel,int source,int len) {
        Voice free=null,oldest=null;
        for(Voice u:voices){
            if(u.on&&t==3&&(note==42||note==44)&&u.track==3&&u.key==46)end(u);
            if(!u.on){if(free==null)free=u;}
            else if(oldest==null||u.started<oldest.started)oldest=u;
        }
        Voice v=free==null?oldest:free;
        if(v.on)end(v);
        v.track=t;v.source=source;v.key=note;v.velocity=vel/127f;
        v.age=0;v.started=clock;v.recStep=-1;v.phase=v.phase2=0;v.held=source>=0;
        v.gate=len==0?Long.MAX_VALUE:clock+(long)(period*len*.91);
        v.env=0;v.stage=0;v.tail=0;v.on=true;
        if(t<2)v.ratio=Math.min(.435,FREQ[note]*(t==1?.25:1)/rate);
        else if(t==2){
            Wave clip=song.sample;v.data=clip.data;
            v.pos=(v.data.length-2)*song.pot[2][0]/127.;
            v.stop=(v.data.length-1)*song.pot[2][1]/127.;
            v.ratio=clip.rate/(double)rate*FREQ[note]/FREQ[60];
        } else{
            v.pad=note-36;v.data=Kit.data[v.pad];v.pos=0;v.stop=v.data.length-1;v.env=1;
        }
        if(v.held&&t!=3)down[t][note]++;
        lit[t][note]=clock+(long)(rate*(t==3?.115:len>0?Math.min(len*.91*period/rate,.4):.08));
        if(source>=0&&record&&running){
            int next=step<0?0:(step+(untilStep<period*.5?1:0))&15;
            int dest=song.scene;
            if(next==0&&step==15)dest=pending>=0?pending:song.chain?(dest+1)%8:dest;
            int p=song.scenes[dest][t];
            song.events[t][p][next][note]=vel+256;
            if(t!=3){v.recStep=next;v.recPat=p;}
            revision++;
        }
    }
    private void advance(){
        serial++;step=(int)(serial&15);
        if(metronome&&(step&3)==0){clickAge=0;clickHigh=step==0?1:0;}
        if(step==0&&serial>0){
            if(pending>=0){song.scene=pending;pending=-1;revision++;}
            else if(song.chain){song.scene=(song.scene+1)%8;}
        }
        for(int t=0;t<4;t++)if(!song.muted[song.scene][t]){
            int[] row=song.step(t,step);
            for(int n=0;n<128;n++)if(row[n]!=0){
                boolean live=false;
                if(record)for(Voice v:voices)if(v.on&&v.source>=0&&v.track==t&&v.key==n&&clock-v.started<period*.55){live=true;break;}
                if(!live)trigger(t,n,row[n]&127,SEQ,row[n]>>8);
            }
        }
    }

    /** Channel 10 is reserved for drums. All other note channels follow the selected melodic track. */
    synchronized void midi(int status,int a,int b){
        int kind=status&240,ch=status&15,id=(ch<<7)|a;
        if(kind!=128&&kind!=144&&kind!=176&&kind!=224)return;
        lastStatus=status;lastData=a;lastValue=b;midiCount++;
        if(kind==128||(kind==144&&b==0)){if(ch!=9)off(id);return;}
        if(kind==144){
            if(ch!=9){note(melody,a,b,id);return;}
            if(learn>=8){map(padNotes,learn-8,a);learn=-1;revision++;return;}
            int pad=-1;
            for(int i=0;i<16;i++)if(padNotes[i]==a)pad=i;
            if(pad<0)pad=(a-36)&15;
            note(3,36+pad,b,id);return;
        }
        if(kind==224){if(ch!=9)bend=Math.pow(2,((b*128+a)-8192)/49152.);return;}
        if(a==120||a==123){panic();return;}
        if(a==64){
            pedal[ch]=b>=64;
            if(!pedal[ch])for(Voice v:voices)if(v.on&&v.track!=3&&!v.held&&v.source>=0&&(v.source>>7)==ch)releaseVoice(v);
            return;
        }
        if(a==1){mod=b/127.;return;}
        if(learn>=0&&learn<8){map(cc,learn,a);learn=-1;revision++;return;}
        for(int i=0;i<8;i++)if(a==cc[i]){set(track,i,b);return;}
    }
    private static void map(int[] a,int i,int value){
        for(int j=0;j<a.length;j++)if(j!=i&&a[j]==value)a[j]=a[i];
        a[i]=value;
    }
    synchronized void resetMap(){
        System.arraycopy(DEFAULT_CC,0,cc,0,8);for(int i=0;i<16;i++)padNotes[i]=36+i;
        learn=-1;revision++;
    }
    static double blep(double x,double dt){
        if(x<dt){x/=dt;return 2*x-x*x-1;}
        if(x>1-dt){x=(x-1)/dt;return x*x+2*x+1;}
        return 0;
    }
    private static double saw(double x,double d){return 2*x-1-blep(x,d);}
    static double osc(int w,double x,double y,double d) {
        switch(w) {
            case 0:return SINE[(int)(x*4096)&4095];
            case 1:return 1-4*Math.abs(.5-x);
            case 2:return saw(x,d);
            case 3:case 4:
                double pw=w==3?.24:.5,other=x-pw;
                if(other<0)other++;
                return ((x<pw?1:0)-pw)*1.62+.81*(blep(x,d)-blep(other,d));
            default:return .54*saw(x,d)+.46*saw(y,d*1.006);
        }
    }
    private float tick(Voice v) {
        int t=v.track;Part p=part[t];v.age++;
        if(t!=3){
            if(clock>=v.gate&&v.stage!=3)releaseVoice(v);
            if(v.stage==0){v.env+=p.atk;if(v.env>=1){v.env=1;v.stage=1;}}
            else if(v.stage==1){v.env-=p.dec*(1-p.sus);if(v.env<=p.sus+.000001f){v.env=p.sus;v.stage=2;}}
            else if(v.stage==2)v.env+=.02f*(p.sus-v.env);
            else {v.env-=v.tail;if(v.env<=0){end(v);return 0;}}
        }
        float val;
        if(t<2){
            double inc=v.ratio*p.pitch;
            val=(float)osc(p.wave,v.phase,v.phase2,inc);
            v.phase+=inc;v.phase2+=inc*1.006;
            if(v.phase>=1)v.phase--;if(v.phase2>=1)v.phase2--;
            if(t==1)val*=1.14f;
        }else{
            int i=(int)v.pos;
            if(v.pos>=v.stop||i+1>=v.data.length){end(v);return 0;}
            val=(float)(v.data[i]+(v.data[i+1]-v.data[i])*(v.pos-i));
            if(t==3){
                v.env*=p.fade;
                val*=song.pot[3][Kit.GROUP[v.pad]]*.0125f;
                v.pos+=p.pitch;
            }else{
                double inc=v.ratio*p.pitch;
                val*=Math.min(1,(v.stop-v.pos)/(inc*60));
                v.pos+=inc;
            }
        }
        return val*v.env*v.velocity;
    }
    private float click(){
        if(clickAge>=rate/20){clickAge=Integer.MAX_VALUE;return 0;}
        float t=clickAge++/(float)rate;
        return SINE[(int)(t*CLICK_HZ[clickHigh]*4096)&4095]*(float)Math.exp(-90*t)*Math.min(1,t*2000)*(clickHigh==1?.75f:.5f);
    }
    private static short limit(float a){
        return (short)(31500*a/(1+Math.abs(a)));
    }
    synchronized void render(short[] stereo,int n) {
        double newPeriod=rate*15./song.bpm;
        if(period!=newPeriod){untilStep*=newPeriod/period;period=newPeriod;}
        if(!running){
            boolean silent=true;
            for(Voice v:voices)if(v.on){silent=false;break;}
            if(silent){
                for(Part p:part)if(Math.abs(p.bp)+Math.abs(p.lp)>.00001f){silent=false;break;}
            }
            if(silent){
                Arrays.fill(stereo,0,n*2,(short)0);clock+=n;fresh=true;return;
            }
        }
        for(int i=0;i<4;i++)part[i].update(i,song.pot[i],rate,mod,bend,fresh);
        fresh=false;
        for(int j=0;j<n;j++,clock++){
            if(running&&untilStep<=0){advance();untilStep+=period;}
            if(running)untilStep--;
            mix[0]=mix[1]=mix[2]=mix[3]=0;
            for(Voice v:voices)if(v.on)mix[v.track]+=tick(v);
            float l=part[0].filter(mix[0])*.57f,b=part[1].filter(mix[1])*.70f;
            float s=part[2].filter(mix[2])*.85f,h=part[3].filter(mix[3])*1.15f;
            float k=click();
            stereo[2*j]=limit(b+h+l+s*.82f+k);
            stereo[2*j+1]=limit(b+h+l*.86f+s+k);
        }
    }
}
