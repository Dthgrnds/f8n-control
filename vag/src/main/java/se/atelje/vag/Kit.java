package se.atelje.vag;

import java.util.Random;

/** Small, deterministic drum kit. Generated once, away from the render loop. */
final class Kit {
    static final int RATE=32000;
    static final float[][] data=new float[16][];
    static final int[] GROUP={4,5,5,5,5,7,6,7,6,7,6,7,7,7,7,7};
    private static double sn(double cycles){return Math.sin(cycles*2*Math.PI);}
    private static double env(double x){return Math.exp(-x);}
    static synchronized void init(){
        if(data[15]!=null)return;
        Random r=new Random(731);
        for(int p=0;p<16;p++){
            double len=new double[]{.83,.18,.43,.45,.32,.74,.15,.65,.25,.6,.74,.46,1.65,.21,.18,1.45}[p];
            float[] a=new float[(int)(len*RATE)];
            double last=0,lo=0,max=.001;
            for(int i=0;i<a.length;i++){
                double t=i/(double)RATE, noise=r.nextDouble()*2-1;
                lo+=.33*(noise-lo);
                double hp=(noise-last)*.55;last=noise;
                double v,metal=sn(3270*t)*sn(5189*t)+sn(7457*t)*sn(4182*t)+sn(9245*t)*.44;
                switch(p){
                    case 0:
                        v=sn(49*t+2.7*(1-env(52*t))+.6*(1-env(250*t)))*env(6*t)+.18*noise*env(350*t);
                        v=Math.tanh(1.7*v);break;
                    case 1:v=(sn(604*t)+.78*sn(1703*t)+noise)*env(43*t);break;
                    case 2:case 4:
                        v=(sn((p==2?181:243)*t+.8*(1-env(t*87)))+.4*sn(339*t))*env(26*t)
                          +(noise-.75*lo)*env((p==2?14:20)*t)*1.25;break;
                    case 3:
                        double e=t<.035?env((t%.0115)*220):env((t-.035)*16)*.79;
                        v=(noise*.45+lo)*e;break;
                    case 5:case 7:case 9:case 11:
                        double f=p==5?94:p==7?128:p==9?165:252;
                        v=(sn(f*t+.95*(1-env(40*t)))+.24*sn(f*1.59*t))*env((6+p*.65)*t)+lo*.33*env(70*t);break;
                    case 6:case 8:case 10:
                        v=(hp+metal*.28)*env((p==6?51:p==8?29:9)*t);break;
                    case 12:v=(hp+metal*.36+noise*.32)*env(3.2*t)*Math.min(1,.35+t*110);break;
                    case 13:v=hp*env(t*27)*Math.min(1,82*t);break;
                    case 14:v=(sn(1270*t)+.36*sn(2380*t))*env(t*41);break;
                    default:v=(sn(3582*t)*.45+metal*.43+hp*.65)*env(t*3.9);
                }
                v*=Math.min(1,(a.length-i)/140.0)*Math.min(1,i/7.);
                max=Math.max(max,Math.abs(v));a[i]=(float)v;
            }
            double gain=p==0?.93:(p==6||p==8||p==10||p==13)?.60:.89;
            for(int i=0;i<a.length;i++)a[i]*=gain/max;
            data[p]=a;
        }
    }
}
