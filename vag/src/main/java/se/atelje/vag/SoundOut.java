package se.atelje.vag;

import android.media.*;
import android.os.Process;
import android.util.Log;

/** Native-rate stereo PCM. No UI handler, disk access or object allocation in the write loop. */
final class SoundOut {
    private final Engine e;
    private final int burst;
    private Thread thread;
    private volatile boolean live;
    private volatile AudioTrack track;
    volatile String error="";
    SoundOut(Engine e,int burst){this.e=e;this.burst=Math.min(384,Math.max(96,burst));}
    private AudioTrack create(boolean low){
        int minimum=AudioTrack.getMinBufferSize(e.rate,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack.Builder b=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(e.rate).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(Math.max(minimum,burst*4*8)).setTransferMode(AudioTrack.MODE_STREAM);
        if(low)b.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY);
        return b.build();
    }
    void start(){
        if(!BreakPass.valid()||thread!=null&&thread.isAlive())return;
        live=true;error="";
        thread=new Thread(()->{
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            AudioTrack a=null;
            try{
                try {a=create(true);}catch(RuntimeException ex){a=create(false);}
                track=a;
                if(a.getState()!=AudioTrack.STATE_INITIALIZED)throw new IllegalStateException();
                int size=burst*3;
                a.setBufferSizeInFrames(size);
                short[] pcm=new short[burst*2];
                a.play();
                int underrun=a.getUnderrunCount(),blocks=0;
                while(live&&BreakPass.valid()){
                    e.render(pcm,burst);
                    int off=0;
                    while(live&&BreakPass.valid()&&off<pcm.length){
                        int n=a.write(pcm,off,pcm.length-off,AudioTrack.WRITE_BLOCKING);
                        if(n<0)throw new IllegalStateException("PCM "+n);
                        off+=n;
                    }
                    if(++blocks%128==0){
                        int u=a.getUnderrunCount();
                        if(u>underrun+1&&size<a.getBufferCapacityInFrames()){size+=burst;a.setBufferSizeInFrames(size);}
                        underrun=u;
                    }
                }
            }catch(RuntimeException ex){
                if(live){error="Ljudutgången kunde inte starta";Log.e("Vag","Audio",ex);}
            }finally{
                track=null;
                if(a!=null){try{a.pause();a.flush();}catch(RuntimeException ignored){}a.release();}
            }
        },"Vag PCM");
        thread.start();
    }
    boolean sounding(){return live&&thread!=null&&thread.isAlive();}
    void stop(){
        live=false;
        AudioTrack t=track;
        if(t!=null)try{t.pause();t.flush();}catch(RuntimeException ignored){}
        if(thread!=null)try{thread.join(500);}catch(InterruptedException ex){Thread.currentThread().interrupt();}
    }
}
