package se.atelje.vag;

/** Parses arbitrary USB packet boundaries, including running status and interleaved clock. */
final class MidiStream {
    private final Engine engine;
    private int status,first=-1;
    MidiStream(Engine e){engine=e;}
    void receive(byte[] b,int offset,int size){
        for(int i=offset;i<offset+size;i++){
            int v=b[i]&255;
            if(v>=248)continue;
            if(v>=128){status=v<240?v:0;first=-1;continue;}
            if(status==0)continue;
            int k=status&240;
            if(k==192||k==208)continue;
            if(first<0)first=v;
            else {engine.midi(status,first,v);first=-1;}
        }
    }
}
