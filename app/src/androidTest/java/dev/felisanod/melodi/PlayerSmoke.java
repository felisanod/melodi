package dev.felisanod.melodi;

import android.app.*;
import android.content.*;
import android.os.*;

/** Standalone, opt-in connected test. Uses a non-musical clip and synthetic cues. */
public final class PlayerSmoke extends Instrumentation {
    private MainActivity app;
    private volatile String failure;
    private volatile boolean playing,paused,seeked,queried;
    private int settled;
    private final String scratch="smoke-"+System.nanoTime();
    private static final String KEY="yt:jNQXAC9IVRw";

    private boolean background,online,radio;
    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        radio=args!=null&&"true".equals(args.getString("radio"));
        online=args!=null&&"true".equals(args.getString("online"));
        background=args!=null&&"true".equals(args.getString("background"));
        start();
    }

    @Override public void onStart(){
        if(radio){new BackgroundCheck(this).radio();return;}
        if(online){new BackgroundCheck(this).stream();return;}
        if(background){new BackgroundCheck(this).run();return;}
        Bundle result=new Bundle();
        try{
            app=(MainActivity)startActivitySync(new Intent(getTargetContext(),MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            runOnMainSync(()->{
                // Isolate all test data before invoking any player actions.
                app.prefs=app.getSharedPreferences(scratch,Context.MODE_PRIVATE);
                app.library.clear();app.queue.clear();app.history.clear();
                app.remember(KEY,"Player timing test\nSong • Fixture Artist • Test");
                app.lyricSource=url->{
                    if(!url.equals("https://lrclib.net/api/search?track_name=Player+timing+test&artist_name=Fixture+Artist"))
                        throw new java.io.IOException("Unexpected metadata");
                    queried=true;
                    return new org.json.JSONArray().put(new org.json.JSONObject()
                        .put("trackName","Player timing test").put("artistName","Fixture Artist")
                        .put("duration",19).put("syncedLyrics","[00:00.00]First cue\n[00:01.00]Second cue\n[00:07.00]Third cue")).toString();
                };
                app.play(KEY);
            });
            for(int i=0;i<85&&!seeked&&failure==null;i++){
                SystemClock.sleep(500);
                runOnMainSync(()->{
                    if(app.videoFailed||app.video==null){failure="Player unavailable "+app.now.status.getText();return;}
                    if(!playing&&app.video.state==1&&app.position>=1100&&app.position<7000){
                        if(!queried||!"LRCLIB".equals(app.lyricStatus)||!"Second cue".contentEquals(app.lyrics.getText())){failure="Wrong active line";return;}
                        playing=true;app.toggle.performClick();
                    }else if(playing&&!paused&&app.video.state==2){
                        paused=true;
                        app.now.list.performItemClick(null,2,2);
                    }else if(paused&&app.video.state==2&&app.position>=7000&&"Third cue".contentEquals(app.lyrics.getText())){
                        seeked=++settled>=3;
                    }
                });
            }
            runOnMainSync(()->{
                result.putString("state",app.video==null?"none":Integer.toString(app.video.state));
                result.putString("progress",app.position+"/"+app.duration);
                result.putString("player",app.now.status.getText().toString());
                app.now.back();
                if(app.video!=null||app.now.shown())failure="Player teardown";
            });
            if(!seeked&&failure==null)failure="Timed out";
        }catch(Throwable ex){failure=ex.toString();}
        finally{
            if(app!=null)runOnMainSync(()->app.finish());
            getTargetContext().deleteSharedPreferences(scratch);
        }
        result.putString("stream","\nAutomatic query "+queried+", playback "+playing+", pause "+paused+", lyric seek "+seeked+
            ", state "+result.getString("state")+", position "+result.getString("progress")+
            ", status "+result.getString("player")+"\n"+(failure==null?"PASS":failure)+"\n");
        finish(failure==null?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
