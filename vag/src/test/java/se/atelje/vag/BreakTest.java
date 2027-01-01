package se.atelje.vag;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.media.AudioManager;
import android.os.Looper;
import android.view.*;
import java.io.*;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk=34,qualifiers="w360dp-h800dp-port-420dpi")
public class BreakTest {
    private int over;
    private ActivityController<MainActivity> c;
    private MainActivity open()throws Exception{
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        BreakPass.open(host,true,()->over++);
        c=Robolectric.buildActivity(MainActivity.class).setup();settle();return c.get();
    }
    private void settle()throws Exception{for(int i=0;i<5;i++){Thread.sleep(40);shadowOf(Looper.getMainLooper()).idleFor(20,TimeUnit.MILLISECONDS);}}
    @After public void end(){BreakPass.revoke();}

    private ArrayList<View> red(MainActivity a){
        ArrayList<View> l=new ArrayList<>();a.getWindow().getDecorView().findViewsWithText(l,"BREAK OVER? EXIT HERE!",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);return l;
    }
    private void picture(MainActivity a,String name)throws Exception{
        View v=a.getWindow().getDecorView();Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        File f=new File("build/screens/"+name+".png");f.getParentFile().mkdirs();try(FileOutputStream o=new FileOutputStream(f)){b.compress(Bitmap.CompressFormat.PNG,100,o);}
    }
    private int[] at(View v){int[] p=new int[2];v.getLocationInWindow(p);return p;}

    @Test public void withoutAPassItClosesSilently(){
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
        assertTrue(a.isFinishing());assertFalse(a.sounding());assertEquals(0,over);
    }
    @Test public void opensSilentUntilAsked()throws Exception{
        MainActivity a=open();
        assertFalse(a.sounding());assertFalse(a.engine.running);picture(a,"vag-portrait");
        assertTrue(a.resumeAudio());assertTrue(a.sounding());picture(a,"vag-sound-on");
    }
    @Test public void breakOverStopsAllSoundAndReturns()throws Exception{
        for(int i=0;i<2;i++){
            over=0;MainActivity a=open();assertEquals(2,red(a).size());
            a.resumeAudio();a.engine.start();
            red(a).get(i).performClick();
            assertTrue(a.isFinishing());assertFalse(a.sounding());assertFalse(a.engine.running);assertFalse(BreakPass.valid());
            assertFalse(a.resumeAudio());assertEquals(1,over);
            c.pause().stop().destroy();assertEquals(1,over);
        }
    }
    @Test public void revokingStopsAndClosesWithoutCallingBack()throws Exception{
        MainActivity a=open();a.resumeAudio();a.engine.toggleRecord();BreakPass.revoke();
        assertTrue(a.isFinishing());assertFalse(a.sounding());assertFalse(a.engine.running);assertEquals(0,over);
    }
    @Test public void staysSilentAfterPauseFocusLossAndHeadphones()throws Exception{
        MainActivity a=open();
        a.resumeAudio();a.engine.start();c.pause();assertFalse(a.sounding());assertFalse(a.engine.running);
        assertFalse(a.resumeAudio());c.resume();assertFalse(a.sounding());assertFalse(a.isFinishing());
        a.resumeAudio();a.engine.start();a.sendBroadcast(new Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY));settle();assertFalse(a.sounding());assertFalse(a.engine.running);
        a.resumeAudio();a.engine.start();
        shadowOf((AudioManager)a.getSystemService(Context.AUDIO_SERVICE)).getLastAudioFocusRequest().listener.onAudioFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);
        assertFalse(a.sounding());assertFalse(a.engine.running);
    }
    @Test public void theMusicIsKeptBetweenBreaks()throws Exception{
        MainActivity a=open();a.engine.change(new Song(false));a.engine.song.bpm=87;a.engine.toggle(0,3,60,2);a.metronome();
        red(a).get(0).performClick();c.pause().stop().destroy();
        MainActivity b=open();assertEquals(87,b.engine.song.bpm);assertTrue(b.engine.song.step(0,3)[60]>0);assertTrue(b.engine.metronome);
        assertTrue(new File(b.getFilesDir(),"vag/session.vag").exists());
    }
    @Test public void redButtonsLieAtTheEdges()throws Exception{
        MainActivity a=open();View w=a.getWindow().getDecorView();View f=red(a).get(0),l=red(a).get(1);
        assertEquals(w.getWidth(),f.getWidth());assertTrue(at(f)[1]<w.getHeight()/8);assertTrue(at(l)[1]+l.getHeight()>w.getHeight()*7/8);
    }
    @Test @Config(qualifiers="w800dp-h360dp-land-420dpi") public void sidewaysTheyLieLeftAndRight()throws Exception{
        MainActivity a=open();View w=a.getWindow().getDecorView();View f=red(a).get(0),l=red(a).get(1);picture(a,"vag-landscape");
        assertTrue(f.getHeight()>w.getHeight()*.8);assertTrue(at(f)[0]<w.getWidth()/8);assertTrue(at(l)[0]+l.getWidth()>w.getWidth()*7/8);
    }
}
