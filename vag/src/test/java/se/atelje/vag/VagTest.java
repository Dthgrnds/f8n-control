package se.atelje.vag;

import static org.junit.Assert.*;
import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;

public class VagTest {
    /** The checks that came with Våg. */
    @Test public void engine()throws Exception{EngineTest.main(new String[0]);}

    private static double energy(short[] pcm,int from,int frames){double s=0;for(int i=from*2;i<(from+frames)*2;i++)s+=pcm[i]*(double)pcm[i];return Math.sqrt(s/frames/2);}
    private static int crossings(short[] pcm,int from,int frames){int n=0;for(int i=from+1;i<from+frames;i++)if(pcm[2*i]>=0!=pcm[2*i-2]>=0)n++;return n;}

    @Test public void clicksOnEachBeatAndHigherOnTheFirst(){
        Engine e=new Engine(new Song(false),48000);e.song.bpm=120;e.metronome=true;e.start();
        short[] bar=new short[96000*2];e.render(bar,96000);
        for(int beat=0;beat<4;beat++){
            assertTrue("beat "+beat,energy(bar,beat*24000,1000)>1000);
            assertEquals("silent after beat "+beat,0,energy(bar,beat*24000+6000,12000),1);
        }
        assertTrue(crossings(bar,10,900)>crossings(bar,24010,900)*1.4);
        e.metronome=false;short[] next=new short[96000*2];e.render(next,96000);
        assertEquals(0,energy(next,0,96000),0);
    }
    @Test public void stopSilencesTheClickAndAllNotes(){
        Engine e=new Engine(new Song(true),48000);e.metronome=true;e.start();
        short[] a=new short[2000];e.render(a,1000);assertTrue(energy(a,0,1000)>0);
        e.stop();e.render(a,1000);e.render(a,1000);assertEquals(0,energy(a,0,1000),1);
        assertFalse(e.running);assertFalse(e.record);
    }
    @Test public void clickIsNeverRecordedSavedOrExported()throws Exception{
        Song s=new Song(false);Engine e=new Engine(s,48000);
        ByteArrayOutputStream before=new ByteArrayOutputStream(),after=new ByteArrayOutputStream(),wav=new ByteArrayOutputStream();
        s.write(before);e.metronome=true;e.toggleRecord();e.render(new short[96000*4],96000*2);e.stop();
        s.write(after);assertArrayEquals(before.toByteArray(),after.toByteArray());
        Wave.export(s.snapshot(),wav,false);byte[] w=wav.toByteArray();
        assertTrue(w.length>1000);for(byte b:Arrays.copyOfRange(w,44,w.length))assertEquals(0,b);
    }
    @Test public void allTextsHaveEnglish(){
        for(String[][] x:new String[][][]{{Song.TRACK},{Song.PAD},Song.LABEL})for(String[] a:x)for(String t:a)
            assertTrue(t,t.chars().allMatch(c->c<128)||Words.knows(t));
        assertTrue(Words.knows(Words.GUIDE));
        Words.english=true;assertEquals("Drums",Words.t("Trummor"));Words.english=false;assertEquals("Trummor",Words.t("Trummor"));
    }
}
