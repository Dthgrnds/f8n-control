package se.atelje.vag;

import java.io.*;
import java.util.Arrays;

/** The project has four voices, four patterns per voice and eight scene combinations.
 * Event words carry velocity in the low byte and note length in sixteenths above it. */
final class Song {
    static final String[] TRACK={"Lead","Bass","Sampler","Trummor"};
    static final String[] WAVE={"Sinus","Triangel","Sågtand","Puls","Fyrkant","Dubbel"};
    static final String[][] LABEL={
        {"Vågform","Cutoff","Resonans","Volym","Attack","Decay","Sustain","Release"},
        {"Vågform","Cutoff","Resonans","Volym","Attack","Decay","Sustain","Release"},
        {"Start","Slut","Cutoff","Volym","Attack","Decay","Sustain","Release"},
        {"Pitch","Decay","Ton","Volym","Kick","Virvel","Hi-hat","Övrigt"}
    };
    static final String[] PAD={"Kick","Rim","Virvel","Klapp","Virvel 2","Tom L","HH stängd","Tom M",
        "Pedal","Tom H","HH öppen","Conga","Crash","Shaker","Clave","Ride"};
    static final String[][] PATCH={{"Norrsken","Glas","Neon","Svall","Midnatt","Puls"},
        {"Djup","Syra","Gummi","Sub","Sot","Dubbelbas"},
        {"Klockspel","Sträng","Malm"},{"Studio","Källare","Klubb","Lo-fi"}};
    static final int[][][] PRE={
        {{127,95,32,89,10,42,74,40},{0,119,10,103,4,52,22,55},{51,91,55,80,3,28,67,26},
         {127,78,43,86,56,60,90,66},{25,72,20,104,26,57,51,68},{76,103,37,76,2,30,31,20}},
        {{25,61,24,107,4,44,79,20},{51,53,102,97,5,50,53,20},{102,53,77,82,1,29,39,19},
         {0,53,20,116,7,40,103,21},{76,69,32,84,8,39,79,10},{127,55,31,97,3,47,63,29}},
        {{0,127,116,90,0,45,103,42},{0,127,115,91,0,71,77,22},{0,127,89,102,0,80,87,56}},
        {{64,87,107,94,105,92,79,94},{52,110,76,104,111,101,95,102},
         {72,67,127,97,121,91,89,101},{42,52,57,110,107,97,110,110}}
    };
    final int[][] pot=new int[4][8], scenes=new int[8][4];
    final boolean[][] muted=new boolean[8][4];
    final int[][][][] events=new int[4][4][16][128];
    final int[] patch=new int[4];
    volatile int bpm=112, scene;
    volatile boolean chain;
    volatile Wave sample;
    Song(boolean demo) {
        for(int t=0;t<4;t++) preset(t,0);
        for(int i=1;i<8;i++) Arrays.fill(scenes[i], Math.min(3,i));
        if(demo) demo();
    }
    void preset(int t,int p) {
        patch[t]=p;
        System.arraycopy(PRE[t][p],0,pot[t],0,8);
        if(t==2) sample=Wave.builtin(p);
    }
    void setPot(int t,int k,int value) {
        value=Math.max(0,Math.min(127,value));
        if(t==2 && k==0) value=Math.min(value,pot[2][1]-1);
        if(t==2 && k==1) value=Math.max(value,pot[2][0]+1);
        pot[t][k]=value;
    }
    int pat(int t){return scenes[scene][t];}
    int[] step(int t,int i){return events[t][pat(t)][i];}
    int count(int t,int p) {
        int n=0;
        for(int[] step:events[t][p]) for(int v:step) if(v!=0){n++;break;}
        return n;
    }
    void copy(int t,int from,int to){
        for(int i=0;i<16;i++)System.arraycopy(events[t][from][i],0,events[t][to][i],0,128);
    }
    void clear(int t,int p){for(int[] step:events[t][p])Arrays.fill(step,0);}
    private void hit(int t,int i,int n,int v,int gate){events[t][0][i][n]=v+(gate<<8);}
    private void demo(){
        int[] lead={69,0,72,0,76,0,0,79,0,76,0,72,0,0,67,0};
        int[] bass={57,0,0,57,0,0,64,0,53,0,0,0,55,0,55,0};
        for(int i=0;i<16;i++){
            if(lead[i]!=0) hit(0,i,lead[i],i%4==0?92:71,i==4?3:2);
            if(bass[i]!=0) hit(1,i,bass[i],103,i%4==0?3:1);
            if(i%4==0)hit(3,i,36,110,1);
            if(i%8==4)hit(3,i,39,104,1);
            if(i%2==0)hit(3,i,42,i%4==0?49:82,1);
            if(i==15)hit(3,i,49,60,1);
        }
        hit(2,2,81,56,2);hit(2,10,79,62,2);hit(2,13,76,63,2);
        // Two variations, a short breakdown, then a return to the opening theme.
        // Pattern D stays empty for recording. A new project has no demo data.
        int[][] parts={
            {72,0,71,0,67,0,0,64,0,67,0,69,0,0,0,0},
            {76,0,0,0,74,0,72,0,71,0,0,67,0,69,0,0},
            {60,0,0,60,0,0,67,0,55,0,0,55,0,0,59,0},
            {53,0,0,0,60,0,53,0,55,0,0,55,0,0,67,0},
            {0,0,79,0,0,76,0,0,0,0,83,0,0,79,0,0},
            {0,0,81,0,0,84,0,0,0,0,79,0,0,83,79,0}
        };
        for(int t=0;t<3;t++)for(int p=1;p<=2;p++)for(int i=0;i<16;i++){
            int n=parts[t*2+p-1][i];
            if(n!=0)events[t][p][i][n]=(t==1?100:t==2?63:i%4==0?90:73)+
                ((i%4==0&&t==1?3:t==0&&p==2&&i==0?4:2)<<8);
        }
        copy(3,0,1);copy(3,0,2);
        events[3][1][14][42]=0;events[3][1][14][46]=326;
        events[3][1][7][36]=334;events[3][1][15][38]=319;
        events[3][2][4][36]=0;events[3][2][12][36]=0;events[3][2][6][36]=347;
        events[3][2][12][38]=341;events[3][2][13][43]=316;events[3][2][14][41]=332;
        int[][] order={{0,0,0,0},{1,1,1,1},{2,2,2,0},{0,0,0,1},
            {0,1,1,2},{2,2,2,1},{0,0,0,0},{2,2,2,2}};
        for(int i=0;i<8;i++)System.arraycopy(order[i],0,scenes[i],0,4);
        muted[4][0]=muted[4][2]=true;
        muted[5][0]=true;
    }

