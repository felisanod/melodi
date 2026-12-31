package dev.felisanod.melodi;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.media.*;
import android.media.session.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.function.Supplier;

/** Owns the live connection and media controls even after the activity is destroyed. */
public final class PlaybackService extends Service {
    static final String TUNE="dev.felisanod.melodi.TUNE";
    private static final String CHANNEL="listening";
    private static final int NOTICE=32;
    private static final AudioAttributes MUSIC=new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    enum State { IDLE, CONNECTING, PLAYING, RETRYING, PAUSED, UNAVAILABLE }
    final class Connection extends Binder { PlaybackService service(){return PlaybackService.this;} }
    @Override public IBinder onBind(Intent intent){return new Connection();}

    private RadioStore store;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> titleTask;
    private MediaSession session;
    private Bitmap artwork;
    private AudioManager manager;
    private AudioFocusRequest focus;
    private PendingIntent open;
    private MediaPlayer engine;
    private int generation,retries;
    private boolean registered,resumeOnGain,ducked;
    private String song="";
    private long sleepAt;
    RadioStation station;
    State state=State.IDLE;
    Runnable listener;
    Supplier<MediaPlayer> playerFactory=MediaPlayer::new;
    boolean fetchMetadata=true;
    private final Runnable timeout=this::fail;
    private final Runnable retry=this::connect;
    private final Runnable poll=this::updateTitle;
    private final Runnable expire=this::stop;
    private final Runnable sleep=this::stop;
    private final Runnable stable=()->retries=0;
    private final BroadcastReceiver unplugged=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            if(AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) pause(false);
        }
    };
    MediaController controller(){return session.getController();}
    boolean active(){return state==State.PLAYING||state==State.CONNECTING||state==State.RETRYING;}
    int position(){return state==State.PLAYING?engine.getCurrentPosition():0;}
    int remaining(){
        return sleepAt==0?0:(int)Math.max(0,(sleepAt-SystemClock.elapsedRealtime()+59999)/60000);
    }
    String status(){
        switch(state){
            case PLAYING: return song.isEmpty()?station.description(store.sw):song;
            case CONNECTING: return store.t("Connecting…","Inaunganisha…");
            case RETRYING: return store.t("Reconnecting…","Inaunganisha tena…");
            case UNAVAILABLE: return store.t("Unavailable · Tap play to retry","Hakipatikani · Bonyeza kucheza tena");
            case PAUSED: return store.t("Paused · Resume live","Imesitishwa · Endelea moja kwa moja");
            default: return "";
        }
    }
    @Override public void onCreate(){
        super.onCreate();
        store=RadioStore.get(this);
        artwork=radioArtwork();
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Radio",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
        manager=getSystemService(AudioManager.class);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(MUSIC).setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(this::onFocusChange,main).build();
        open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        session=new MediaSession(this,"Melodi Radio");
        session.setSessionActivity(open);
        session.setPlaybackToLocal(MUSIC);
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){resume();}
            @Override public void onPause(){pause(false);}
            @Override public void onStop(){stop();}
            @Override public void onSkipToNext(){skip(1);}
            @Override public void onSkipToPrevious(){skip(-1);}
        },main);
    }
    private Bitmap radioArtwork(){
        // Media controls use square artwork without the launcher's outer 18dp mask margin.
        int size=256,inset=size/4;
        Bitmap bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);
        canvas.drawColor(getColor(R.color.radio_background));
        Drawable wave=getDrawable(R.drawable.radio_wave);
        wave.setBounds(-inset,-inset,size+inset,size+inset);
        wave.draw(canvas);
        return bitmap;
    }
    void onFocusChange(int change){
        switch(change){
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK:
                // Android normally ducks media itself. Some devices delegate it to the player.
                if(state==State.PLAYING&&!ducked){
                    engine.setVolume(0.35f,0.35f);
                    ducked=true;
                }
                break;
            case AudioManager.AUDIOFOCUS_GAIN:
                if(ducked){
                    engine.setVolume(1f,1f);
                    ducked=false;
                }
                if(resumeOnGain)resume();
                break;
            case AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                if(active())pause(true);
                break;
            case AudioManager.AUDIOFOCUS_LOSS:
                pause(false);
                break;
        }
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        String action=intent==null?"":intent.getAction();
        if(TUNE.equals(action)){
            RadioStation s=store.directory.get(intent.getStringExtra("id"));
            if(s!=null) tune(s); else stop();
        }else if(station==null||state==State.UNAVAILABLE) stop();
        else if("toggle".equals(action)) toggle();
        else if("prev".equals(action)) skip(-1);
        else if("next".equals(action)) skip(1);
        else if("stop".equals(action)) stop();
        return START_NOT_STICKY;
    }
    private void tune(RadioStation s){
        station=s;
        retries=0;
        if(!registered){
            IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if(Build.VERSION.SDK_INT>=33) registerReceiver(unplugged,filter,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(unplugged,filter);
            registered=true;
        }
        session.setActive(true);
        connect();
    }
    void skip(int direction){
        if(station==null||store.queue.size()<2) return;
        String id=Directory.adjacent(store.queue,station.id,direction);
        RadioStation next=store.directory.get(id);
        if(next!=null) tune(next);
    }
    private void connect(){
        closeEngine();
        state=State.CONNECTING;
        resumeOnGain=false;
        song="";
        publish();
        try{
            MediaPlayer p=playerFactory.get();
            engine=p;
            p.setAudioAttributes(MUSIC);
            p.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
            p.setOnPreparedListener(media->{
                if(media!=engine) return;
                main.removeCallbacks(timeout);
                if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
                    pause(false);return;
                }
                try{media.start();}catch(RuntimeException e){fail();return;}
                state=State.PLAYING;
                store.remember(station.id);
                publish();
                main.postDelayed(stable,60000);
                updateTitle();
            });
            p.setOnErrorListener((media,a,b)->{if(media==engine)fail();return true;});
            p.setOnCompletionListener(media->{if(media==engine)fail();});
            main.postDelayed(timeout,20000);
            p.setDataSource(station.stream);
            p.prepareAsync();
        }catch(IOException|RuntimeException e){fail();}
    }
    private void fail(){
        closeEngine();
        if(retries++<2){
            state=State.RETRYING;
            publish();
            main.postDelayed(retry,1500L*retries);
        }else finishSession(State.UNAVAILABLE);
    }
    void toggle(){if(active())pause(false);else resume();}
    private void resume(){
        if(state==State.PAUSED&&station!=null) tune(station);
    }
    private void pause(boolean temporary){
        if(!active()&&state!=State.PAUSED) return;
        // Closing the connection avoids buffering a paused broadcast and using mobile data.
        closeEngine();
        state=State.PAUSED;
        resumeOnGain=temporary;
        if(!temporary) manager.abandonAudioFocusRequest(focus);
        main.postDelayed(expire,15*60000L);
        publish();
    }
    void setTimer(int minutes){
        main.removeCallbacks(sleep);
        sleepAt=0;
        if(minutes>0&&station!=null&&state!=State.UNAVAILABLE){
            sleepAt=SystemClock.elapsedRealtime()+minutes*60000L;
            main.postDelayed(sleep,minutes*60000L);
        }
        notifyUi();
    }
    private void updateTitle(){
        if(!fetchMetadata||station==null||station.metadata.isEmpty()||state!=State.PLAYING) return;
        int stamp=generation;
        RadioStation current=station;
        titleTask=worker.submit(()->{
            String value;
            try{value=current.currentSong();}catch(Exception e){value="";}
            String result=value;
            main.post(()->{
                if(stamp!=generation||state!=State.PLAYING) return;
                if(!song.equals(result)){song=result;publish();}
                main.postDelayed(poll,45000);
            });
        });
    }
    private PendingIntent command(String verb){
        return PendingIntent.getService(this,0,new Intent(this,PlaybackService.class).setAction(verb),PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification.Action action(int icon,String label,String verb){
        return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,icon),label,command(verb)).build();
    }
    void publish(){
        if(station==null||state==State.UNAVAILABLE) return;
        boolean playing=state==State.PLAYING,canSkip=store.queue.size()>1;
        long actions=PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_STOP;
        if(canSkip) actions|=PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        int code=playing?PlaybackState.STATE_PLAYING:active()?PlaybackState.STATE_BUFFERING:PlaybackState.STATE_PAUSED;
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,station.name)
            .putBitmap(MediaMetadata.METADATA_KEY_ART,artwork)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,status()).putLong(MediaMetadata.METADATA_KEY_DURATION,-1).build());
        session.setPlaybackState(new PlaybackState.Builder().setActions(actions)
            .setState(code,PlaybackState.PLAYBACK_POSITION_UNKNOWN,playing?1:0).build());
        Notification.Builder n=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(R.drawable.ic_radio_status).setLargeIcon(artwork).setColor(0xff008477)
            .setContentTitle(station.name).setContentText(status())
            .setCategory(Notification.CATEGORY_TRANSPORT).setOnlyAlertOnce(true).setShowWhen(false)
            .setOngoing(active()).setContentIntent(open).setDeleteIntent(command("stop"))
            .setVisibility(Notification.VISIBILITY_PUBLIC);
        if(canSkip)n.addAction(action(android.R.drawable.ic_media_previous,store.t("Previous","Iliyopita"),"prev"));
        n.addAction(action(active()?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,
            active()?store.t("Pause","Sitisha"):store.t("Play","Cheza"),"toggle"));
        if(canSkip)n.addAction(action(android.R.drawable.ic_media_next,store.t("Next","Inayofuata"),"next"));
        n.addAction(action(android.R.drawable.ic_menu_close_clear_cancel,store.t("Stop","Simamisha"),"stop"));
        n.setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())
            .setShowActionsInCompactView(canSkip?new int[]{0,1,2}:new int[]{0,1}));
        if(Build.VERSION.SDK_INT>=29)startForeground(NOTICE,n.build(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NOTICE,n.build());
        notifyUi();
    }
    private void notifyUi(){if(listener!=null)listener.run();}
    private void closeEngine(){
        generation++;
        ducked=false;
        for(Runnable job:new Runnable[]{timeout,retry,poll,stable,expire})main.removeCallbacks(job);
        if(titleTask!=null){titleTask.cancel(true);titleTask=null;}
        if(engine!=null){engine.release();engine=null;}
    }
    private void finishSession(State end){
        closeEngine();
        resumeOnGain=false;
        main.removeCallbacks(sleep);sleepAt=0;
        state=end;
        if(end==State.IDLE) station=null;
        manager.abandonAudioFocusRequest(focus);
        if(registered){unregisterReceiver(unplugged);registered=false;}
        session.setActive(false);
        session.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED,0,0).build());
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
        notifyUi();
    }
    void stop(){finishSession(State.IDLE);}
    @Override public void onDestroy(){
        listener=null;closeEngine();main.removeCallbacksAndMessages(null);
        manager.abandonAudioFocusRequest(focus);
        if(registered)unregisterReceiver(unplugged);
        worker.shutdownNow();session.release();
        super.onDestroy();
    }
}
