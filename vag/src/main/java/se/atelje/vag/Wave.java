package se.atelje.vag;

import java.io.*;

/** Single cycle-independent PCM sample, tuned to C4. */
final class Wave {
    final String name;
    final int rate;
    final float[] data;
    final boolean external;
    final float[] peaks=new float[180];
    Wave(String name,int rate,float[] data,boolean external){
        this.name=name;this.rate=rate;this.data=data;this.external=external;
        for(int i=0;i<data.length;i++){
            int b=(int)((long)i*peaks.length/data.length);
            peaks[b]=Math.max(peaks[b],Math.abs(data[i]));
        }
    }
    private static final Wave[] FACTORY=new Wave[3];
    static synchronized Wave builtin(int k) {
        if(FACTORY[k]!=null)return FACTORY[k];
        int rate=32000;float[] data=new float[rate*2];
        double[] ratio= k==0 ? new double[]{1,2.005,3.98,7.17,10.31} :
            k==1?new double[]{1,2,3,4,5,6,7,8}:new double[]{1,1.416,2.09,2.71,4.6};
        for(int i=0;i<data.length;i++){
            double t=(double)i/rate,p=t*261.625565*2*Math.PI,v=0;
            for(int j=0;j<ratio.length;j++)v+=Math.sin(p*ratio[j])*Math.exp(-t*(2.5+j*(k==1?3:1.55)))/(1+j*.82);
            data[i]=(float)(Math.min(1,t*900)*Math.min(1,(2-t)*40)*v*.47);
        }
        return FACTORY[k]=new Wave(Song.PATCH[2][k],rate,data,false);
    }
    private static int u16(DataInputStream d)throws IOException{return Short.reverseBytes(d.readShort())&65535;}
    private static int i32(DataInputStream d)throws IOException{return Integer.reverseBytes(d.readInt());}
    private static void skip(DataInputStream d,int n)throws IOException{
        while(n>0){int a=d.skipBytes(n);if(a==0){d.readByte();a=1;}n-=a;}
    }
    static Wave read(InputStream src,String name)throws IOException{
        DataInputStream d=new DataInputStream(new BufferedInputStream(src,32768));
        if(d.readInt()!=0x52494646)throw new IOException("Välj en WAV-fil i RIFF-format.");
        d.readInt();if(d.readInt()!=0x57415645)throw new IOException("Välj en WAV-fil.");
        int fmt=0,bits=0,rate=0,ch=0;
        for(int c=0;c<256;c++){
            int id=d.readInt(),n=i32(d);
            if(n<0||n>64*1024*1024)throw new IOException("För stor WAV-fil. Max 30 sekunder.");
            if(id==0x666d7420 && n>=16) {
                fmt=u16(d);ch=u16(d);rate=i32(d);i32(d);u16(d);bits=u16(d);n-=16;
                if(fmt==65534 && n>=24){skip(d,8);fmt=u16(d);n-=10;}
            } else if(id==0x64617461){
                if((ch!=1&&ch!=2)||rate<8000||rate>192000||
                    !((fmt==1&&(bits==8||bits==16||bits==24||bits==32))||(fmt==3&&bits==32)))
                    throw new IOException("Välj PCM WAV eller float32 WAV i mono eller stereo, 8–192 kHz.");
                int frames=n/(ch*bits/8);
                if(frames<8||frames>30*rate)throw new IOException("Välj ett ljud på högst 30 sekunder.");
                float[] a=new float[frames];
                for(int i=0;i<frames;i++){
                    float v=0;
                    for(int j=0;j<ch;j++){
                        if(fmt==3)v+=Float.intBitsToFloat(i32(d));
                        else if(bits==8)v+=(d.readUnsignedByte()-128)/128f;
                        else if(bits==16)v+=(short)u16(d)/32768f;
                        else if(bits==24)v+=(u16(d)+(d.readByte()<<16))/8388608f;
                        else v+=i32(d)/2147483648f;
                    }
                    v/=ch;
                    a[i]=Float.isNaN(v)?0:Math.min(1,Math.max(-1,v));
                }
                return new Wave(name.substring(0,Math.min(128,name.length())),rate,a,true);
            }
            skip(d,n+(n&1));
        }
        throw new IOException("Hittade inget ljud i filen.");
    }
    static void export(Song copy,OutputStream dest,boolean all)throws IOException{
        int sr=48000, frames=(int)Math.round(sr*240.0*(all?8:1)/copy.bpm);
        copy.chain=all;if(all)copy.scene=0;
        Engine e=new Engine(copy,sr);
        DataOutputStream d=new DataOutputStream(new BufferedOutputStream(dest));
        d.writeBytes("RIFF");d.writeInt(Integer.reverseBytes(36+frames*4));d.writeBytes("WAVEfmt ");
        d.writeInt(Integer.reverseBytes(16));d.writeShort(256);d.writeShort(512);
        d.writeInt(Integer.reverseBytes(sr));d.writeInt(Integer.reverseBytes(sr*4));d.writeShort(1024);d.writeShort(4096);
        d.writeBytes("data");d.writeInt(Integer.reverseBytes(frames*4));
        short[] out=new short[1024];e.start();
        while(frames>0){
            int n=Math.min(frames,512);e.render(out,n);for(int i=0;i<n*2;i++)d.writeShort(Short.reverseBytes(out[i]));frames-=n;
        }
        d.flush();
    }
}
