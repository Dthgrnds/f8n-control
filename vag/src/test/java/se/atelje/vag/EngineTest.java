package se.atelje.vag;

import java.io.*;
import java.util.*;

public final class EngineTest {
    static int checks;
    static void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    static double energy(Engine e,int n){
        short[] v=new short[384];double energy=0;
        while(n>0){int k=Math.min(192,n);e.render(v,k);for(int i=0;i<k*2;i++)energy+=(double)v[i]*v[i];n-=k;}
        return energy;
    }
    static void feed(MidiStream m,int... b) {
        byte[] bytes=new byte[b.length+1];
        for(int i=0;i<b.length;i++)bytes[i+1]=(byte)b[i];
        m.receive(bytes,1,b.length);
    }
    public static void main(String[] args)throws Exception{
        int sr=48000;
        Engine e=new Engine(new Song(false),sr);
        MidiStream m=new MidiStream(e);
        expect(energy(e,400)==0,"silent start");
        feed(m,0x90,60);feed(m,100,64,0xF8,105,67,95);
        expect(e.down[0][60]==1&&e.down[0][64]==1&&e.down[0][67]==1,"running status, split, clock");
        expect(energy(e,4000)>1e8,"lead audio");
        e.choose(1);feed(m,0x80,60,0,64,0,67,0);
        expect(e.down[0][60]==0&&e.down[0][64]==0&&e.down[0][67]==0,"release across page");
        e.panic();
        for(int i=0;i<4;i++){
            e.choose(i);feed(m,0x99,36+i,110);
            expect(e.selected[3]==36+i&&energy(e,3200)>1e8,"drums from track "+i);
            e.panic();
        }
        feed(m,0x90,58,87);
        expect(e.down[2][58]==1 && e.track==3,"last melody from drums");
        feed(m,58,0);expect(e.down[2][58]==0,"zero velocity");
        e.panic();e.choose(1);
        feed(m,0xb0,21,0,25,11,26,44,0x90,69,105,0xb0,64,127,0x80,69,64);
        expect(e.song.pot[1][0]==0&&e.song.pot[1][4]==11&&e.song.pot[1][5]==44,"pot mapping");
        expect(energy(e,sr*2)>1e9,"pedal audio");expect(energy(e,1000)>1e7,"pedal held");
        feed(m,0xb0,64,0);energy(e,sr);expect(energy(e,1000)==0,"pedal up");
        e.learn=3;feed(m,0xb0,77,32,77,97);expect(e.song.pot[1][3]==97&&e.cc[3]==77,"learn CC");
        e.learn=8;feed(m,0x99,80,127,80,115);expect(e.padNotes[0]==80&&e.selected[3]==36,"learn pad");
        feed(m,0xb0,123,0);expect(energy(e,192)==0,"all notes off");
        e.resetMap();e.choose(0);e.song.bpm=120;e.toggleRecord();
        feed(m,0x90,72,108,76,92,0x99,36,95);
        energy(e,12000);feed(m,0x80,72,0,76,0);e.toggleRecord();
        expect(e.song.step(0,0)[72]==(512+108)&&e.song.step(0,0)[76]==(512+92),"recorded chord length");
        expect(e.song.step(3,0)[36]==351,"record drums with keys");
        e.scene(1);expect(e.pending==1&&e.song.scene==0,"queued switch");
        energy(e,84000);expect(e.song.scene==0&&e.step==15,"end of bar");
        energy(e,1);expect(e.song.scene==1&&e.step==0,"scene switched on time");
        e.song.chain=true;energy(e,96000);expect(e.song.scene==2,"chain");
        e.stop();e.scene(0);e.song.copy(0,0,2);e.song.clear(0,0);
        expect(e.song.count(0,0)==0&&e.song.count(0,2)==1,"pattern copy clear");
        e.song.setPot(2,0,127);e.song.setPot(2,1,1);
        expect(e.song.pot[2][0]<e.song.pot[2][1],"crop bounds");
        Song d=new Song(true);ByteArrayOutputStream data=new ByteArrayOutputStream();
        Wave.export(d.snapshot(),data,false);
        expect(data.size()==44+4*Math.round(48000*240./112),"wav size");
        Wave w=Wave.read(new ByteArrayInputStream(data.toByteArray()),"demo");
        expect(w.rate==sr&&w.data.length==(data.size()-44)/4,"wav import");
        if(args.length>0){
            try(FileOutputStream dst=new FileOutputStream(args[0])){data.writeTo(dst);}
        }
        ByteArrayOutputStream sequence=new ByteArrayOutputStream();
        Wave.export(d.snapshot(),sequence,true);
        Wave full=Wave.read(new ByteArrayInputStream(sequence.toByteArray()),"arrangement");
        expect(full.data.length==Math.round(sr*240.*8/d.bpm),"8 scenes");
        for(int i=0;i<8;i++){
            float peak=0;
            for(int j=full.data.length*i/8;j<full.data.length*(i+1)/8;j++)peak=Math.max(peak,Math.abs(full.data[j]));
            expect(peak>.15f&&peak<.98f,"scene "+(i+1)+" peak "+peak);
        }
        if(args.length>1){
            try(FileOutputStream dst=new FileOutputStream(args[1])){sequence.writeTo(dst);}
        }
        d.sample=w;d.bpm=143;d.scenes[7][0]=3;d.muted[3][2]=true;
        data.reset();d.write(data);
        Song restored=Song.read(new ByteArrayInputStream(data.toByteArray()));
        expect(Arrays.deepEquals(d.events,restored.events)&&Arrays.deepEquals(d.scenes,restored.scenes)&&
            restored.sample.name.equals("demo")&&Arrays.equals(restored.sample.data,w.data)&&restored.bpm==143&&restored.muted[3][2],"project round trip");
        e.change(restored);
        for(int j=0;j<4;j++)for(int k=0;k<Song.PATCH[j].length;k++){
            e.panic();e.preset(j,k);e.note(j,j==3?36:64,116,Engine.TOUCH);
            expect(energy(e,12000)>1e7,"preset "+j+" / "+k);
        }
        for(int j=36;j<52;j++){
            e.panic();e.note(3,j,127,Engine.TOUCH);expect(energy(e,12000)>2e6,"pad "+j);
        }
        // Verify pitch using steady-state zero crossings from MIDI A4.
        e.change(new Song(false));e.preset(0,1);e.set(0,6,127);e.note(0,69,110,Engine.TOUCH);
        energy(e,4800);short[] out=new short[2*sr];e.render(out,sr);
        int n=0;for(int i=2;i<out.length;i+=2)if(out[i-2]<=0&&out[i]>0)n++;
        expect(Math.abs(n-440)<=1,"A4 frequency "+n);
        for(int j=0;j<40;j++)e.note(0,j+43,80,j+43);
        long now=System.nanoTime();double stress=energy(e,4*sr);
        System.out.printf(Locale.ROOT,"32 voices, 4s: %.3f s of host time%n",(System.nanoTime()-now)/1e9);
        expect(stress>1e10,"polyphony");
        e.stop();expect(energy(e,500)==0,"panic after voice stealing");
        System.out.println("OK  "+checks+" checks");
    }
}
