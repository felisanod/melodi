package dev.felisanod.melodi;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONArray;

/** Owns the native audio session independently of the activity and its WebView. */
public final class PlaybackService extends Service {
    private static final int NOTICE=32;
    private static final String CHANNEL="listening";
    static final String PLAY_TRACK="dev.felisanod.melodi.PLAY_TRACK";
    private static final AudioAttributes MUSIC=new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();

    interface Listener {
        void audioChanged();
        boolean canDisplayVideo();
        void displayVideo(String key);
    }
    final class Connection extends Binder {
        PlaybackService service(){return PlaybackService.this;}
    }
    @Override public IBinder onBind(Intent intent){return new Connection();}
    Listener listener;
    SharedPreferences prefs;
    private final Handler main=new Handler(Looper.getMainLooper());
    private MediaPlayer engine;
    private MediaSession session;
    private PendingIntent open;
    private NotificationManager notifications;
    private AudioManager manager;
    private AudioFocusRequest focus;
    private boolean resumeAfterFocus,registered,started,recorded;
    private final Runnable idleStop=this::stop;
    private final Runnable timer=()->{
        prefs.edit().remove("sleepUntil").apply();
        stop();
    };
    private final BroadcastReceiver unplugged=new BroadcastReceiver(){
        @Override public void onReceive(Context app,Intent intent){
            if(AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction()))pause(false);
        }
    };
    String track="";
    boolean prepared;
    private float speed=1;
    float volume=1;
    private boolean backupTried;
    private int failures;
    private final ExecutorService metadataWorker=Executors.newSingleThreadExecutor();
    private int generation;
    private int reconnects;
    private boolean pausedLive;
    private final Runnable timeout=()->{if(started&&!prepared&&!pausedLive)fail();};
    private final Runnable reconnect=()->{
        if(started&&!pausedLive&&RadioStation.isRadio(track))prepare(track,source(prefs,track));
    };
    private final Runnable pollTitle=this::fetchTitle;
    String broadcast(){return subtitle;}
    boolean pausedLive(){return pausedLive;}
    java.util.function.Supplier<MediaPlayer> playerFactory=MediaPlayer::new;
    private void fetchTitle(){
        RadioStation station=RadioStation.get(track);
        if(station==null||station.metadata.isEmpty()||!playing())return;
        int stamp=generation;
        metadataWorker.execute(()->{
            String name;
            try{name=station.currentSong();}catch(Exception ignore){name="";}
            String next=name.isEmpty()?station.detail:name;
            main.post(()->{
                if(generation!=stamp||!playing())return;
                if(!next.equals(subtitle)){subtitle=next;publish();}
                main.postDelayed(pollTitle,45000);
            });
        });
    }
    private String title="",subtitle="";
    private int duration;
    MediaController controller(){return session.getController();}
    int duration(){return duration;}
    int position(){return prepared?Math.max(0,engine.getCurrentPosition()):0;}
    boolean playing(){return prepared&&engine.isPlaying();}

    static File offline(Context app,String id){
        return new File(app.getFilesDir(),UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8))+".audio");
    }
    static String source(SharedPreferences prefs,String key){
        RadioStation station=RadioStation.get(key);
        if(station!=null)return station.stream;
        String source=YoutubeId.valid(key)?prefs.getString("copy:"+key,""):key;
        if(source.startsWith("content://"))return source;
        if(!source.startsWith("https://"))return "";
        String host=Uri.parse(source).getHost();
        if(host==null)return "";
        host=host.toLowerCase(Locale.ROOT);
        for(String blocked:new String[]{"youtube.com","youtu.be","googlevideo.com","youtube-nocookie.com"}){
            if(host.equals(blocked)||host.endsWith("."+blocked))return "";
        }
        return source;
    }

    @Override public void onCreate(){
        super.onCreate();
        prefs=getSharedPreferences("melodi",MODE_PRIVATE);
        notifications=getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,"Playback",NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        notifications.createNotificationChannel(channel);
        manager=getSystemService(AudioManager.class);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(MUSIC).setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(change->{
                if(change==AudioManager.AUDIOFOCUS_GAIN&&resumeAfterFocus)resume();
                else if(change==AudioManager.AUDIOFOCUS_LOSS)pause(false);
                else if(change<0&&playing())pause(true);
            },main).build();
        open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        session=new MediaSession(this,"Melodi");
        session.setSessionActivity(open);
        session.setPlaybackToLocal(MUSIC);
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){resume();}
            @Override public void onPause(){pause(false);}
            @Override public void onStop(){stop();}
            @Override public void onSeekTo(long ms){seek((int)Math.min(Integer.MAX_VALUE,ms));}
            @Override public void onSkipToNext(){skip(1,true);}
            @Override public void onSkipToPrevious(){skip(-1,true);}
        },main);
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){stop();return START_NOT_STICKY;}
        String action=intent.getAction();
        if(PLAY_TRACK.equals(action)){
            String id=intent.getStringExtra("id");
            if(id!=null){failures=0;load(id);}
        }else if(!started)stopSelf(startId);
        else if("toggle".equals(action))toggle();
        else if("next".equals(action))skip(1,true);
        else if("prev".equals(action))skip(-1,true);
        else if("stop".equals(action))stop();
        return START_NOT_STICKY;
    }

    private void load(String key){
        reconnects=0;backupTried=false;
        prepare(key,source(prefs,key));
    }
    private void prepare(String key,String src){
        boolean continuing=(pausedLive||reconnects>0)&&key.equals(track)&&recorded;
        releaseEngine();pausedLive=false;recorded=continuing;
        track=key;
        RadioStation station=RadioStation.get(key);
        String description=YoutubeId.valid(key)?prefs.getString("desc"+key,prefs.getString(key,"YouTube")):"Audio";
        title=prefs.getString("name"+key,description.split("\n",2)[0]);
        subtitle=YoutubeId.valid(key)?"Linked audio":src.startsWith("content:")?"On device":"Stream";
        if(offline(this,src).isFile())subtitle="Downloaded";
        if(prefs.contains("artist:"+key))subtitle=prefs.getString("artist:"+key,subtitle);
        if(station!=null){
            title=station.name;subtitle=station.detail;
            main.postDelayed(timeout,25000);
        }
        session.setActive(true);
        started=true;
        publish();
        reschedule();
        if(!registered){
            IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if(Build.VERSION.SDK_INT>=33)registerReceiver(unplugged,filter,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(unplugged,filter);
            registered=true;
        }
        try{
            if(src.isEmpty())throw new IOException();
            MediaPlayer p=playerFactory.get();
            engine=p;
            p.setAudioAttributes(MUSIC);
            p.setVolume(volume,volume);
            p.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
            p.setOnPreparedListener(media->{
                if(media!=engine)return;
                main.removeCallbacks(timeout);
                prepared=true;duration=station==null?media.getDuration():-1;
                resume();
            });
            p.setOnSeekCompleteListener(media->{if(media==engine&&prepared)publish();});
            p.setOnCompletionListener(media->{
                if(media!=engine)return;
                if(station!=null){fail();return;}
                if(prefs.getBoolean("repeat",false)){seek(0);resume();}
                else if(prefs.getBoolean("auto",true))skip(1,false);
                else stop();
            });
            p.setOnErrorListener((media,a,b)->{if(engine==media)fail();return true;});
            File file=offline(this,src);
            if(station==null&&file.isFile())p.setDataSource(file.getAbsolutePath());
            else if(src.startsWith("https://"))p.setDataSource(Streams.checked(src).toString());
            else p.setDataSource(this,Uri.parse(src));
            p.prepareAsync();
        }catch(IOException|RuntimeException ex){fail();}
    }

    private ArrayList<String> read(String field){
        ArrayList<String> items=new ArrayList<>();
        try{
            JSONArray array=new JSONArray(prefs.getString(field,"[]"));
            for(int i=0;i<array.length();i++)items.add(array.getString(i));
        }catch(org.json.JSONException ignored){}
        return items;
    }
    private void skip(int direction,boolean wrap){
        if(!started)return;
        boolean allowVideo=!wrap&&listener!=null&&listener.canDisplayVideo();
        String id=AudioQueue.next(read("queue"),track,direction,wrap,key->
            !source(prefs,key).isEmpty()||(allowVideo&&YoutubeId.valid(key)));
        if(id==null)stop();
        else if(source(prefs,id).isEmpty()){
            Listener screen=listener;stop();screen.displayVideo(id);
        }else load(id);
    }
    private void fail(){
        if(RadioStation.isRadio(track)){
            if(reconnects++<1){
                boolean counted=recorded;
                releaseEngine();recorded=counted;
                subtitle="Reconnecting…";
                publish();
                main.postDelayed(reconnect,1800);
            }else{
                stop();
                Toast.makeText(this,"Station unavailable. Try another station.",Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if(!prepared&&OnlineMusic.trusted(track)&&prefs.contains("artist:"+track)){
            String alt=prefs.getString("backup:"+track,"");
            if(!backupTried&&OnlineMusic.trusted(alt)&&alt.startsWith("https://archive.org/download/freepd/")){
                backupTried=true;prepare(track,alt);return;
            }
            if(++failures<3&&prefs.getBoolean("auto",true)){
                String next=AudioQueue.next(read("queue"),track,1,false,
                    key->prefs.contains("artist:"+key)&&OnlineMusic.trusted(key));
                if(next!=null){load(next);return;}
            }
        }
        stop();
        Toast.makeText(this,"Audio unavailable. Check the file or stream.",Toast.LENGTH_SHORT).show();
    }
    void reschedule(){
        main.removeCallbacks(timer);
        long at=prefs.getLong("sleepUntil",0);
        if(started&&at>0)main.postDelayed(timer,Math.max(0,at-System.currentTimeMillis()));
    }
    void toggle(){
        if(playing()||(RadioStation.isRadio(track)&&!pausedLive&&!prepared))pause(false);
        else resume();
    }
    private void resume(){
        if(pausedLive){
            load(track);
            return;
        }
        if(!prepared)return;
        resumeAfterFocus=false;
        main.removeCallbacks(idleStop);
        if(manager.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            pause(false);return;
        }
        try{
            engine.start();failures=0;
            if(!recorded){
                recorded=true;
                ArrayList<String> history=read("history");
                history.remove(track);history.add(0,track);
                prefs.edit().putInt("plays"+track,prefs.getInt("plays"+track,0)+1)
                    .putString("history",new JSONArray(history).toString()).apply();
            }
            applySpeed();
            if(RadioStation.isRadio(track))fetchTitle();
        }catch(RuntimeException e){fail();}
    }
    void applySpeed(){
        if(!started)return;
        if(!playing()||RadioStation.isRadio(track)){publish();return;}
        speed=prefs.getFloat("speed",1);
        try{engine.setPlaybackParams(engine.getPlaybackParams().setSpeed(speed));}
        catch(RuntimeException ex){speed=1;}
        publish();
    }
    private void pause(boolean transientLoss){
        if(RadioStation.isRadio(track)){
            // Reopen at the live edge. Do not buffer or record a paused broadcast.
            generation++;pausedLive=true;prepared=false;duration=-1;
            main.removeCallbacks(pollTitle);main.removeCallbacks(timeout);main.removeCallbacks(reconnect);
            if(engine!=null){engine.release();engine=null;}
            subtitle="Paused · Resume live";
        }else if(!prepared)return;
        resumeAfterFocus=transientLoss;
        if(playing())engine.pause();
        if(!transientLoss)manager.abandonAudioFocusRequest(focus);
        main.removeCallbacks(idleStop);
        main.postDelayed(idleStop,15*60*1000L);
        publish();
    }
    void seek(int ms){
        if(prepared&&duration>0)engine.seekTo(Math.max(0,Math.min(ms,duration)),MediaPlayer.SEEK_CLOSEST);
    }

    private PendingIntent command(String verb){
        return PendingIntent.getService(this,0,new Intent(this,PlaybackService.class).setAction(verb),PendingIntent.FLAG_IMMUTABLE);
    }
    private Notification.Action action(int icon,String label,String verb){
        return new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,icon),label,command(verb)).build();
    }
    private void publish(){
        boolean active=playing();
        long actions=PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|
            PlaybackState.ACTION_STOP|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        if(duration>0)actions|=PlaybackState.ACTION_SEEK_TO;
        int state=pausedLive?PlaybackState.STATE_PAUSED:!prepared?PlaybackState.STATE_BUFFERING:active?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED;
        session.setMetadata(new MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE,title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,subtitle)
            .putLong(MediaMetadata.METADATA_KEY_DURATION,duration).build());
        session.setPlaybackState(new PlaybackState.Builder().setActions(actions)
            .setState(state,position(),active?speed:0).build());
        Notification n=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play).setColor(Color.rgb(229,55,55))
            .setContentTitle(title).setContentText(prepared||pausedLive?subtitle:"Loading audio…")
            .setCategory(Notification.CATEGORY_TRANSPORT).setOnlyAlertOnce(true).setShowWhen(false)
            .setOngoing(active||(!prepared&&!pausedLive)).setContentIntent(open).setDeleteIntent(command("stop"))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(android.R.drawable.ic_media_previous,"Previous","prev"))
            .addAction(action(active?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,active?"Pause":"Play","toggle"))
            .addAction(action(android.R.drawable.ic_media_next,"Next","next"))
            .addAction(action(android.R.drawable.ic_menu_close_clear_cancel,"Stop","stop"))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2))
            .build();
        if(Build.VERSION.SDK_INT>=29)startForeground(NOTICE,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        else startForeground(NOTICE,n);
        if(listener!=null)listener.audioChanged();
    }
    private void releaseEngine(){
        generation++;
        main.removeCallbacks(pollTitle);main.removeCallbacks(timeout);main.removeCallbacks(reconnect);
        main.removeCallbacks(idleStop);
        prepared=false;resumeAfterFocus=false;recorded=false;duration=0;speed=1;
        if(engine!=null){engine.release();engine=null;}
        manager.abandonAudioFocusRequest(focus);
    }
    void stop(){
        releaseEngine();
        main.removeCallbacks(timer);
        track="";started=false;pausedLive=false;
        if(registered){unregisterReceiver(unplugged);registered=false;}
        session.setActive(false);
        session.setPlaybackState(new PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED,0,0).build());
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
        if(listener!=null)listener.audioChanged();
    }
    @Override public void onDestroy(){
        listener=null;releaseEngine();main.removeCallbacksAndMessages(null);
        if(registered)unregisterReceiver(unplugged);
        metadataWorker.shutdownNow();session.release();
        super.onDestroy();
    }
}
