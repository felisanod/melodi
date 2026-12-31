package dev.felisanod.melodi;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.*;

/** Original artwork drawn at the device's resolution. No station logo requests. */
final class RadioArt extends View {
    static final int LOGO=1, RADIO=2, SEARCH=3, HEART=4, SAVED=5, CLOCK=6, TIMER=7, SETTINGS=8,
        DOWN=9, PLAY=10, PAUSE=11, PREV=12, NEXT=13, STOP=14, CLOSE=15, EQUALIZER=16, FILTER=17,
        COAST=18, BADGE=19, DIAL=20;
    static final int GOLD=0xffffce55, MINT=0xff5ce0bc;
    private static final int[][] PALETTES={
        {0xffef7259,0xff992a35},{0xff1573c6,0xff12336d},{0xff845ce3,0xff442e81},
        {0xff0aa598,0xff03524c},{0xffe64e88,0xff891551},{0xff33729a,0xff0b405a},
        {0xffe29039,0xff9b4014},{0xff789443,0xff285738}};
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape=new Path();
    int kind,tint;
    private int palette;
    private String letters="";
    RadioArt(Context c,int type,int color){super(c);kind=type;tint=color;}
    void icon(int type,int color){kind=type;tint=color;invalidate();}
    void station(RadioStation s){
        palette=Math.floorMod(s.id.hashCode(),PALETTES.length);
        StringBuilder initials=new StringBuilder();
        for(String part:s.name.split("[ -]+")){
            if(!part.equalsIgnoreCase("FM")&&!part.isEmpty())initials.append(part.charAt(0));
            if(initials.length()==3)break;
        }
        letters=initials.toString().toUpperCase(Locale.ROOT);
        switch(s.id){
            case "radio:east": letters="EA";palette=0;break;
            case "radio:clouds": letters="CL";palette=1;break;
            case "radio:efm": letters="E";palette=6;break;
            case "radio:taifa": letters="TBC";palette=3;break;
            case "radio:kisstz": letters="K";palette=4;break;
            case "radio:one": letters="01";palette=2;break;
        }
        invalidate();
    }
    private void fill(int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);}
    private void line(Canvas c,float... points){
        shape.reset();shape.moveTo(points[0],points[1]);
        for(int i=2;i<points.length;i+=2)shape.lineTo(points[i],points[i+1]);
        c.drawPath(shape,p);
    }
    private void gradient(int a,int b,float x,float y){
        fill(Color.WHITE);p.setShader(new LinearGradient(0,0,x,y,a,b,Shader.TileMode.CLAMP));
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        p.reset();p.setAntiAlias(true);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        int w=getWidth(),h=getHeight();
        if(kind==COAST){
            shape.reset();
            float r=getResources().getDisplayMetrics().density*24;
            shape.addRoundRect(0,0,w,h,r,r,Path.Direction.CW);c.clipPath(shape);
            c.scale(w/360f,h/188f);coast(c);return;
        }
        int inner=Math.min(w-getPaddingLeft()-getPaddingRight(),h-getPaddingTop()-getPaddingBottom());
        c.translate((w-inner)/2f,(h-inner)/2f);
        if(kind==BADGE||kind==DIAL){
            c.scale(inner/100f,inner/100f);badge(c);return;
        }
        c.scale(inner/24f,inner/24f);
        p.setColor(tint);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.85f);
        switch(kind){
            case LOGO: case EQUALIZER:
                p.setStrokeWidth(2.6f);
                for(int n=0;n<5;n++){
                    float half=new int[]{3,7,10,6,3}[n];
                    c.drawLine(2.5f+n*4.7f,12-half,2.5f+n*4.7f,12+half,p);
                }
                if(kind==LOGO){fill(MINT);c.drawCircle(21,4,1.8f,p);}break;
            case RADIO:
                c.drawRoundRect(2,7,22,21,3,3,p);c.drawLine(4,7,18,2,p);
                c.drawCircle(8.5f,14,3.3f,p);c.drawLine(15,12,19,12,p);c.drawLine(15,16,18,16,p);break;
            case SEARCH:
                c.drawCircle(10.5f,10.5f,7.5f,p);c.drawLine(16,16,21,21,p);break;
            case HEART:case SAVED:
                if(kind==SAVED)p.setStyle(Paint.Style.FILL_AND_STROKE);
                shape.reset();shape.moveTo(12,21);
                shape.cubicTo(10,19,2,14,2,8.7f);shape.cubicTo(2,3,8.6f,1,12,6);
                shape.cubicTo(15.4f,1,22,3,22,8.7f);shape.cubicTo(22,14,14,19,12,21);
                c.drawPath(shape,p);break;
            case CLOCK:
                c.drawCircle(12,12,9.2f,p);line(c,12,6.8f,12,12,15.7f,14);break;
            case TIMER:
                c.drawArc(3,3,21,21,-6,282,false,p);
                shape.reset();shape.moveTo(12.9f,3);shape.cubicTo(10,8,16,14,21,11);c.drawPath(shape,p);
                line(c,18,2,18,6);line(c,16,4,20,4);break;
            case SETTINGS:case FILTER:
                for(int i=0;i<3;i++){
                    float y=5.5f+6.5f*i,x=i==1?15.5f:8;
                    c.drawLine(3,y,x-2.3f,y,p);c.drawLine(x+2.3f,y,21,y,p);
                    c.drawCircle(x,y,2.1f,p);
                }break;
            case DOWN:line(c,5,9,12,16,19,9);break;
            case PLAY:p.setStyle(Paint.Style.FILL_AND_STROKE);line(c,6.5f,4,19.5f,12,6.5f,20,6.5f,4);break;
            case PAUSE:fill(tint);c.drawRoundRect(5,3,10,21,1,1,p);c.drawRoundRect(14,3,19,21,1,1,p);break;
            case PREV:case NEXT:
                if(kind==PREV)c.scale(-1,1,12,12);
                p.setStyle(Paint.Style.FILL_AND_STROKE);line(c,5,5,15,12,5,19,5,5);
                p.setStrokeWidth(3);c.drawLine(19,5,19,19,p);break;
            case STOP:fill(tint);c.drawRoundRect(5,5,19,19,2,2,p);break;
            case CLOSE:line(c,6,6,18,18);line(c,18,6,6,18);break;
        }
    }
    private void badge(Canvas c){
        int[] colors=PALETTES[palette];
        if(kind==DIAL){
            for(int i=0;i<90;i++){
                fill(i%5==0?GOLD:0x667ce4d4);
                p.setStrokeWidth(i%5==0?0.8f:0.42f);
                c.drawLine(50,1,50,i%5==0?6:3.2f,p);c.rotate(4,50,50);
            }
            c.translate(12,12);c.scale(.76f,.76f);
        }
        float radius=kind==DIAL?50:26;
        shape.reset();shape.addRoundRect(0,0,100,100,radius,radius,Path.Direction.CW);c.clipPath(shape);
        gradient(colors[0],colors[1],100,85);
        c.drawRect(0,0,100,100,p);
        p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setColor(0x27ffffff);p.setStrokeWidth(1.6f);
        for(int i=0;i<6;i++) c.drawCircle(96,104,26+i*8,p);
        fill(Color.WHITE);p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.create("sans-serif-black",Typeface.BOLD));
        p.setTextSize(letters.length()==3?36:letters.length()==2?45:52);
        c.drawText(letters,50,48-(p.ascent()+p.descent())/2,p);
        fill(0xccffffff);c.drawRoundRect(36,78,64,81,1.5f,1.5f,p);
    }
    /** Indian Ocean sunset, a city silhouette and a lateen sail. */
    private void coast(Canvas c){
        fill(0xffffffff);
        p.setShader(new LinearGradient(0,0,0,135,new int[]{0xff168995,0xff79caba,0xffffcb78,0xffff8652},
            new float[]{0,.43f,.74f,1},Shader.TileMode.CLAMP));
        c.drawRect(0,0,360,138,p);
        fill(0x32ffdf8e);c.drawCircle(282,78,57,p);fill(0x44ffdc73);c.drawCircle(282,78,47,p);
        fill(0xffffe599);c.drawCircle(282,78,36,p);
        fill(0x64fff7cc);c.drawRoundRect(178,61,247,63,2,2,p);c.drawRoundRect(301,86,350,88,2,2,p);
        fill(0xff659c92);line(c,90,119,155,87,173,95,209,74,231,92,260,86,299,110,330,94,360,98,360,135,90,135);
        Random rng=new Random(26);
        for(int i=0;i<32;i++){
            float x=126+i*8;
            fill(0xff42787a);c.drawRect(x,124-rng.nextInt(25),x+8,136,p);
        }
        for(int i=0;i<2;i++){
            float x=213+i*17;
            fill(0xff144955);c.drawRect(x,58,x+14,134,p);c.drawRect(x+2,54,x+12,59,p);
            c.drawRect(x+6,44,x+7,56,p);
            fill(0xff35666b);c.drawRect(x+10,58,x+14,134,p);
            fill(0xff699489);for(int j=0;j<15;j++)c.drawRect(x+1,60+j*4,x+9,61+j*4,p);
        }
        fill(0xff144955);c.drawRect(194,83,207,134,p);c.drawRect(198,75,205,83,p);
        c.drawRect(251,92,261,134,p);c.drawRect(253,76,259,98,p);
        for(int i=0;i<27;i++){
            int x=134+i*9;
            fill(0xff113e49);c.drawRect(x,129-rng.nextInt(16),x+10,136,p);
        }
        gradient(0xff45b9aa,0xff056270,0,182);c.drawRect(0,135,360,188,p);
        for(int i=0;i<94;i++){
            float y=136+rng.nextInt(52),x=168+rng.nextInt(195);
            fill(Math.abs(x-280)<14?0xafffce68:0x595cd9c9);
            c.drawRect(x,y,x+3+rng.nextInt(22),y+1.2f,p);
        }
        fill(0xff0c3441);line(c,266,155,319,153,311,160,278,161,270,159);
        c.drawRect(296,108,297.5f,156,p);line(c,307,101,271,145,272,147,308,102);
        fill(0xffffebc3);line(c,304,106,273,146,294,151);
        fill(0xffffba67);line(c,301,116,313,150,299,146);
        fill(0xff0d3841);
        for(int i=0;i<3;i++){
            float x=252+i*16,y=i==0?34:i==1?23:36;
            line(c,x,y,x+5,y+1,x+7,y+3,x+10,y,x+14,y-1,x+8,y+5,x+6,y+5);
        }
        fill(0xff062b33);line(c,331,188,344,127,347,70,350,68,350,129,342,188);
        c.save();c.translate(348,85);c.rotate(-220);
        for(int i=0;i<8;i++){
            shape.reset();shape.moveTo(0,0);shape.quadTo(21,-22,42,-1);shape.quadTo(22,-8,0,0);
            c.drawPath(shape,p);c.rotate(32);
        }
        c.restore();
        p.setShader(new LinearGradient(0,0,250,0,new int[]{0xff0c383f,0xf60c383f,0x000c383f},
            new float[]{0,.48f,1},Shader.TileMode.CLAMP));
        c.drawRect(0,0,360,188,p);
    }
}
