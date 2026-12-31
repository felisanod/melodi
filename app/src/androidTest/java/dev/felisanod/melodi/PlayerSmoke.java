package dev.felisanod.melodi;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.*;
import android.util.Base64;
import android.view.*;
import java.io.*;
import java.nio.*;
import java.util.function.BooleanSupplier;

/** Uses a private test store and a generated WAV throughout. No broadcaster requests. */
public final class PlayerSmoke extends Instrumentation {
    private final String scratch="radio-test-"+System.nanoTime();
    private MainActivity app;
    private RadioStore store;
    private boolean matched,lock,preview;
    private int connections;
    private float volume=1f;
    private MediaController controller;
    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        lock=args!=null&&"true".equals(args.getString("lock"));
        preview=args!=null&&"true".equals(args.getString("preview"));
        start();
    }
    private void await(String label,BooleanSupplier test){
        for(int i=0;i<100;i++){
            runOnMainSync(()->matched=test.getAsBoolean());
            if(matched)return;
            SystemClock.sleep(100);
        }
        throw new AssertionError(label);
    }
    private void report(String text){
        Bundle b=new Bundle();b.putString("stream","\n"+text+"\n");sendStatus(1,b);
    }
    private void preview(String screen){
        if(!preview)return;
        waitForIdleSync();SystemClock.sleep(220);
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        runOnMainSync(()->{
            View v=app.findViewById(android.R.id.content);
            float scale=540f/v.getWidth();
            Bitmap image=Bitmap.createBitmap(540,Math.round(v.getHeight()*scale),Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(image);c.scale(scale,scale);v.draw(c);
            image.compress(Bitmap.CompressFormat.PNG,100,data);
            image.recycle();
        });
        sendImage(screen,data);
    }
    private void sendImage(String screen,ByteArrayOutputStream data){
        String png=Base64.encodeToString(data.toByteArray(),Base64.NO_WRAP);
        for(int i=0;i<png.length();i+=16000)report("PNG "+screen+" "+png.substring(i,Math.min(i+16000,png.length())));
    }
    private void checkMark(String name,Bitmap image){
        if(image==null)throw new AssertionError(name+" is missing");
        int w=image.getWidth(),h=image.getHeight();
        Rect mark=new Rect();
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int color=image.getPixel(x,y);
            if(Color.alpha(color)>200&&Color.red(color)>215&&Color.green(color)>150&&Color.blue(color)<150)
                mark.union(x,y,x+1,y+1);
        }
        if(mark.width()<w*.75||mark.height()<h*.75||Math.abs(mark.centerX()-w/2)>w*.03||
            Math.abs(mark.centerY()-h/2)>h*.03)throw new AssertionError("Unexpected "+name+" bounds "+mark);
        report("PASS "+name+" centered, waveform "+mark.width()+"x"+mark.height()+" in "+w+"x"+h);
        if(preview){
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            image.compress(Bitmap.CompressFormat.PNG,100,data);
            sendImage(name,data);
        }
    }
    private void checkLauncher(Context ctx){
        Drawable icon=ctx.getDrawable(ctx.getApplicationInfo().icon);
        if(!(icon instanceof AdaptiveIconDrawable))throw new AssertionError("Expected an adaptive icon");
        Bitmap image=Bitmap.createBitmap(288,288,Bitmap.Config.ARGB_8888);
        icon.setBounds(0,0,288,288);
        icon.draw(new Canvas(image));
        checkMark("launcher",image);
        image.recycle();
    }
    private void checkAllLogos(){
        int count=0;
        for(String id:store.directory.select("","","")){
            Bitmap image=store.logos.decode(store.directory.get(id));
            if(image==store.logos.fallback)throw new AssertionError("Logo decode failed "+id);
            image.recycle();
            count++;
        }
        report("PASS Android decoded "+count+" station logos");
    }
    private void checkStationArt(String id){
        RadioStation station=store.directory.get(id);
        Bitmap expected=store.logos.decode(station);
        if(expected==store.logos.fallback)throw new AssertionError("Missing art "+id);
        await("Media artwork "+id,()->{
            MediaMetadata data=controller.getMetadata();
            return data!=null&&station.name.equals(data.getString(MediaMetadata.METADATA_KEY_TITLE))&&
                expected.sameAs(data.getBitmap(MediaMetadata.METADATA_KEY_ART));
        });
        NotificationManager manager=app.getSystemService(NotificationManager.class);
        String diagnostic="no radio notification";
        for(int n=0;n<30;n++){
            for(android.service.notification.StatusBarNotification row:manager.getActiveNotifications()){
                Notification note=row.getNotification();
                CharSequence title=note.extras.getCharSequence(Notification.EXTRA_TITLE);
                diagnostic="title="+title+" icon="+note.getLargeIcon();
                if(title==null||!station.name.contentEquals(title)||note.getLargeIcon()==null)continue;
                Drawable image=note.getLargeIcon().loadDrawable(app);
                if(!(image instanceof android.graphics.drawable.BitmapDrawable))continue;
                Bitmap actual=((android.graphics.drawable.BitmapDrawable)image).getBitmap();
                // The system can resize notification icons to the device's media template.
                Bitmap reference=Bitmap.createScaledBitmap(expected,actual.getWidth(),actual.getHeight(),true);
                int diff=0;
                for(int y=0;y<actual.getHeight();y++)for(int x=0;x<actual.getWidth();x++){
                    int a=reference.getPixel(x,y),b=actual.getPixel(x,y);
                    diff+=Math.abs(Color.red(a)-Color.red(b))+Math.abs(Color.green(a)-Color.green(b))
                        +Math.abs(Color.blue(a)-Color.blue(b));
                }
                if(reference!=expected)reference.recycle();
                double error=diff/(3.0*actual.getWidth()*actual.getHeight());
                diagnostic+=" error="+error;
                if(error>2.0)continue;
                if(preview){
                    ByteArrayOutputStream data=new ByteArrayOutputStream();
                    actual.compress(Bitmap.CompressFormat.PNG,100,data);
                    sendImage(id.substring(6),data);
                }
                report("PASS media session and notification artwork "+id+" ("+actual.getWidth()+"px, error="+error+")"+
                    ", locked="+app.getSystemService(KeyguardManager.class).isKeyguardLocked());
                expected.recycle();
                return;
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("Notification artwork mismatch "+id+" "+diagnostic);
    }
    private void silence(File file)throws IOException{
        int size=60*8000*2;
        ByteBuffer data=ByteBuffer.allocate(44+size).order(ByteOrder.LITTLE_ENDIAN);
        data.put("RIFF".getBytes()).putInt(36+size).put("WAVEfmt ".getBytes()).putInt(16)
            .putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2)
            .putShort((short)16).put("data".getBytes()).putInt(size);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(data.array());}
    }
    private void checkNotification(){
        int[] before=new int[1];
        runOnMainSync(()->{
            before[0]=app.service.position();
            app.service.onFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK);
            app.service.onFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK);
        });
        await("Notification must lower volume without reconnecting",()->volume>0f&&volume<1f&&
            connections==1&&app.playing("radio:east")&&app.service.position()>before[0]+500);
        runOnMainSync(()->app.service.onFocusChange(AudioManager.AUDIOFOCUS_GAIN));
        await("Focus gain must restore volume",()->volume==1f&&connections==1&&app.playing("radio:east"));
        report("PASS notification duck, uninterrupted playback and volume restoration");
    }
    @Override public void onStart(){
        Bundle result=new Bundle();
        Context ctx=getTargetContext();
        File file=new File(ctx.getCacheDir(),scratch+".wav");
        String failure=null;
        try{
            checkLauncher(ctx);
            silence(file);
            ctx.getSharedPreferences(scratch+"-old",0).edit().putString("songs","[\"radio:pop\",\"yt:old\"]")
                .putString("history","[\"radio:efm\",\"content://test\"]").commit();
            store=new RadioStore(ctx,scratch,scratch+"-old");
            checkAllLogos();
            if(store.saved.size()!=1||store.recent.size()!=1)throw new AssertionError("Migration");
            store.sw=false;RadioStore.useTestStore(store);
            app=(MainActivity)startActivitySync(new Intent(ctx,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            await("Home",()->app.service!=null&&app.visible().size()==45&&app.current()==null);
            runOnMainSync(()->{
                app.service.fetchMetadata=false;
                app.service.playerFactory=()->new android.media.MediaPlayer(){
                    @Override public void setVolume(float left,float right){
                        super.setVolume(left,right);
                        volume=left==right?left:-1f;
                    }
                    @Override public void setDataSource(String path)throws IOException{
                        if(!path.equals(app.service.station.stream))throw new IOException("Station mismatch");
                        connections++;
                        super.setDataSource(file.getAbsolutePath());
                    }
                };
            });
            preview("home");
            runOnMainSync(()->{app.saved("radio:east");app.navigate(MainActivity.FAVORITES);});
            await("Favorites",()->app.visible().size()==2&&app.visible().get(0).equals("radio:east"));
            runOnMainSync(()->{app.query="mwanza";app.tab=MainActivity.FIND;app.changeLanguage();});
            await("Swahili search",()->store.sw&&app.visible().contains("radio:kisstz")&&app.visible().contains("radio:rfa"));
            preview("search");
            runOnMainSync(()->{
                app.navigate(MainActivity.HOME);
                app.tune("radio:east",app.visible());
            });
            await("First playback",()->app.playing("radio:east")&&connections==1&&app.service.position()>150);
            runOnMainSync(()->{controller=app.getMediaController();app.expand();app.service.setTimer(15);});
            await("Full player",()->app.expanded&&app.service.remaining()==15&&store.recent.get(0).equals("radio:east"));
            checkStationArt("radio:east");
            preview("player");
            runOnMainSync(()->{app.service.setTimer(0);app.collapse();});
            preview("mini");
            if(controller==null||(controller.getPlaybackState().getActions()&PlaybackState.ACTION_SEEK_TO)!=0)
                throw new AssertionError("Live media session");
            report("PASS migration, home, favorites, search, language, player, timer and disabled seek");
            PowerManager power=ctx.getSystemService(PowerManager.class);
            if(lock){
                report("READY_FOR_SCREEN_OFF");
                await("Screen off",()->!power.isInteractive());
            }else{
                runOnMainSync(()->app.moveTaskToBack(true));
                await("Background",()->!app.hasWindowFocus());
            }
            MediaController.TransportControls controls=controller.getTransportControls();
            checkNotification();
            controls.pause();
            await("Pause",()->app.service.state==PlaybackService.State.PAUSED);
            runOnMainSync(()->app.service.onFocusChange(AudioManager.AUDIOFOCUS_GAIN));
            await("Stay paused after focus gain",()->app.service.state==PlaybackService.State.PAUSED&&connections==1);
            controls.play();
            await("Resume",()->app.playing("radio:east")&&connections==2);
            runOnMainSync(()->app.service.onFocusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT));
            await("Full interruption",()->app.service.state==PlaybackService.State.PAUSED);
            runOnMainSync(()->app.service.onFocusChange(AudioManager.AUDIOFOCUS_GAIN));
            await("Resume after full interruption",()->app.playing("radio:east")&&connections==3);
            controls.skipToNext();
            await("Next",()->app.playing("radio:clouds"));
            checkStationArt("radio:clouds");
            controls.skipToPrevious();
            await("Previous",()->app.playing("radio:east"));
            checkStationArt("radio:east");
            if(lock&&power.isInteractive())throw new AssertionError("Screen woke during controls");
            report("PASS background pause, reconnect, next and previous");
            int[] pos=new int[2];
            runOnMainSync(()->pos[0]=app.service.position());
            SystemClock.sleep(6000);
            runOnMainSync(()->pos[1]=app.service.position());
            boolean keyguard=ctx.getSystemService(KeyguardManager.class).isKeyguardLocked();
            report("Silent fixture "+pos[0]+" to "+pos[1]+" ms, keyguard="+keyguard);
            if(pos[1]-pos[0]<5000)throw new AssertionError("No progress");
            if(lock&&(power.isInteractive()||!keyguard))throw new AssertionError("Phone woke or not locked");
            controls.stop();
            await("Stop",()->app.current()==null);
        }catch(Throwable e){failure=e.toString();}
        finally{
            if(app!=null)runOnMainSync(()->{
                if(app.service!=null)app.service.stop();
                app.finish();
            });
            RadioStore.useTestStore(null);
            file.delete();ctx.deleteSharedPreferences(scratch);ctx.deleteSharedPreferences(scratch+"-old");
        }
        result.putString("stream","\n"+(failure==null?"Radio checks PASS":failure)+"\n");
        finish(failure==null?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
