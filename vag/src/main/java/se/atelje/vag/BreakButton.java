package se.atelje.vag;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Large, bright red, always in sight. Written along the edge when the phone lies down. */
final class BreakButton extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int turn;
    BreakButton(Context c,int turn){
        super(c);this.turn=turn;
        setContentDescription("BREAK OVER? EXIT HERE!");setClickable(true);setFocusable(true);
        setOnClickListener(v->BreakPass.done());
        p.setTypeface(Typeface.create("sans-serif-black",Typeface.NORMAL));p.setTextAlign(Paint.Align.CENTER);
    }
    @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
    @Override protected void onDraw(Canvas c){
        float d=getResources().getDisplayMetrics().density,m=4*d,w=getWidth(),h=getHeight();
        p.setColor(isPressed()?0xffb00000:0xffff1414);
        c.drawRoundRect(m,m,w-m,h-m,10*d,10*d,p);
        boolean up=h>w;float along=up?h:w,across=up?w:h;
        p.setColor(0xffffffff);p.setTextSize(across*.44f);
        float len=p.measureText("BREAK OVER? EXIT HERE!"),max=along-6*m;
        if(len>max)p.setTextSize(p.getTextSize()*max/len);
        c.save();c.translate(w/2,h/2);if(up)c.rotate(turn);
        c.drawText("BREAK OVER? EXIT HERE!",0,-(p.ascent()+p.descent())/2,p);c.restore();
    }
}
