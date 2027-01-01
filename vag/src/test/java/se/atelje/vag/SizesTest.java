package se.atelje.vag;

import static org.junit.Assert.*;
import android.app.Activity;
import android.graphics.*;
import android.os.Looper;
import android.view.View;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Every page, track and look is drawn on phones of many sizes, with room taken by the bars, and on several versions of Android. */
@RunWith(RobolectricTestRunner.class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk={28,31,33,34})
public class SizesTest {
    @After public void end(){BreakPass.revoke();}
    private void draw(){
        Activity host=Robolectric.buildActivity(Activity.class).setup().get();
        BreakPass.open(host,true,()->{});
        MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertFalse(a.isFinishing());
        View root=((android.view.ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);Panel p=(Panel)((android.view.ViewGroup)root).getChildAt(1);
        for(int bars=0;bars<=100;bars+=50){
            root.setPadding(0,a.dp(bars/2),0,a.dp(bars/2));
            int w=root.getWidth(),h=root.getHeight();
            root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);
            for(int style=0;style<3;style++){p.applyStyle(style);for(int page=-1;page<2;page++)for(int t=0;t<4;t++){
                a.engine.choose(t);p.page=page;root.draw(new Canvas(Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)));
            }}
        }
    }
    @Test @Config(qualifiers="w360dp-h780dp-port-480dpi") public void small(){draw();}
    @Test @Config(qualifiers="w780dp-h360dp-land-480dpi") public void smallSideways(){draw();}
    @Test @Config(qualifiers="w320dp-h640dp-port-320dpi") public void verySmall(){draw();}
    @Test @Config(qualifiers="w448dp-h997dp-port-480dpi") public void large(){draw();}
}
