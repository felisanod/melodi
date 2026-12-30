package dev.felisanod.melodi;

import android.app.*;
import android.content.*;
import android.media.session.*;
import android.os.*;
import java.io.*;
import java.nio.*;
import java.util.function.BooleanSupplier;

/** Verify position, transport actions and mixed queue behavior with a locked screen. */
final class BackgroundCheck {
    private final Instrumentation test;
    private final Context context;
    private final String scratch="playback-check-"+System.nanoTime();
    private final String first="https://fixture.invalid/"+scratch+"-1.wav";
    private final String second="https://fixture.invalid/"+scratch+"-2.wav";
    private final String linked="yt:TestFixture", video="yt:OfflineTest";
    private MainActivity app;
    private MediaController controller;
    private boolean matched;

    BackgroundCheck(Instrumentation test){
        this.test=test;context=test.getTargetContext();
    }
    private void await(String label,int limit,BooleanSupplier condition){
        for(int i=0;i<limit;i++){
            test.runOnMainSync(()->matched=condition.getAsBoolean());
            if(matched)return;
            SystemClock.sleep(100);
        }
        throw new AssertionError("Timed out waiting for "+label);
    }
    private File generate(String key)throws IOException{
        int size=60*8000*2;
        ByteBuffer data=ByteBuffer.allocate(44+size).order(ByteOrder.LITTLE_ENDIAN);
        data.put("RIFF".getBytes()).putInt(36+size).put("WAVEfmt ".getBytes()).putInt(16)
            .putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2)
            .putShort((short)16).put("data".getBytes()).putInt(size);
        File file=PlaybackService.offline(context,key);
        try(FileOutputStream out=new FileOutputStream(file)){out.write(data.array());}
        return file;
    }
    private void report(String text){
        Bundle b=new Bundle();b.putString("stream","\n"+text+"\n");test.sendStatus(1,b);
    }
    void run(){
        Bundle result=new Bundle();
        String problem=null;
        File a=null,b=null;
        try{
            a=generate(first);b=generate(second);
            app=(MainActivity)test.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            await("service",80,()->app.service!=null&&app.foreground);
            test.runOnMainSync(()->{
                app.prefs=context.getSharedPreferences(scratch,Context.MODE_PRIVATE);
                app.service.prefs=app.prefs;
                app.prefs.edit().putBoolean("autoLyrics",false).putString("name"+second,"Fixture B").apply();
                app.library.clear();app.history.clear();app.queue.clear();
                app.library.add(first);app.library.add(second);
                app.queue.add(linked);app.queue.add(video);app.queue.add(second);
                app.remember(linked,"Fixture A");
                app.linkCopy(linked,first);
            });
            await("native linked playback",100,()->app.video==null&&app.service.playing()&&app.ready&&app.position>500);
            test.runOnMainSync(()->controller=app.getMediaController());
            if(controller==null||controller.getPlaybackState().getState()!=PlaybackState.STATE_PLAYING)
                throw new AssertionError("MediaSession not playing");
            report("READY_FOR_SCREEN_OFF");
            PowerManager power=context.getSystemService(PowerManager.class);
            await("screen off",240,()->!power.isInteractive()&&!app.foreground);
            int[] position=new int[2];
            test.runOnMainSync(()->position[0]=app.service.position());
            SystemClock.sleep(6200);
            test.runOnMainSync(()->position[1]=app.service.position());
            if(power.isInteractive()||position[1]-position[0]<5000)throw new AssertionError("Screen-off progress");
            report("Screen off "+position[0]+" to "+position[1]+" ms, keyguard="+
                context.getSystemService(KeyguardManager.class).isKeyguardLocked());
            MediaController.TransportControls controls=controller.getTransportControls();
            controls.pause();
            await("pause",35,()->!app.service.playing()&&controller.getPlaybackState().getState()==PlaybackState.STATE_PAUSED);
            controls.seekTo(58000);
            await("seek",40,()->app.service.position()>=57000);
            controls.play();
            await("automatic skip past unlinked video",80,()->second.equals(app.service.track)&&app.service.playing()&&app.video==null);
            controls.skipToPrevious();
            await("previous",60,()->linked.equals(app.service.track)&&app.service.playing());
            controls.skipToNext();
            await("next",60,()->second.equals(app.service.track)&&app.service.playing());
            report("Pause, seek, resume, autoplay, previous and next passed");
            test.runOnMainSync(()->{
                app.prefs.edit().putLong("sleepUntil",System.currentTimeMillis()+600).apply();
                app.service.reschedule();
            });
            await("sleep timer",40,()->app.service.track.isEmpty()&&!app.service.playing());
        }catch(Throwable e){problem=e.toString();}
        finally{
            if(app!=null)test.runOnMainSync(()->{
                if(app.service!=null&&app.service.prefs==context.getSharedPreferences(scratch,0))app.service.stop();
                app.finish();
            });
            if(a!=null)a.delete();
            if(b!=null)b.delete();
            context.deleteSharedPreferences(scratch);
        }
        result.putString("stream","\n"+(problem==null?"Background playback PASS":problem)+"\n");
        test.finish(problem==null?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
    /** Exercise the live path and actual Android media session with silent input only. */
    void radio(){
        Bundle result=new Bundle();
        String problem=null;
        File wav=null;
        try{
            wav=generate(first);
            String silence=wav.getAbsolutePath();
            int[] connections={0};
            app=(MainActivity)test.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            await("service",80,()->app.service!=null&&app.foreground);
            test.runOnMainSync(()->{
                app.prefs=context.getSharedPreferences(scratch,Context.MODE_PRIVATE);
                app.service.prefs=app.prefs;
                app.service.volume=0;
                app.service.playerFactory=()->new android.media.MediaPlayer(){
                    @Override public void setDataSource(String path)throws IOException{
                        RadioStation station=RadioStation.get(app.service.track);
                        if(station==null||!station.stream.equals(path))throw new IOException("Unexpected station");
                        connections[0]++;
                        super.setDataSource(silence);
                    }
                };
                app.library.clear();app.history.clear();app.queue.clear();
                app.stations.open();
                app.stations.tune(0);
            });
            await("radio ready",100,()->app.ready&&app.service.playing()&&app.service.position()>500);
            test.runOnMainSync(()->{
                controller=app.getMediaController();
                matched=app.stations.visible()&&app.queue.size()==RadioStation.all().size()
                    &&app.current.equals(app.queue.get(0))&&app.library.isEmpty()&&app.video==null
                    &&app.service.duration()<0&&!app.seek.isEnabled()&&connections[0]==1
                    &&app.service.broadcast().contentEquals(app.lyrics.getText());
            });
            if(!matched||controller==null||(controller.getPlaybackState().getActions()&PlaybackState.ACTION_SEEK_TO)!=0)
                throw new AssertionError("Expected live station with seek disabled");
            report("READY_FOR_SCREEN_OFF");
            PowerManager power=context.getSystemService(PowerManager.class);
            await("screen off",240,()->!power.isInteractive()&&!app.foreground);
            int[] position=new int[2];
            test.runOnMainSync(()->position[0]=app.service.position());
            SystemClock.sleep(6200);
            test.runOnMainSync(()->position[1]=app.service.position());
            boolean locked=context.getSystemService(KeyguardManager.class).isKeyguardLocked();
            report("Radio fixture "+position[0]+" to "+position[1]+" ms, keyguard="+locked);
            if(power.isInteractive())throw new AssertionError("Screen woke during playback");
            if(!locked)throw new AssertionError("Screen off but keyguard not active");
            if(position[1]-position[0]<5000)throw new AssertionError("No screen-off progress");
            MediaController.TransportControls controls=controller.getTransportControls();
            controls.pause();
            await("pause",40,()->app.service.pausedLive()&&!app.service.playing()
                &&controller.getPlaybackState().getState()==PlaybackState.STATE_PAUSED);
            controls.play();
            await("reconnect",60,()->app.service.playing()&&connections[0]==2&&app.plays(app.current)==1);
            controls.skipToNext();
            await("next",60,()->app.queue.get(1).equals(app.service.track)&&app.service.playing());
            controls.skipToPrevious();
            await("previous",60,()->app.queue.get(0).equals(app.service.track)&&app.service.playing());
            if(power.isInteractive())throw new AssertionError("Screen woke during controls");
            controls.stop();
            await("stop",40,()->app.service.track.isEmpty()&&!app.service.playing());
            report("Pause, resume live, next, previous and stop passed with screen off");
        }catch(Throwable e){problem=e.toString();}
        finally{
            if(app!=null)test.runOnMainSync(()->{
                if(app.service!=null&&app.service.prefs==context.getSharedPreferences(scratch,0))app.service.stop();
                app.finish();
            });
            if(wav!=null)wav.delete();
            context.deleteSharedPreferences(scratch);
        }
        result.putString("stream","\n"+(problem==null?"Radio fixture PASS":problem)+"\n");
        test.finish(problem==null?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
    /** Run against the two Internet Archive CC0 recordings selected by the catalog. */
    void stream(){
        Bundle result=new Bundle();
        String problem=null;
        try{
            app=(MainActivity)test.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            await("service",80,()->app.service!=null&&app.foreground);
            test.runOnMainSync(()->{
                app.prefs=context.getSharedPreferences(scratch,Context.MODE_PRIVATE);
                app.service.prefs=app.prefs;
                app.service.volume=0;
                app.library.clear();app.history.clear();app.queue.clear();
                app.listen.open();
            });
            await("visible catalog",50,()->app.listen.visible());
            test.runOnMainSync(()->app.listen.start(0,false));
            await("online playback",650,()->app.ready&&app.service.playing()&&app.service.position()>700);
            test.runOnMainSync(()->{
                controller=app.getMediaController();
                matched=app.current.equals(app.queue.get(0))&&app.queue.size()>100&&app.video==null
                    &&app.library.isEmpty()&&!app.offline(app.current).exists()&&app.current.startsWith("https://archive.org/download/");
            });
            if(!matched)throw new AssertionError("Expected the first catalog stream without a file or link");
            report("READY_FOR_SCREEN_OFF");
            PowerManager power=context.getSystemService(PowerManager.class);
            await("screen off",240,()->!power.isInteractive()&&!app.foreground);
            int[] position=new int[2];
            test.runOnMainSync(()->position[0]=app.service.position());
            SystemClock.sleep(6200);
            test.runOnMainSync(()->position[1]=app.service.position());
            if(power.isInteractive()||position[1]-position[0]<5000)throw new AssertionError("No screen-off progress");
            report("Online stream "+position[0]+" to "+position[1]+" ms, keyguard="+
                context.getSystemService(KeyguardManager.class).isKeyguardLocked());
            controller.getTransportControls().skipToNext();
            await("second online stream",450,()->app.queue.get(1).equals(app.service.track)&&app.service.playing()&&app.service.position()>500);
            if(power.isInteractive())throw new AssertionError("Screen woke during skip");
            report("Second stream started while locked");
        }catch(Throwable e){problem=e.toString();}
        finally{
            if(app!=null)test.runOnMainSync(()->{
                if(app.service!=null&&app.service.prefs==context.getSharedPreferences(scratch,0))app.service.stop();
                app.finish();
            });
            context.deleteSharedPreferences(scratch);
        }
        result.putString("stream","\n"+(problem==null?"Online playback PASS":problem)+"\n");
        test.finish(problem==null?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
