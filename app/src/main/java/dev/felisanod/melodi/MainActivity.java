package dev.felisanod.melodi;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

@SuppressWarnings("deprecation")
public class MainActivity extends Activity implements PlaybackService.Listener {
    int BG=0xff101012, PANEL=0xff232327, RED=0xffff5c57, WHITE=-1, MUTED=0xffbcbcc5;
    final ArrayList<String> library=new ArrayList<>(), queue=new ArrayList<>(), history=new ArrayList<>();
    final Handler handler=new Handler(Looper.getMainLooper());
    SharedPreferences prefs;
    LinearLayout root, rows, browser, libraryPage;
    ListenPanel listen;
    RadioPanel stations;
    TextView loopButton;
    NowPlaying now;
    EmbeddedPlayer video;
    boolean videoFailed, videoStarted, foreground;
    int position, duration, lyricOffset, lyricGeneration;
    String lyricStatus="Lyrics", videoMessage="";
    Lyrics.Source lyricSource=Streams::text;
    final android.util.LruCache<String,TreeMap<Integer,String>> lyricCache=new android.util.LruCache<>(12);
    TextView title, toggle, clock, lyrics, mode;
    SeekBar seek;
    EditText search;
    PlaybackService service;
    boolean bound, nativeSelected;
    String linkTarget;
    boolean ready, repeat;
    String current="", tab="Library";
    TreeMap<Integer,String> lines=new TreeMap<>();
    private final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName name,IBinder binder){
            service=((PlaybackService.Connection)binder).service();
            service.listener=MainActivity.this;
            if(!service.track.isEmpty()||nativeSelected)audioChanged();
        }
        public void onServiceDisconnected(ComponentName name){
            service=null;ready=false;
            if(nativeSelected)toggle.setText("Play");
        }
    };
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean vertical){
        LinearLayout b=new LinearLayout(this);
        b.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.CENTER_VERTICAL);
        return b;
    }
    void surface(View v,int color){
        GradientDrawable d=new GradientDrawable();
        d.setCornerRadius(dp(16)); d.setColor(color); v.setBackground(d);
    }
    TextView label(LinearLayout parent,String s,int size,int color,boolean stretch){
        TextView v=new TextView(this);
        v.setText(s); v.setTextSize(size); v.setTextColor(color);
        v.setSingleLine(); v.setEllipsize(TextUtils.TruncateAt.END);
        v.setPadding(dp(4),dp(6),dp(4),dp(6));
        if(size>=18)v.setTypeface(Typeface.DEFAULT_BOLD);
        parent.addView(v,new LinearLayout.LayoutParams(stretch?0:-2,-2,stretch?1:0));
        return v;
    }
    TextView action(LinearLayout p,String s,View.OnClickListener f){
        TextView v=label(p,s,14,WHITE,true);
        v.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,2); v.setGravity(Gravity.CENTER); v.setMinHeight(dp(48)); v.setOnClickListener(f);
        v.setFocusable(true); return v;
    }
    void read(String key,List<String> list){
        try{
            JSONArray a=new JSONArray(prefs.getString(key,"[]"));
            for(int i=0;i<a.length();i++)list.add(a.getString(i));
        }catch(Exception ignored){}
    }
    void save(){
        prefs.edit().putString("songs",new JSONArray(library).toString())
            .putString("queue",new JSONArray(queue).toString())
            .putString("history",new JSONArray(history).toString()).apply();
    }
    public void onCreate(Bundle state){
        super.onCreate(state);
        prefs=getSharedPreferences("melodi",MODE_PRIVATE);
        if(prefs.getBoolean("light",false)){
            BG=0xfffaf8f8; PANEL=0xffeee8e8; WHITE=0xff181519; MUTED=0xff585258; RED=0xffbc2728;
        }
        read("songs",library); read("queue",queue); read("history",history);
        // Saved YouTube links from 1.1 also appear in the native library.
        for(String key:prefs.getAll().keySet())if(YoutubeId.valid(key)&&!library.contains(key))library.add(key);
        repeat=prefs.getBoolean("repeat",false);
        if(state!=null){
            linkTarget=state.getString("linkTarget");
            lyricTarget=state.getString("lyricTarget");
        }
        if(prefs.getLong("sleepUntil",0)<=System.currentTimeMillis())prefs.edit().remove("sleepUntil").apply();
        boolean wide=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        root=box(!wide); root.setBackgroundColor(BG);root.setPadding(dp(12),dp(8),dp(12),dp(8));
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(12)+i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop()+dp(8),
                dp(12)+i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom()+dp(8));
            return i;
        });
        setContentView(root);
        LinearLayout content=box(true);
        root.addView(content,wide?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
        browser=box(true);
        content.addView(browser,new LinearLayout.LayoutParams(-1,0,1));
        now=new NowPlaying(this,root,content,wide);
        libraryPage=box(true);browser.addView(libraryPage,-1,-1);
        listen=new ListenPanel(this);
        stations=new RadioPanel(this);
        LinearLayout header=box(false); libraryPage.addView(header);
        ImageView icon=new ImageView(this); icon.setImageResource(getApplicationInfo().icon);
        header.addView(icon,dp(38),dp(38));
        label(header,"Melodi",26,WHITE,true);
        TextView live=action(header,"Live radio",v->stations.open());
        live.setTypeface(Typeface.DEFAULT_BOLD);surface(live,RED);live.setTextColor(BG);
        action(header,"＋ Add music",v->pick(false));
        LinearLayout links=box(false); libraryPage.addView(links);
        TextView online=action(links,"♫ Listen",v->listen.open());
        online.setTextColor(RED);online.setTypeface(Typeface.DEFAULT_BOLD);
        action(links,"YouTube",v->explore());
        action(links,"Playlists",v->playlists(null));
        action(links,"Settings",v->settings());
        search=new EditText(this); search.setTextColor(WHITE); search.setHintTextColor(MUTED); search.setSingleLine(); search.setHint("Search your music");
        search.setTextSize(16); search.setPadding(dp(16),0,dp(16),0);
        surface(search,PANEL);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(48));
        sp.setMargins(0,dp(12),0,dp(4)); libraryPage.addView(search,sp);
        LinearLayout tabs=box(false); libraryPage.addView(tabs);
        for(String t:new String[]{"Library","Liked","Recent","Queue"}){
            action(tabs,t,v->{tab=t; render();});
        }
        mode=label(libraryPage,"",13,RED,false);
        ScrollView scroll=new ScrollView(this);
        rows=box(true); scroll.addView(rows);
        libraryPage.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout card=box(true); surface(card,PANEL); card.setPadding(dp(6),dp(6),dp(6),dp(6));
        content.addView(card);
        title=label(card,"Nothing playing",18,WHITE,false);
        lyrics=label(card,"Choose a track to see lyrics",14,MUTED,false);
        lyrics.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        title.setOnClickListener(v->{if(RadioStation.isRadio(current)){stations.open();return;}if(!current.isEmpty())now.open(video!=null||videoFailed);});
        lyrics.setOnClickListener(v->{
            if(RadioStation.isRadio(current)){stations.open();return;}
            if(current.isEmpty())return;
            if(!now.shown()&&!lines.isEmpty())now.open(video!=null||videoFailed);
            else lyricOptions();
        });
        LinearLayout progress=box(false); card.addView(progress);
        seek=new SeekBar(this); seek.setProgressTintList(ColorStateList.valueOf(RED));
        seek.setThumbTintList(ColorStateList.valueOf(RED));
        progress.addView(seek,new LinearLayout.LayoutParams(0,dp(36),1));
        clock=label(progress,"0:00 / 0:00",12,MUTED,false);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int value,boolean user){
                if(user&&video==null&&ready)seekTo(value);
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){if(video!=null)seekTo(b.getProgress());}
        });
        LinearLayout controls=box(false); card.addView(controls);
        action(controls,"Shuffle",v->{Collections.shuffle(queue); save(); render(); if(!queue.isEmpty())play(queue.get(0));});
        action(controls,"Prev",v->step(-1));
        toggle=action(controls,"Play",v->{
            if(videoFailed)play(current);
            else if(video!=null)video.toggle();
            else if(service!=null&&!service.track.isEmpty())service.toggle();
            else if(!current.isEmpty())play(current);
            else step(1);
        });
        surface(toggle,RED); toggle.setTextColor(BG);
        action(controls,"Next",v->step(1));
        loopButton=action(controls,"Loop",v->{
            if(RadioStation.isRadio(current)){
                release();current="";resetProgress();title.setText("Nothing playing");
                updateLoopButton();render();return;
            }
            repeat=!repeat;prefs.edit().putBoolean("repeat",repeat).apply();
            ((TextView)v).setTextColor(repeat?RED:WHITE);
        });updateLoopButton();
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){render();}
        });
        render();
        bound=bindService(new Intent(this,PlaybackService.class),connection,BIND_AUTO_CREATE);
        scheduleVideoTimer();
    }
    void updateLoopButton(){
        boolean live=RadioStation.isRadio(current);
        loopButton.setText(live?"Stop":"Loop");
        loopButton.setTextColor(live||repeat?RED:WHITE);
    }
    String description(String id){return prefs.getString("desc"+id,prefs.getString(id,"YouTube"));}
    String name(String id){
        if(RadioStation.isRadio(id))return RadioStation.get(id).name;
        if(YoutubeId.valid(id))return prefs.getString("name"+id,description(id).split("\n",2)[0]);
        return prefs.getString("name"+id,"Track");
    }
    boolean isCatalog(String id){return prefs.contains("artist:"+id)&&OnlineMusic.trusted(id);}
    void saveCatalog(String id){
        if((isCatalog(id)||RadioStation.isRadio(id))&&!library.contains(id)){library.add(id);save();}
    }
    boolean liked(String id){return prefs.getBoolean("like"+id,false);}
    void render(){
        listen.refresh();stations.refresh();
        rows.removeAllViews();
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        ArrayList<String> source=new ArrayList<>();
        if(tab.startsWith("Mix · "))read(tab,source);
        else source.addAll(tab.equals("Queue")?queue:tab.equals("Recent")?history:library);
        if(tab.equals("Most played"))source.sort((a,b)->Integer.compare(plays(b),plays(a)));
        for(String id:source){
            if((!library.contains(id)&&!YoutubeId.valid(id)&&!isCatalog(id)&&!RadioStation.isRadio(id))||tab.equals("Downloads")&&!offline(id).exists()||
                tab.equals("Most played")&&plays(id)==0||tab.equals("Online")&&!online(id)&&!YoutubeId.valid(id)&&!RadioStation.isRadio(id))continue;
            if(tab.equals("Liked")&&!liked(id)||!name(id).toLowerCase(Locale.ROOT).contains(q))continue;
            LinearLayout row=box(false); rows.addView(row,-1,dp(58));
            TextView song=label(row,(RadioStation.isRadio(id)?"◉ ":YoutubeId.valid(id)?(linked(id)?"♫ ":"▶ "):offline(id).exists()?"↓ ":online(id)?"↗ ":"")+name(id),16,id.equals(current)?RED:WHITE,true);
            song.setOnClickListener(v->play(id));
            song.setOnLongClickListener(v->{options(id);return true;});
            TextView heart=label(row,liked(id)?"♥":"♡",24,liked(id)?RED:MUTED,false);
            heart.setGravity(Gravity.CENTER); heart.setMinWidth(dp(48));
            heart.setContentDescription(liked(id)?"Unlike":"Like");
            heart.setOnClickListener(v->{if(!liked(id))saveCatalog(id);if(YoutubeId.valid(id)&&!liked(id))saveVideo(id,true);prefs.edit().putBoolean("like"+id,!liked(id)).apply();render();});
            TextView more=label(row,"⋮",24,WHITE,false); more.setMinWidth(dp(44));
            more.setGravity(Gravity.CENTER); more.setContentDescription("Track options");
            more.setOnClickListener(v->options(id));
        }
        int count=rows.getChildCount();
        mode.setText(tab+"   /   "+count+(count==1?" track":" tracks"));
        if(count==0){
            label(rows,library.isEmpty()?"Start listening":"No tracks here",22,WHITE,false);
            label(rows,library.isEmpty()?"Tap Listen to stream online music.":"Try another search or collection.",15,MUTED,false);
        }
    }
    void options(String id){
        if(RadioStation.isRadio(id)){
            boolean saved=library.contains(id);
            menu(name(id),new String[]{"Tune in","Browse live radio",saved?"Unsave station":"Save station","Remove from queue"},i->{
                if(i==0)play(id);
                if(i==1)stations.open();
                if(i==2){
                    if(saved){library.remove(id);prefs.edit().remove("like"+id).apply();}
                    else library.add(id);
                }
                if(i==3)queue.remove(id);
                save();render();
            });
            return;
        }
        new AlertDialog.Builder(this).setTitle(name(id)).setItems(new String[]{"Play next","Move to end","Remove from queue","Remove from library","Add to playlist","Remove from this playlist",YoutubeId.valid(id)?"Link or change my audio":"Download / clear offline copy","Find in YouTube Music","Play similar","Rename track"},(d,i)->{
            if(i==4){if(YoutubeId.valid(id))saveVideo(id,true);else saveCatalog(id);playlists(id);return;}
            if(i==5){if(tab.startsWith("Mix · "))editList(tab,id,false);else note("Open a playlist first");return;}
            if(i==6){if(YoutubeId.valid(id))chooseCopy(id);else{saveCatalog(id);download(id);}return;}
            if(i==7){catalog(name(id),name(id),1);return;}
            if(i==8){if(YoutubeId.valid(id))radio(id);else similar(id);return;}
            if(i==9){input("Track name",name(id),n->{prefs.edit().putString("name"+id,n).apply();if(current.equals(id))title.setText(n);render();});return;}
            if(i==0&&id.equals(current)){note("Already playing");return;}
            queue.remove(id);
            if(i==0)queue.add(queue.indexOf(current)+1,id);
            if(i==1)queue.add(id);
            if(i==3){
                unlinkReferences(id);
                library.remove(id); history.remove(id); offline(id).delete();
                for(String key:prefs.getAll().keySet())if(key.startsWith("Mix · "))editList(key,id,false);
                if(id.equals(current)){release(); current=""; title.setText("Nothing playing");resetProgress();}
                prefs.edit().remove("like"+id).remove("name"+id).remove("text"+id).apply();
                if(YoutubeId.valid(id))prefs.edit().remove(id).remove("desc"+id).apply();
                else if(!online(id))try{getContentResolver().releasePersistableUriPermission(Uri.parse(id),1);}catch(Exception ignored){}
            }
            save();render();
        }).show();
    }
    String lyricTarget;
    void pick(boolean lyric){
        lyricTarget=current;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(lyric?"*/*":"audio/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,!lyric);
        startActivityForResult(i,lyric?2:1);
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null)return;
        if(request==5){
            String key=linkTarget;linkTarget=null;
            if(!YoutubeId.valid(key)||data.getData()==null)return;
            try{
                Uri uri=data.getData();
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                String id=uri.toString();
                if(!library.contains(id)){
                    try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                        String label=c!=null&&c.moveToFirst()?c.getString(0):name(key);
                        prefs.edit().putString("name"+id,label).apply();
                    }
                    library.add(id);
                }
                linkCopy(key,id);
            }catch(Exception ex){note("Could not open that audio file");}
            return;
        }
        if(request==3||request==4){backup(request,data.getData());return;}
        if(request==2){
            String id=lyricTarget; Uri uri=data.getData();
            if(id==null||uri==null)return;
            new Thread(()->{
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                    byte[] buf=new byte[4096]; int n;
                    while((n=in.read(buf))!=-1){
                        bytes.write(buf,0,n); if(bytes.size()>262144)throw new IOException();
                    }
                    String s=bytes.toString("UTF-8");
                    TreeMap<Integer,String> parsed=Lyrics.parse(s);
                    if(parsed.isEmpty())throw new IOException();
                    runOnUiThread(()->{
                        prefs.edit().putString("text"+id,s).apply();
                        if(id.equals(current)){lyricGeneration++;setLyrics(parsed,"Imported lyrics");}
                    });
                }catch(Exception e){runOnUiThread(()->note("Choose a timestamped LRC file under 256 KB"));}
            }).start(); return;
        }
        ClipData clip=data.getClipData();
        for(int j=0;j<(clip==null?1:clip.getItemCount());j++){
            Uri uri=clip==null?data.getData():clip.getItemAt(j).getUri();
            if(uri==null||library.contains(uri.toString()))continue;
            try{
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                String id=uri.toString(), title=uri.getLastPathSegment();
                try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(c!=null&&c.moveToFirst())title=c.getString(0);
                }
                prefs.edit().putString("name"+id,title==null?"Track":title.replaceFirst("\\.[^.]+$","")).apply();
                library.add(id);queue.add(id);
            }catch(Exception e){note("Unable to import this file");}
        }
        save();tab="Library";search.setText("");render();
    }
    void note(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void step(int delta){
        if(queue.isEmpty()){note("Add tracks to the queue first");return;}
        int index=queue.indexOf(current);
        play(queue.get(index<0?0:Math.floorMod(index+delta,queue.size())));
    }
    void release(){
        detachPlayer();
        if(service!=null&&!service.track.isEmpty())service.stop();
        setMediaController(null);
    }
    void detachPlayer(){
        ready=false;nativeSelected=false;lyricGeneration++;
        if(video!=null){video.close();video=null;}
        videoFailed=false;videoStarted=false;
        now.hide();toggle.setText("Play");
    }
    void resetProgress(){
        position=0;duration=0;lines=new TreeMap<>();
        seek.setEnabled(false);seek.setProgress(0);clock.setText("0:00 / 0:00");lyrics.setText("Choose a track to see lyrics");
    }
    void selectTrack(String id){
        ready=false;lyricGeneration++;resetProgress();current=id;updateLoopButton();
        toggle.setText("…");
        title.setText((linked(id)?"♫ ":"")+name(id));
        lyricOffset=prefs.getInt("offset"+id,0);
        setLyrics(Lyrics.parse(prefs.getString("text"+id,"")),"Imported lyrics");
        if(lines.isEmpty())setLyrics(lines,"Waiting for playback…");
    }
    void play(String id){
        boolean useVideo=YoutubeId.valid(id)&&!linked(id);
        boolean expanded=now.shown()&&nativeSelected;
        if(useVideo)release();else detachPlayer();
        if(!queue.contains(id))queue.add(id);
        selectTrack(id);
        if(useVideo){playVideo(id);return;}
        nativeSelected=true;
        if(expanded&&!RadioStation.isRadio(id))now.open(false);
        save();
        try{
            startForegroundService(new Intent(this,PlaybackService.class)
                .setAction(PlaybackService.PLAY_TRACK).putExtra("id",id));
        }catch(RuntimeException e){
            nativeSelected=false;toggle.setText("Play");note("Open Melodi to start playback");
        }
    }
    @Override public boolean canDisplayVideo(){
        return foreground&&hasWindowFocus()&&getSystemService(PowerManager.class).isInteractive()
            &&!getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    @Override public void displayVideo(String key){if(canDisplayVideo())play(key);}
    @Override public void audioChanged(){
        if(service==null||video!=null||videoFailed)return;
        if(service.track.isEmpty()){
            setMediaController(null);
            if(nativeSelected){
                nativeSelected=false;ready=false;lyricGeneration++;
                toggle.setText("Play");seek.setEnabled(false);
                if(RadioStation.isRadio(current)){
                    clock.setText("Stopped");lyrics.setText("Tap Play to reconnect");stations.refresh();
                }
            }
            return;
        }
        setMediaController(service.controller());
        if(!current.equals(service.track)||!nativeSelected){
            selectTrack(service.track);
            nativeSelected=true;
        }
        boolean loading=!ready;
        ready=service.prepared;
        toggle.setText(service.pausedLive()?"Play":!ready?"…":service.playing()?"Pause":"Play");
        if(RadioStation.isRadio(current)){
            lyricStatus=ready||service.pausedLive()?service.broadcast():"Connecting to the station…";
            lyrics.setText(lyricStatus);
            clock.setText(service.pausedLive()?"Paused":ready?"● LIVE":"Connecting");
            stations.refresh();
        }
        if(ready){
            updateClock(service.position(),service.duration());
            if(loading){
                history.clear();read("history",history);render();now.refresh();
                findLyrics(false);
            }
        }
    }
    boolean canAdvance(){
        int index=queue.indexOf(current);
        return prefs.getBoolean("auto",true)&&index>=0&&index+1<queue.size();
    }
    void recordPlay(String id){
        prefs.edit().putInt("plays"+id,plays(id)+1).apply();
        history.remove(id);history.add(0,id);save();render();
    }
    String time(int ms){return String.format(Locale.ROOT,"%d:%02d",ms/60000,ms/1000%60);}
    void playVideo(String key){
        now.open(true);
        videoMessage="Connecting to YouTube…";
        now.message(videoMessage);
        save();
        try{
            video=new EmbeddedPlayer(this,now.video,key.substring(3),new EmbeddedPlayer.Listener(){
                int previous=-1;
                public void update(int state,int pos,int total,boolean blocked,String url){
                    if(video==null||!key.equals(current)||videoFailed)return;
                    String shown=YoutubeId.from(url);
                    if(!shown.isEmpty()&&!key.equals("yt:"+shown)&&state==1){
                        // An end-screen suggestion may start inside YouTube's own frame.
                        String next="yt:"+shown;
                        remember(next,description(next));play(next);
                        if(name(next).equals("YouTube"))resolveTitle(next);
                        return;
                    }
                    if(!foreground)return;
                    if(state==1&&!videoStarted){
                        videoStarted=true;
                        recordPlay(key);
                        video.rate(prefs.getFloat("speed",1f));
                    }
                    if(state==1||state==2||state==0||state==3){
                        updateClock(pos,total);
                        if(videoStarted&&total>0&&!requestedLyrics){
                            requestedLyrics=true;
                            findLyrics(false);
                        }
                    }
                    String message=blocked?"Tap Play in the video to start.":state==3?"Buffering…":
                        state==-1||state==5?"Tap the video to play.":"";
                    if(!message.equals(videoMessage)){videoMessage=message;now.message(message);}
                    if(state!=previous){
                        previous=state;
                        toggle.setText(state==1||state==3?"Pause":"Play");
                        if(state==0&&videoStarted){
                            if(repeat)video.replay();
                            else if(canAdvance())step(1);
                        }
                    }
                }
                boolean requestedLyrics;
                public void error(String reason){
                    if(key.equals(current)){
                        videoFailed=true;toggle.setText("Retry");seek.setEnabled(false);
                        now.message(reason+" Tap here to retry.");
                        if(lines.isEmpty())setLyrics(lines,"Try another version from Explore.");
                    }
                }
            });
        }catch(RuntimeException|IOException ex){
            videoFailed=true;toggle.setText("Retry");
            now.message("YouTube needs Android System WebView. Tap to retry.");
        }
    }
    void seekTo(int ms){
        int target=Math.max(0,Math.min(duration,ms));
        if(video!=null)video.seek(target);
        else if(ready&&service!=null)service.seek(target);
        updateClock(target,duration);
    }
    void updateClock(int pos,int total){
        position=Math.max(0,pos);
        if(duration!=total){
            duration=total;
            seek.setEnabled(total>0);
            seek.setMax(Math.max(0,total));
        }
        if(!seek.isPressed())seek.setProgress(position);
        String display=RadioStation.isRadio(current)?"● LIVE":time(position)+" / "+(total>0?time(total):"Live");
        if(!display.contentEquals(clock.getText()))clock.setText(display);
        syncLyrics();
    }
    void syncLyrics(){
        Integer stamp=lines.floorKey(position+lyricOffset);
        String words=lines.isEmpty()?lyricStatus:stamp==null?"♪":lines.get(stamp);
        if(words.isEmpty())words="♪";
        if(!words.contentEquals(lyrics.getText()))lyrics.setText(words);
        now.highlight(stamp);
    }
    void setLyrics(TreeMap<Integer,String> result,String status){
        lines=result;lyricStatus=status;
        now.refresh();syncLyrics();
    }
    boolean automatic(boolean yt){return prefs.getBoolean(yt?"autoLyrics":"localLyrics",yt);}
    void toggleLookup(boolean yt){
        boolean enable=!automatic(yt);
        Runnable apply=()->{
            prefs.edit().putBoolean(yt?"autoLyrics":"localLyrics",enable).apply();
            note(enable?"Automatic lyrics on":"Automatic lyrics off");
            if(!current.isEmpty()&&YoutubeId.valid(current)==yt){
                lyricGeneration++;
                if(!enable)lyricCache.evictAll();
                setLyrics(Lyrics.parse(prefs.getString("text"+current,"")),"Imported lyrics");
                findLyrics(false);
            }
        };
        if(!enable){apply.run();return;}
        new AlertDialog.Builder(this).setTitle("Find synced lyrics automatically?")
            .setMessage("Melodi sends the song title and artist to LRCLIB. If tags are missing, it uses the display name. Audio files stay on this device.")
            .setNegativeButton("Cancel",null).setPositiveButton("Enable",(d,i)->apply.run()).show();
    }
    @SuppressWarnings("resource")
    Lyrics.Track tags(String id,String fallback){
        if(!id.startsWith("content://"))return Lyrics.Track.from(fallback);
        MediaMetadataRetriever tags=new MediaMetadataRetriever();
        try{
            tags.setDataSource(this,Uri.parse(id));
            String title=tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            String artist=tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            if(title!=null&&!title.trim().isEmpty())return new Lyrics.Track(title,artist==null?"":artist);
        }catch(Exception ignored){}
        finally{try{tags.release();}catch(Exception ignored){}}
        return Lyrics.Track.from(fallback);
    }
    void findLyrics(boolean force){
        if(RadioStation.isRadio(current))return;
        String id=current;
        if(id.isEmpty())return;
        boolean yt=YoutubeId.valid(id);
        if(!force&&!lines.isEmpty())return;
        if(!force&&!automatic(yt)){
            setLyrics(new TreeMap<>(),isCatalog(id)?prefs.getString("artist:"+id,"")+"  ·  Online music":"Tap for automatic lyrics or an LRC file");return;
        }
        if(!force&&lyricCache.get(id)!=null){setLyrics(lyricCache.get(id),"LRCLIB");return;}
        String label=yt?description(id):isCatalog(id)?prefs.getString("artist:"+id,"")+" - "+name(id):name(id);
        if(label.equals("YouTube")){setLyrics(new TreeMap<>(),"Tap to enter artist and title");return;}
        lookup(id,label,false);
    }
    void lookup(String id,String label,boolean edited){
        int generation=++lyricGeneration;
        int length=duration;
        if(lines.isEmpty())setLyrics(lines,"Looking for synced lyrics…");
        runJob(()->Lyrics.lookup(edited?Lyrics.Track.from(label):tags(id,label),length,lyricSource),found->{
            if(generation!=lyricGeneration||!current.equals(id))return;
            if(found.isEmpty()){
                if(lines.isEmpty())setLyrics(found,"No synced match · Tap to adjust search");
                else note("No synced match. Keeping current lyrics.");
                return;
            }
            lyricCache.put(id,found);
            setLyrics(found,"LRCLIB");
        },()->{
            if(generation!=lyricGeneration||!current.equals(id))return;
            if(lines.isEmpty())setLyrics(lines,"Lyrics unavailable · Tap to retry");
            else note("Lyrics lookup unavailable");
        });
    }
    void lyricOptions(){
        if(RadioStation.isRadio(current)){stations.open();return;}
        String id=current;
        if(id.isEmpty())return;
        boolean yt=YoutubeId.valid(id);
        menu(lines.isEmpty()?"Synced lyrics":lyricStatus,new String[]{
            "Show lyrics","Find on LRCLIB by artist - title","Attach an LRC file","Adjust timing",
            "Automatic lyrics · "+(automatic(yt)?"On":"Off"),"Retry online lookup",
            yt?(prefs.contains(id)?"Unsave track":"Save track"):"Add to playlist","Settings"},i->{
            if(!id.equals(current))return;
            if(i==0)now.open(video!=null||videoFailed);
            if(i==1)input("Search LRCLIB · Artist - Title",Lyrics.Track.from(yt?description(id):name(id)).label(),s->{
                if(id.equals(current))lookup(id,s,true);
            });
            if(i==2)pick(true);
            if(i==3)menu("Timing · "+lyricOffset+" ms",new String[]{"Show 0.5 s earlier","Show 0.5 s later","Reset timing"},n->{
                if(!id.equals(current))return;
                lyricOffset=n==2?0:Math.max(-60000,Math.min(60000,lyricOffset+(n==0?500:-500)));
                prefs.edit().putInt("offset"+id,lyricOffset).apply();syncLyrics();
            });
            if(i==4)toggleLookup(yt);
            if(i==5){
                if(!yt&&!automatic(false)){
                    input("Search LRCLIB · Artist - Title",Lyrics.Track.from(name(id)).label(),s->{
                        if(id.equals(current))lookup(id,s,true);
                    });
                }else findLyrics(true);
            }
            if(i==6&&yt)saveVideo(id,!prefs.contains(id));
            if(i==6&&!yt){saveCatalog(id);playlists(id);}
            if(i==7)settings();
        });
    }
    final Runnable tick=new Runnable(){
        public void run(){
            if(ready&&service!=null)updateClock(service.position(),service.duration());
            else if(video!=null&&foreground)video.poll();
            handler.postDelayed(this,video!=null||ready?250:500);
        }
    };
    @Override protected void onResume(){
        super.onResume();foreground=true;
        handler.removeCallbacks(tick);handler.post(tick);
        if(video!=null)video.foreground(true);
    }
    @Override protected void onPause(){
        foreground=false;handler.removeCallbacks(tick);
        if(video!=null)video.foreground(false);
        super.onPause();
    }
    @Override public void onBackPressed(){
        if(now.shown())now.back();else if(stations.visible())stations.close();else if(listen.visible())listen.close();else super.onBackPressed();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putString("linkTarget",linkTarget);state.putString("lyricTarget",lyricTarget);
        super.onSaveInstanceState(state);
    }
    @Override protected void onDestroy(){
        if(service!=null&&service.listener==this)service.listener=null;
        if(bound)unbindService(connection);
        workers.shutdownNow();handler.removeCallbacksAndMessages(null);detachPlayer();super.onDestroy();
    }

    final ExecutorService workers=Executors.newFixedThreadPool(3);
    <T> void runJob(Callable<T> job,Consumer<T> done,Runnable error){
        workers.submit(()->{
            try{
                T result=job.call();
                runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())done.accept(result);});
            }catch(Exception ex){
                runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())error.run();});
            }
        });
    }
    void menu(String title,String[] entries,java.util.function.IntConsumer handler){
        new AlertDialog.Builder(this).setTitle(title).setItems(entries,(d,i)->handler.accept(i))
            .setNegativeButton("Close",null).show();
    }
    void input(String title,String value,Consumer<String> done){
        EditText field=new EditText(this);field.setSingleLine();field.setText(value);
        field.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this).setTitle(title).setView(field).setNegativeButton("Cancel",null)
            .setPositiveButton("OK",(d,i)->{
                String s=field.getText().toString().trim();
                if(!s.isEmpty())done.accept(s);
            }).show();
    }
    void explore(){
        menu("YouTube Music",new String[]{"Search catalog","Explore","Charts","Moods & genres","Home","Saved tracks","Play YouTube link"},i->{
            if(i==0)searchMusic();
            if(i==1)catalog("Explore","FEmusic_explore",-1);
            if(i==2)catalog("Charts","FEmusic_charts",-1);
            if(i==3)menu("Moods & genres",new String[]{"Focus","Chill","Workout","Sleep","Party","Jazz","Rock","Pop"},j->{
                String mood=new String[]{"Focus","Chill","Workout","Sleep","Party","Jazz","Rock","Pop"}[j];
                catalog(mood,mood,4);
            });
            if(i==4)catalog("Home","FEmusic_home",-1);
            if(i==5)savedTracks();
            if(i==6)input("YouTube or YouTube Music link","",link->{
                String id=YoutubeId.from(link);
                if(id.isEmpty()){note("Enter a YouTube video link");return;}
                playLink(id);
            });
        });
    }
    void playLink(String id){
        String key="yt:"+id;
        remember(key,description(key));play(key);
        if(name(key).equals("YouTube"))resolveTitle(key);
    }
    void remember(String id,String description){
        prefs.edit().putString("desc"+id,description).apply();
    }
    void resolveTitle(String key){
        String url="https://www.youtube.com/oembed?format=json&url="+Uri.encode("https://www.youtube.com/watch?v="+key.substring(3));
        runJob(()->new JSONObject(Streams.text(url)),data->{
            if(!current.equals(key))return;
            String desc=data.optString("title","YouTube")+"\n"+data.optString("author_name","");
            remember(key,desc);title.setText(name(key));
            if(duration>0)findLyrics(false);
        },()->{});
    }
    void saveVideo(String id,boolean saved){
        if(saved){
            prefs.edit().putString(id,description(id)).apply();
            if(!library.contains(id))library.add(id);
        }else{
            remember(id,description(id));prefs.edit().remove(id).apply();library.remove(id);
        }
        save();render();note(saved?"Saved to Library":"Removed from Library");
    }
    void radio(String key){
        if(!YoutubeId.valid(key))return;
        note("Loading radio…");
        runJob(()->Catalog.load(key.substring(3),-3),items->{
            ArrayList<String> mix=new ArrayList<>();
            mix.add(key);
            for(Map.Entry<String,String> entry:items.entrySet()){
                if(!entry.getKey().startsWith("v"))continue;
                String next="yt:"+entry.getKey().substring(1);
                if(!YoutubeId.valid(next)||next.equals(key))continue;
                remember(next,entry.getValue());mix.add(next);
            }
            if(mix.size()==1){note("Radio unavailable · Playing selected track");play(key);}
            else playList(mix);
        },()->{note("Radio unavailable · Playing selected track");play(key);});
    }
    void trackActions(String id,String description){
        String key="yt:"+id;
        if(!YoutubeId.valid(key)){note("Invalid YouTube track");return;}
        boolean saved=prefs.contains(key);
        String name=description.split("\n")[0];
        menu(name,new String[]{linked(key)?"Play my linked audio":"Play in Melodi","Add to queue","Start radio","Related playlists","Share link",
            saved?"Remove from saved tracks":"Save to Library",linked(key)?"Change linked audio":"Link my audio for background play"},j->{
            remember(key,description);
            if(j==0)play(key);
            if(j==1){
                if(!queue.contains(key))queue.add(key);
                save();render();note("In queue");
            }
            if(j==2)radio(key);
            if(j==3)catalog(name,name+" mix",4);
            if(j==4)startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT,"https://music.youtube.com/watch?v="+id),"Share"));
            if(j==5)saveVideo(key,!saved);
            if(j==6)chooseCopy(key);
        });
    }
    boolean linked(String key){
        return YoutubeId.valid(key)&&!PlaybackService.source(prefs,key).isEmpty();
    }
    void unlinkReferences(String id){
        SharedPreferences.Editor edit=prefs.edit().remove("copy:"+id);
        for(Map.Entry<String,?> item:prefs.getAll().entrySet()){
            if(item.getKey().startsWith("copy:")&&id.equals(item.getValue())){
                if(item.getKey().equals("copy:"+current))release();
                edit.remove(item.getKey());
            }
        }
        edit.apply();
    }
    void chooseCopy(String key){
        ArrayList<String> audio=new ArrayList<>();
        ArrayList<String> labels=new ArrayList<>();
        labels.add("Choose an audio file…");
        if(linked(key))labels.add("Unlink and use YouTube video");
        int offset=labels.size();
        for(String id:library){
            if(!RadioStation.isRadio(id)&&!YoutubeId.valid(id)&&!PlaybackService.source(prefs,id).isEmpty()){
                audio.add(id);labels.add(name(id));
            }
        }
        menu("Play your own copy of "+name(key),labels.toArray(new String[0]),i->{
            if(i==0){
                linkTarget=key;
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"),5);
            }else if(i<offset){
                if(key.equals(current))release();
                prefs.edit().remove("copy:"+key).apply();render();note("Audio unlinked");
            }else linkCopy(key,audio.get(i-offset));
        });
    }
    void linkCopy(String key,String id){
        if(RadioStation.isRadio(id)||!YoutubeId.valid(key)||YoutubeId.valid(id)||PlaybackService.source(prefs,id).isEmpty())return;
        prefs.edit().putString("copy:"+key,id).apply();
        saveVideo(key,true);play(key);
    }
    void savedTracks(){
        ArrayList<String> keys=new ArrayList<>();
        for(String k:prefs.getAll().keySet())if(k.startsWith("yt:"))keys.add(k);
        if(keys.isEmpty()){note("Save a track from search or charts first");return;}
        keys.sort(Comparator.comparing(k->prefs.getString(k,"")));
        String[] labels=new String[keys.size()];
        for(int i=0;i<labels.length;i++)labels[i]=prefs.getString(keys.get(i),"");
        menu("Saved tracks",labels,i->trackActions(keys.get(i).substring(3),labels[i]));
    }
    void searchMusic(){
        AutoCompleteTextView field=new AutoCompleteTextView(this);
        field.setHint("Search YouTube Music");field.setThreshold(2);field.setSingleLine();
        field.setText(search.getText().toString());
        field.addTextChangedListener(new TextWatcher(){
            Runnable pending;
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                if(pending!=null)handler.removeCallbacks(pending);
                String q=s.toString().trim();
                if(q.length()<2||field.isPerformingCompletion())return;
                pending=()->{
                    if(!field.isAttachedToWindow())return;
                    runJob(()->Catalog.load(q,-2),map->{
                        if(!field.isAttachedToWindow()||!field.getText().toString().trim().equals(q)||map.isEmpty())return;
                        field.setAdapter(new ArrayAdapter<String>(MainActivity.this,android.R.layout.simple_dropdown_item_1line,new ArrayList<>(map.values())));
                        field.showDropDown();
                    },()->{});
                };
                handler.postDelayed(pending,450);
            }
        });
        new AlertDialog.Builder(this).setTitle("Search YouTube Music").setView(field)
            .setNegativeButton("Cancel",null).setPositiveButton("Search",(d,i)->{
                String q=field.getText().toString().trim();
                if(!q.isEmpty())menu("Search for "+q,new String[]{"All","Songs","Albums","Artists","Playlists","Videos"},f->catalog(q,q,f));
            }).show();
    }
    void catalog(String title,String query,int filter){
        AlertDialog loading=new AlertDialog.Builder(this).setMessage("Loading "+title+"…").setNegativeButton("Cancel",null).show();
        Runnable fallback=()->{
            if(!loading.isShowing())return;
            loading.dismiss();
            new AlertDialog.Builder(this).setTitle("No catalog results")
                .setMessage("Try a different search or check your connection.")
                .setPositiveButton("Search",(d,i)->searchMusic())
                .setNeutralButton("Retry",(d,i)->catalog(title,query,filter))
                .setNegativeButton("Close",null).show();
        };
        runJob(()->Catalog.load(query,filter),items->{
            if(!loading.isShowing())return;
            if(items.isEmpty()){fallback.run();return;}
            loading.dismiss();
            String[] keys=items.keySet().toArray(new String[0]);
            String[] names=items.values().toArray(new String[0]);
            new AlertDialog.Builder(this).setTitle(title).setAdapter(new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_1,names){
                public View getView(int position,View v,ViewGroup parent){
                    TextView row=(TextView)super.getView(position,v,parent);
                    row.setSingleLine(false);row.setMaxLines(3);row.setTextSize(15);
                    row.setPadding(dp(18),dp(10),dp(18),dp(10));return row;
                }
            },(d,i)->{
                String id=keys[i].substring(1),name=names[i].split("\n")[0];
                if(keys[i].startsWith("b"))catalog(name,id,-1);
                else trackActions(id,names[i]);
            }).setNegativeButton("Close",null).show();
        },fallback);
    }
    boolean online(String id){return id.startsWith("https://");}
    File offline(String id){return PlaybackService.offline(this,id);}
    void showTab(String t){tab=t;search.setText("");render();}
    void streams(){
        menu("Your audio library",new String[]{"Play HTTPS audio URL","Import HTTPS M3U playlist","Online tracks","Downloads","Add local music"},i->{
            if(i<2)input(i==0?"Your direct audio URL":"Your M3U playlist URL","https://",url->{
                try{Streams.checked(url);}catch(Exception e){note("Enter an HTTPS URL");return;}
                if(i==0){
                    String ytId=YoutubeId.from(url);
                    if(!ytId.isEmpty()){playLink(ytId);return;}
                    String label=Uri.parse(url).getLastPathSegment();
                    addStream(url,label==null?Uri.parse(url).getHost():label);save();showTab("Online");play(url);
                }else{
                    note("Reading playlist…");
                    runJob(()->Streams.playlist(url,Streams.text(url)),map->{
                        for(Map.Entry<String,String> e:map.entrySet())addStream(e.getKey(),e.getValue());
                        save();showTab("Online");
                    },()->note("Could not import this HTTPS playlist"));
                }
            });
            if(i==2)showTab("Online");
            if(i==3)showTab("Downloads");
            if(i==4)pick(false);
        });
    }
    void addStream(String url,String label){
        if(!library.contains(url)){
            library.add(url);prefs.edit().putString("name"+url,label).apply();
        }
        if(!queue.contains(url))queue.add(url);
    }
    final Set<String> transfers=new HashSet<>();
    @SuppressWarnings("resource")
    void download(String id){
        if(YoutubeId.valid(id)){note("YouTube tracks stream in the embedded player only");return;}
        if(!online(id)){note("This file is already local");return;}
        File dest=offline(id);
        if(dest.exists()){
            new AlertDialog.Builder(this).setMessage("Remove offline copy?").setPositiveButton("Remove",(d,i)->{
                dest.delete();render();
            }).setNegativeButton("Keep",null).show();return;
        }
        if(!transfers.add(id)){note("Already downloading");return;}
        note("Downloading audio…");
        runJob(()->{
            File tmp=File.createTempFile("audio",".part",getFilesDir());
            try{
                try(OutputStream out=new FileOutputStream(tmp)){Streams.copy(id,out,250L*1024*1024);}
                MediaMetadataRetriever check=new MediaMetadataRetriever();
                try{
                    check.setDataSource(tmp.getPath());
                    if(check.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)==null)throw new IOException();
                }finally{check.release();}
                if(!tmp.renameTo(dest))throw new IOException();
                return dest;
            }finally{tmp.delete();}
        },file->{transfers.remove(id);if(!library.contains(id))file.delete();else note("Saved for offline listening");render();},
        ()->{transfers.remove(id);note("Download failed. Use a direct audio file up to 250 MB.");});
    }
    int plays(String id){return prefs.getInt("plays"+id,0);}
    void similar(String id){
        String prefix=name(id).split(" - ")[0].trim().toLowerCase(Locale.ROOT);
        ArrayList<String> match=new ArrayList<>();
        for(String other:library)if(!other.equals(id)&&name(other).toLowerCase(Locale.ROOT).contains(prefix))match.add(other);
        if(match.isEmpty()){note("No matching artist in filenames");return;}
        Collections.shuffle(match);queue.clear();queue.add(id);queue.addAll(match);save();showTab("Queue");play(id);
    }
    void editList(String key,String id,boolean add){
        ArrayList<String> songs=new ArrayList<>();read(key,songs);
        if(add&&!songs.contains(id))songs.add(id);
        if(!add)songs.remove(id);
        prefs.edit().putString(key,new JSONArray(songs).toString()).apply();render();
    }
    void playlists(String id){
        ArrayList<String> names=new ArrayList<>();
        for(String key:prefs.getAll().keySet())if(key.startsWith("Mix · "))names.add(key);
        Collections.sort(names);
        names.add(0,"＋ New playlist");
        if(id==null){names.add("Most played");names.add("Play favorites");}
        menu(id==null?"Playlists":"Add to playlist",names.toArray(new String[0]),i->{
            String key=names.get(i);
            if(i==0){
                input("Playlist name","",n->{
                    String created="Mix · "+n;
                    if(prefs.contains(created)){note("Name already taken");return;}
                    prefs.edit().putString(created,"[]").apply();
                    if(id!=null)editList(created,id,true);
                    showTab(created);
                });return;
            }
            if(id!=null){editList(key,id,true);note("Added to "+key);return;}
            if(key.equals("Most played")){showTab(key);return;}
            if(key.equals("Play favorites")){
                ArrayList<String> favorites=new ArrayList<>();
                for(String song:library)if(liked(song))favorites.add(song);
                playList(favorites);return;
            }
            menu(key,new String[]{"Open","Play all","Shuffle","Rename","Delete playlist"},j->{
                if(j==0)showTab(key);
                if(j==1||j==2){
                    ArrayList<String> items=new ArrayList<>();read(key,items);
                    if(j==2)Collections.shuffle(items);
                    playList(items);
                }
                if(j==3)input("Rename playlist",key.substring(6),n->{
                    String next="Mix · "+n;
                    if(prefs.contains(next)){note("Name already taken");return;}
                    prefs.edit().putString(next,prefs.getString(key,"[]")).remove(key).apply();showTab(next);
                });
                if(j==4)new AlertDialog.Builder(this).setMessage("Delete "+key+"? Your audio files will stay in the library.")
                    .setPositiveButton("Delete",(d,k)->{prefs.edit().remove(key).apply();showTab("Library");}).setNegativeButton("Cancel",null).show();
            });
        });
    }
    void playList(List<String> list){
        if(list.isEmpty()){note("No tracks yet");return;}
        queue.clear();queue.addAll(list);save();showTab("Queue");play(queue.get(0));
    }
    final Runnable sleep=()->{
        if(video!=null||videoFailed){
            prefs.edit().remove("sleepUntil").apply();now.back();note("Sleep timer ended");
        }else if(service==null||service.track.isEmpty())prefs.edit().remove("sleepUntil").apply();
    };
    void scheduleVideoTimer(){
        handler.removeCallbacks(sleep);
        long at=prefs.getLong("sleepUntil",0);
        if(at>0)handler.postDelayed(sleep,Math.max(0,at-System.currentTimeMillis()));
    }
    void settings(){
        boolean auto=prefs.getBoolean("auto",true);
        menu("Settings",new String[]{"Switch to "+(prefs.getBoolean("light",false)?"dark":"light")+" theme",
            "Autoplay · "+(auto?"On":"Off"),"Sleep timer","Playback speed","Export library backup","Restore library backup","Clear history",
            "YouTube lyrics · "+(prefs.getBoolean("autoLyrics",true)?"On":"Off"),
            "Local & stream lyrics · "+(prefs.getBoolean("localLyrics",false)?"On":"Off")},i->{
            if(i==0){prefs.edit().putBoolean("light",!prefs.getBoolean("light",false)).apply();recreate();}
            if(i==1){prefs.edit().putBoolean("auto",!auto).apply();note(auto?"Autoplay off":"Autoplay on");}
            if(i==2)menu("Stop playback after",new String[]{"Off","15 minutes","30 minutes","45 minutes","60 minutes"},j->{
                prefs.edit().putLong("sleepUntil",j==0?0:System.currentTimeMillis()+j*900000L).apply();
                scheduleVideoTimer();if(service!=null)service.reschedule();
                note(j==0?"Timer off":"Stops in "+j*15+" minutes");
            });
            if(i==3)menu("Playback speed",new String[]{"0.75×","1×","1.25×","1.5×","2×"},j->{
                prefs.edit().putFloat("speed",new float[]{.75f,1,1.25f,1.5f,2}[j]).apply();
                if(video!=null)video.rate(prefs.getFloat("speed",1));else if(service!=null)service.applySpeed();
            });
            if(i==4)new AlertDialog.Builder(this).setMessage("Backup includes file references and private stream URLs in plain text. Keep it private. Audio files are excluded.")
                .setPositiveButton("Export",(d,k)->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").putExtra(Intent.EXTRA_TITLE,"Melodi.json"),3)).setNegativeButton("Cancel",null).show();
            if(i==5)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json"),4);
            if(i==6){history.clear();save();render();}
            if(i==7||i==8)toggleLookup(i==7);
        });
    }
    void backup(int request,Uri uri){
        if(uri==null)return;
        if(request==3){
            save();
            JSONObject obj=new JSONObject(prefs.getAll());
            runJob(()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    out.write(obj.toString().getBytes("UTF-8"));
                }
                return true;
            },ok->note("Backup saved"),()->note("Export failed"));return;
        }
        runJob(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)){
                ByteArrayOutputStream buf=new ByteArrayOutputStream();byte[] block=new byte[8192];int n;
                while((n=in.read(block))!=-1){
                    if(buf.size()+n>8388608)throw new IOException();
                    buf.write(block,0,n);
                }
                JSONObject obj=new JSONObject(buf.toString("UTF-8"));
                HashSet<String> valid=new HashSet<>();
                for(UriPermission permission:getContentResolver().getPersistedUriPermissions())
                    if(permission.isReadPermission())valid.add(permission.getUri().toString());
                JSONArray songs=new JSONArray(obj.getString("songs"));
                if(songs.length()>5000)throw new IOException();
                Set<String> ids=new HashSet<>();
                for(int i=0;i<songs.length();i++){
                    String id=songs.getString(i);
                    if(!RadioStation.isRadio(id)&&!YoutubeId.valid(id)&&!valid.contains(id))Streams.checked(id);
                    ids.add(id);
                }
                for(Iterator<String> iter=obj.keys();iter.hasNext();){
                    String key=iter.next();
                    if(key.startsWith("copy:")){
                        String src=obj.getString(key);
                        if(!YoutubeId.valid(key.substring(5))||YoutubeId.valid(src)||RadioStation.isRadio(src)||!ids.contains(src))throw new IOException();
                    }
                    if(key.startsWith("Mix · ")||key.equals("queue")||key.equals("history")){
                        JSONArray list=new JSONArray(obj.getString(key));
                        for(int j=0;j<list.length();j++){
                            String id=list.getString(j);
                            if(!RadioStation.isRadio(id)&&!ids.contains(id)&&!YoutubeId.valid(id)&&!(obj.has("artist:"+id)&&OnlineMusic.trusted(id)))throw new IOException();
                        }
                    }
                }
                return obj;
            }
        },obj->new AlertDialog.Builder(this).setMessage("Replace your library and settings? Only restore trusted backups. Stream URLs may contact external servers.")
            .setPositiveButton("Restore",(d,i)->{
                release();
                boolean useCatalog=prefs.getBoolean("autoLyrics",true),useLocal=prefs.getBoolean("localLyrics",false);
                SharedPreferences.Editor edit=prefs.edit().clear().putBoolean("autoLyrics",useCatalog).putBoolean("localLyrics",useLocal);
                for(Iterator<String> it=obj.keys();it.hasNext();){
                    String k=it.next();
                    if(k.equals("speed"))edit.putFloat(k,(float)Math.min(2,Math.max(.75,obj.optDouble(k,1))));
                    else if(k.equals("auto")||k.equals("repeat")||k.equals("light")||k.startsWith("like"))edit.putBoolean(k,obj.optBoolean(k));
                    else if(k.startsWith("plays")||k.startsWith("offset"))edit.putInt(k,obj.optInt(k));
                    else if(k.equals("songs")||k.equals("queue")||k.equals("history")||k.startsWith("name")||k.startsWith("text")||k.startsWith("Mix · ")||k.startsWith("desc")||k.startsWith("copy:")||k.startsWith("artist:")||k.startsWith("backup:")||k.startsWith("yt:"))edit.putString(k,obj.optString(k));
                }
                edit.apply();recreate();
            }).setNegativeButton("Cancel",null).show(),()->note("Invalid backup or local file access missing"));
    }
}