    /** Snapshot the small mutable arrays before doing I/O. Wave data is immutable. */
    Song snapshot(){
        Song c=new Song(false);
        c.bpm=bpm;c.scene=scene;c.chain=chain;c.sample=sample;
        for(int i=0;i<8;i++)for(int t=0;t<4;t++){c.scenes[i][t]=scenes[i][t];c.muted[i][t]=muted[i][t];}
        for(int t=0;t<4;t++){
            c.patch[t]=patch[t];c.pot[t]=pot[t].clone();
            for(int p=0;p<4;p++)for(int i=0;i<16;i++) System.arraycopy(events[t][p][i],0,c.events[t][p][i],0,128);
        }
        return c;
    }
    void write(OutputStream dest) throws IOException {
        DataOutputStream d=new DataOutputStream(new BufferedOutputStream(dest));
        d.writeInt(0x56414731);d.writeShort(bpm);d.writeByte(scene);d.writeBoolean(chain);
        for(int s=0;s<8;s++)for(int t=0;t<4;t++) {d.writeByte(scenes[s][t]);d.writeBoolean(muted[s][t]);}
        for(int t=0;t<4;t++) {
            d.writeByte(patch[t]);for(int n:pot[t]) d.writeByte(n);
            for(int[][] p:events[t])for(int[] e:p)for(int n:e)d.writeShort(n);
        }
        d.writeBoolean(sample.external);
        if(sample.external){
            d.writeUTF(sample.name);d.writeInt(sample.rate);d.writeInt(sample.data.length);
            for(float v:sample.data)d.writeFloat(v);
        }
        d.flush();
    }
    static int range(int i,int low,int high)throws IOException{
        if(i<low||i>high)throw new IOException("Ogiltigt projekt");return i;
    }
    static Song read(InputStream source)throws IOException{
        DataInputStream d=new DataInputStream(new BufferedInputStream(source));
        if(d.readInt()!=0x56414731)throw new IOException("Välj ett Våg-projekt (.vag)");
        Song c=new Song(false);c.bpm=range(d.readUnsignedShort(),40,240);c.scene=range(d.read(),0,7);c.chain=d.readBoolean();
        for(int s=0;s<8;s++)for(int t=0;t<4;t++){c.scenes[s][t]=range(d.read(),0,3);c.muted[s][t]=d.readBoolean();}
        for(int t=0;t<4;t++) {
            c.patch[t]=range(d.read(),0,PATCH[t].length-1);
            for(int k=0;k<8;k++) c.pot[t][k]=range(d.read(),0,127);
            for(int[][] p:c.events[t])for(int[] e:p)for(int n=0;n<128;n++){
                int v=d.readUnsignedShort();
                if(v!=0){range(v>>8,1,16);range(v&255,1,127);if(t==3)range(n,36,51);}
                e[n]=v;
            }
        }
        if(c.pot[2][1]<=c.pot[2][0])throw new IOException("Ogiltigt sampleintervall");
        if(d.readBoolean()) {
            String name=d.readUTF();int rate=range(d.readInt(),8000,192000);
            float[] data=new float[range(d.readInt(),8,rate*30)];
            for(int i=0;i<data.length;i++){data[i]=d.readFloat();if(!(Math.abs(data[i])<=1)) throw new IOException("Ogiltigt sample");}
            c.sample=new Wave(name,rate,data,true);
        } else c.sample=Wave.builtin(c.patch[2]);
        return c;
    }
}
