package dev.felisanod.melodi;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.util.LruCache;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** One local image per station, shared by the browser, player and playback service. */
final class StationLogos {
    private static final int SIZE=320;
    private final AssetManager assets;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService workers=Executors.newFixedThreadPool(2);
    // Fixed-size square bitmaps, about 6 MiB in total. Never recycle a visible bitmap.
    private final LruCache<String,Bitmap> cache=new LruCache<>(16);
    private final Map<String,List<Consumer<Bitmap>>> pending=new HashMap<>();
    final Bitmap fallback;

    StationLogos(Context context){
        assets=context.getAssets();
        fallback=Bitmap.createBitmap(SIZE,SIZE,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(fallback);
        canvas.drawColor(context.getColor(R.color.radio_background));
        Drawable wave=context.getDrawable(R.drawable.radio_wave);
        int inset=SIZE/4;
        wave.setBounds(-inset,-inset,SIZE+inset,SIZE+inset);
        wave.draw(canvas);
    }

    /** Return a cached image immediately. On a miss, return the waveform and deliver the image later. */
    Bitmap load(RadioStation station,Consumer<Bitmap> receiver){
        String key=station.id;
        Bitmap known=cache.get(key);
        if(known!=null)return known;
        List<Consumer<Bitmap>> waiters=pending.get(key);
        if(waiters!=null){waiters.add(receiver);return fallback;}
        waiters=new ArrayList<>();
        waiters.add(receiver);
        pending.put(key,waiters);
        workers.execute(()->{
            Bitmap logo=decode(station);
            main.post(()->{
                cache.put(key,logo);
                for(Consumer<Bitmap> next:pending.remove(key))next.accept(logo);
            });
        });
        return fallback;
    }

    Bitmap decode(RadioStation station){
        String file="logos/"+station.logo;
        try{
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inJustDecodeBounds=true;
            try(InputStream input=assets.open(file)){BitmapFactory.decodeStream(input,null,options);}
            int side=Math.max(options.outWidth,options.outHeight);
            if(side<=0||side>4096)return fallback;
            options.inJustDecodeBounds=false;
            options.inSampleSize=1;
            while(side/(2*options.inSampleSize)>=SIZE)options.inSampleSize*=2;
            Bitmap original;
            try(InputStream input=assets.open(file)){original=BitmapFactory.decodeStream(input,null,options);}
            if(original==null)return fallback;
            try{return square(original,station.darkLogo);}
            finally{original.recycle();}
        }catch(IOException|IllegalArgumentException badImage){return fallback;}
    }
    private Bitmap square(Bitmap source,boolean dark){
        Bitmap out=Bitmap.createBitmap(SIZE,SIZE,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(out);
        int w=source.getWidth(),h=source.getHeight();
        // Extend a uniform background into letterboxing without distorting a wide wordmark.
        int background=dark?0xff10212a:Color.WHITE;
        int corner=source.getPixel(0,0);
        if(Color.alpha(corner)==255&&source.getPixel(w-1,0)==corner&&
            source.getPixel(0,h-1)==corner&&source.getPixel(w-1,h-1)==corner)background=corner;
        canvas.drawColor(background);
        float scale=(float)SIZE/Math.max(w,h);
        float x=(SIZE-w*scale)/2f,y=(SIZE-h*scale)/2f;
        Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
        canvas.drawBitmap(source,null,new RectF(x,y,SIZE-x,SIZE-y),paint);
        return out;
    }
}
