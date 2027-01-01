package se.atelje.vag;

import android.app.Activity;
import android.content.Intent;

/** The only way in. Liuku gives the pass when no recording can be disturbed, and takes it back at once when that changes.
 * It lives in memory only, so after a restart of the process Våg has no pass and closes silently. Main thread, except valid(). */
public final class BreakPass {
    private static volatile Runnable over;
    private static MainActivity shown;
    private BreakPass(){}
    /** @param over called once when the user ends the break. Not called by revoke(). */
    public static void open(Activity from,boolean english,Runnable over){
        BreakPass.over=over;Words.english=english;
        from.startActivity(new Intent(from,MainActivity.class));
    }
    public static boolean valid(){return over!=null;}
    /** Silences and closes Våg. The music is saved. */
    public static void revoke(){
        over=null;
        MainActivity a=shown;shown=null;
        if(a!=null)a.shut();
    }
    static void show(MainActivity a){shown=a;}
    static boolean shows(MainActivity a){return shown==a;}
    static void done(){
        Runnable then=over;
        revoke();
        if(then!=null)then.run();
    }
}
