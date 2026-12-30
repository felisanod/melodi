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
import java.util.regex.*;
import org.json.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

@SuppressWarnings("deprecation")
public class MainActivity extends Activity {
    int BG=0xff101012, PANEL=0xff232327, RED=0xffff5c57, WHITE=-1, MUTED=0xffbcbcc5;
    final ArrayList<String> library=new ArrayList<>(), queue=new ArrayList<>(), history=new ArrayList<>();
    final Handler handler=new Handler(Looper.getMainLooper());
    SharedPreferences prefs;
    LinearLayout root, rows;
    TextView title, toggle, clock, lyrics, mode;
    SeekBar seek;
    EditText search;
    MediaPlayer player;
    boolean ready, repeat;
    String current="", tab="Library";
    TreeMap<Integer,String> lines=new TreeMap<>();
    AudioManager audio;
    AudioFocusRequest focus;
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
        audio=getSystemService(AudioManager.class);
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setOnAudioFocusChangeListener(change->{if(change<0)pause();}).build();
        root=box(true); root.setBackgroundColor(BG);root.setPadding(dp(12),dp(8),dp(12),dp(8));
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(12)+i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop()+dp(8),
                dp(12)+i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom()+dp(8));
            return i;
        });
        setContentView(root);
        LinearLayout header=box(false); root.addView(header);
        ImageView icon=new ImageView(this); icon.setImageResource(getApplicationInfo().icon);
        header.addView(icon,dp(38),dp(38));
        label(header,"Melodi",26,WHITE,true);
        TextView add=action(header,"＋ Add music",v->pick(false));
        surface(add,RED); add.setTextColor(BG);
        LinearLayout links=box(false); root.addView(links);
        action(links,"Explore",v->explore());
        action(links,"Streams",v->streams());
        action(links,"Playlists",v->playlists(null));
        action(links,"Settings",v->settings());
        search=new EditText(this); search.setTextColor(WHITE); search.setHintTextColor(MUTED); search.setSingleLine(); search.setHint("Search your music");
        search.setTextSize(16); search.setPadding(dp(16),0,dp(16),0);
        surface(search,PANEL);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(48));
        sp.setMargins(0,dp(12),0,dp(4)); root.addView(search,sp);
        LinearLayout tabs=box(false); root.addView(tabs);
        for(String t:new String[]{"Library","Liked","Recent","Queue"}){
            action(tabs,t,v->{tab=t; render();});
        }
        mode=label(root,"",13,RED,false);
        ScrollView scroll=new ScrollView(this);
        rows=box(true); scroll.addView(rows);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout card=box(true); surface(card,PANEL); card.setPadding(dp(6),dp(6),dp(6),dp(6));
        root.addView(card);
        title=label(card,"Nothing playing",18,WHITE,false);
        lyrics=label(card,"Tap to attach synced lyrics (.lrc)",14,MUTED,false);
        lyrics.setOnClickListener(v->{if(!current.isEmpty())pick(true);});
        LinearLayout progress=box(false); card.addView(progress);
        seek=new SeekBar(this); seek.setProgressTintList(ColorStateList.valueOf(RED));
        seek.setThumbTintList(ColorStateList.valueOf(RED));
        progress.addView(seek,new LinearLayout.LayoutParams(0,dp(36),1));
        clock=label(progress,"0:00 / 0:00",12,MUTED,false);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int value,boolean user){
                if(user&&ready)player.seekTo(value);
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        LinearLayout controls=box(false); card.addView(controls);
        action(controls,"Shuffle",v->{Collections.shuffle(queue); save(); render(); if(!queue.isEmpty())play(queue.get(0));});
        action(controls,"Prev",v->step(-1));
        toggle=action(controls,"Play",v->{
            if(player==null)step(1);
            else if(ready){if(player.isPlaying())pause(); else start();}
        });
        surface(toggle,RED); toggle.setTextColor(BG);
        action(controls,"Next",v->step(1));
        action(controls,"Loop",v->{repeat=!repeat; ((TextView)v).setTextColor(repeat?RED:WHITE);});
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){render();}
        });
        render(); handler.post(tick);
    }
    String name(String id){return prefs.getString("name"+id,"Track");}
    boolean liked(String id){return prefs.getBoolean("like"+id,false);}
    void render(){
        rows.removeAllViews();
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        ArrayList<String> source=new ArrayList<>();
        if(tab.startsWith("Mix · "))read(tab,source);
        else source.addAll(tab.equals("Queue")?queue:tab.equals("Recent")?history:library);
        if(tab.equals("Most played"))source.sort((a,b)->Integer.compare(plays(b),plays(a)));
        for(String id:source){
            if(!library.contains(id)||tab.equals("Downloads")&&!offline(id).exists()||
                tab.equals("Most played")&&plays(id)==0||tab.equals("Online")&&!online(id))continue;
            if(tab.equals("Liked")&&!liked(id)||!name(id).toLowerCase(Locale.ROOT).contains(q))continue;
            LinearLayout row=box(false); rows.addView(row,-1,dp(58));
            TextView song=label(row,(offline(id).exists()?"↓ ":online(id)?"↗ ":"")+name(id),16,id.equals(current)?RED:WHITE,true);
            song.setOnClickListener(v->play(id));
            song.setOnLongClickListener(v->{options(id);return true;});
            TextView heart=label(row,liked(id)?"♥":"♡",24,liked(id)?RED:MUTED,false);
            heart.setGravity(Gravity.CENTER); heart.setMinWidth(dp(48));
            heart.setContentDescription(liked(id)?"Unlike":"Like");
            heart.setOnClickListener(v->{prefs.edit().putBoolean("like"+id,!liked(id)).apply();render();});
            TextView more=label(row,"⋮",24,WHITE,false); more.setMinWidth(dp(44));
            more.setGravity(Gravity.CENTER); more.setContentDescription("Track options");
            more.setOnClickListener(v->options(id));
        }
        int count=rows.getChildCount();
        mode.setText(tab+"   /   "+count+(count==1?" track":" tracks"));
        if(count==0){
            label(rows,library.isEmpty()?"Your music, offline":"No tracks here",22,WHITE,false);
            label(rows,library.isEmpty()?"Tap + Add music to choose audio files.":"Try another search or collection.",15,MUTED,false);
        }
    }
    void options(String id){
        new AlertDialog.Builder(this).setTitle(name(id)).setItems(new String[]{"Play next","Move to end","Remove from queue","Remove from library","Add to playlist","Remove from this playlist","Download / clear offline copy","Find in YouTube Music","Play similar","Rename track"},(d,i)->{
            if(i==4){playlists(id);return;}
            if(i==5){if(tab.startsWith("Mix · "))editList(tab,id,false);else note("Open a playlist first");return;}
            if(i==6){download(id);return;}
            if(i==7){youtube(name(id));return;}
            if(i==8){similar(id);return;}
            if(i==9){input("Track name",name(id),n->{prefs.edit().putString("name"+id,n).apply();if(current.equals(id))title.setText(n);render();});return;}
            if(i==0&&id.equals(current)){note("Already playing");return;}
            queue.remove(id);
            if(i==0)queue.add(queue.indexOf(current)+1,id);
            if(i==1)queue.add(id);
            if(i==3){
                library.remove(id); history.remove(id); offline(id).delete();
                for(String key:prefs.getAll().keySet())if(key.startsWith("Mix · "))editList(key,id,false);
                if(id.equals(current)){release(); current=""; title.setText("Nothing playing");resetProgress();}
                prefs.edit().remove("like"+id).remove("name"+id).remove("text"+id).apply();
                if(!online(id))try{getContentResolver().releasePersistableUriPermission(Uri.parse(id),1);}catch(Exception ignored){}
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
                    TreeMap<Integer,String> parsed=parse(s);
                    if(parsed.isEmpty())throw new IOException();
                    runOnUiThread(()->{
                        prefs.edit().putString("text"+id,s).apply();
                        if(id.equals(current))lines=parsed;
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
    static TreeMap<Integer,String> parse(String s){
        TreeMap<Integer,String> out=new TreeMap<>();
        Matcher m=Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]([^\\r\\n]*)").matcher(s);
        while(m.find()){
            String f=m.group(3);
            out.put(Integer.parseInt(m.group(1))*60000+Integer.parseInt(m.group(2))*1000+
                (f==null?0:Integer.parseInt((f+"000").substring(0,3))),m.group(4).trim());
        }
        return out;
    }
    void note(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void step(int delta){
        if(queue.isEmpty()){note("Add tracks to the queue first");return;}
        int index=queue.indexOf(current);
        play(queue.get(index<0?0:Math.floorMod(index+delta,queue.size())));
    }
    void release(){
        ready=false;
        if(player!=null){player.release();player=null;}
        audio.abandonAudioFocusRequest(focus);toggle.setText("Play");
    }
    void resetProgress(){
        seek.setProgress(0); clock.setText("0:00 / 0:00");lyrics.setText("Tap to attach synced lyrics (.lrc)");
    }
    void play(String id){
        release();resetProgress();current=id;
        if(!queue.contains(id))queue.add(id);
        toggle.setText("…");
        title.setText(name(id));lines=parse(prefs.getString("text"+id,""));
        player=new MediaPlayer();
        player.setOnPreparedListener(p->{
            if(p!=player)return;
            ready=true;seek.setEnabled(p.getDuration()>0);seek.setMax(Math.max(0,p.getDuration()));start();
            prefs.edit().putInt("plays"+id,plays(id)+1).apply();
            history.remove(id);history.add(0,id);save();render();
        });
        player.setOnCompletionListener(p->{
            if(p!=player)return;
            if(repeat){p.seekTo(0);start();}
            else if(prefs.getBoolean("auto",true)&&queue.indexOf(current)+1<queue.size())step(1);
            else release();
        });
        player.setOnErrorListener((p,a,b)->{if(p==player)failed();return true;});
        try{
            if(offline(id).isFile())player.setDataSource(offline(id).getAbsolutePath());
            else if(online(id))player.setDataSource(Streams.checked(id).toString());
            else player.setDataSource(this,Uri.parse(id));
            player.prepareAsync();
        }
        catch(Exception e){failed();}
    }
    void failed(){release();note("Cannot play this file. Check its format or location.");}
    void start(){
        if(audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            player.start();speed();toggle.setText("Pause");
        }else note("Audio is busy");
    }
    void pause(){if(ready&&player.isPlaying()){player.pause();toggle.setText("Play");}}
    String time(int ms){return String.format(Locale.ROOT,"%d:%02d",ms/60000,ms/1000%60);}
    final Runnable tick=new Runnable(){
        public void run(){
            if(ready){
                int pos=player.getCurrentPosition();
                if(!seek.isPressed())seek.setProgress(pos);
                clock.setText(time(pos)+" / "+(player.getDuration()>0?time(player.getDuration()):"Live"));
                if(!lines.isEmpty()){
                    Map.Entry<Integer,String> line=lines.floorEntry(pos);
                    lyrics.setText(line==null?"♪":line.getValue());
                }
            }
            handler.postDelayed(this,300);
        }
    };
    protected void onDestroy(){workers.shutdownNow();handler.removeCallbacksAndMessages(null);release();super.onDestroy();}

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
    void open(String link){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(link)));}
        catch(ActivityNotFoundException e){note("Install YouTube Music or a browser first");}
    }
    void youtube(String q){open("https://music.youtube.com/search?q="+Uri.encode(q));}
    void explore(){
        menu("YouTube Music",new String[]{"Search catalog","Explore","Charts","Moods & genres","Home","Saved tracks","Open YouTube Music"},i->{
            if(i==0)searchMusic();
            if(i==1)catalog("Explore","FEmusic_explore",-1);
            if(i==2)catalog("Charts","FEmusic_charts",-1);
            if(i==3)menu("Moods & genres",new String[]{"Focus","Chill","Workout","Sleep","Party","Jazz","Rock","Pop"},j->{
                String mood=new String[]{"Focus","Chill","Workout","Sleep","Party","Jazz","Rock","Pop"}[j];
                catalog(mood,mood,4);
            });
            if(i==4)catalog("Home","FEmusic_home",-1);
            if(i==5)savedTracks();
            if(i==6)open("https://music.youtube.com/");
        });
    }
    void trackActions(String id,String description){
        String key="yt:"+id;
        boolean saved=prefs.contains(key);
        String name=description.split("\n")[0];
        menu(name,new String[]{"Play in YouTube Music","Start YouTube Music radio","Related playlists","Share link",
            saved?"Remove from saved tracks":"Save track link"},j->{
            String url="https://music.youtube.com/watch?v="+Uri.encode(id);
            if(j==0)open(url);
            if(j==1)open(url+"&list=RDAMVM"+Uri.encode(id));
            if(j==2)catalog(name,name+" mix",4);
            if(j==3)startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,url),"Share"));
            if(j==4){
                if(saved)prefs.edit().remove(key).apply();
                else prefs.edit().putString(key,description).apply();
                note(saved?"Removed":"Saved in Explore");
            }
        });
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
            new AlertDialog.Builder(this).setMessage("No catalog results available. Open YouTube Music?")
                .setPositiveButton("Open",(d,i)->{
                    if(filter>=0)youtube(query);
                    else open("https://music.youtube.com/browse/"+Uri.encode(query));
                }).setNegativeButton("Cancel",null).show();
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
    File offline(String id){return new File(getFilesDir(),UUID.nameUUIDFromBytes(id.getBytes(java.nio.charset.StandardCharsets.UTF_8))+".audio");}
    void showTab(String t){tab=t;search.setText("");render();}
    void streams(){
        menu("Your audio library",new String[]{"Play HTTPS audio URL","Import HTTPS M3U playlist","Online tracks","Downloads","Add local music"},i->{
            if(i<2)input(i==0?"Your direct audio URL":"Your M3U playlist URL","https://",url->{
                try{Streams.checked(url);}catch(Exception e){note("Enter an HTTPS URL");return;}
                if(i==0){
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
    void speed(){
        try{player.setPlaybackParams(player.getPlaybackParams().setSpeed(prefs.getFloat("speed",1f)));}
        catch(RuntimeException ignored){note("Speed unavailable for this stream");}
    }
    final Runnable sleep=()->{release();note("Sleep timer ended");};
    void settings(){
        boolean auto=prefs.getBoolean("auto",true);
        menu("Settings",new String[]{"Switch to "+(prefs.getBoolean("light",false)?"dark":"light")+" theme",
            "Autoplay · "+(auto?"On":"Off"),"Sleep timer","Playback speed","Export library backup","Restore library backup","Clear history"},i->{
            if(i==0){prefs.edit().putBoolean("light",!prefs.getBoolean("light",false)).apply();recreate();}
            if(i==1){prefs.edit().putBoolean("auto",!auto).apply();note(auto?"Autoplay off":"Autoplay on");}
            if(i==2)menu("Stop playback after",new String[]{"Off","15 minutes","30 minutes","45 minutes","60 minutes"},j->{
                handler.removeCallbacks(sleep);if(j>0)handler.postDelayed(sleep,j*900000L);
                note(j==0?"Timer off":"Stops in "+j*15+" minutes");
            });
            if(i==3)menu("Playback speed",new String[]{"0.75×","1×","1.25×","1.5×","2×"},j->{
                prefs.edit().putFloat("speed",new float[]{.75f,1,1.25f,1.5f,2}[j]).apply();
                if(ready&&player.isPlaying())speed();
            });
            if(i==4)new AlertDialog.Builder(this).setMessage("Backup includes file references and private stream URLs in plain text. Keep it private. Audio files are excluded.")
                .setPositiveButton("Export",(d,k)->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").putExtra(Intent.EXTRA_TITLE,"Melodi.json"),3)).setNegativeButton("Cancel",null).show();
            if(i==5)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json"),4);
            if(i==6){history.clear();save();render();}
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
                    if(!valid.contains(id))Streams.checked(id);
                    ids.add(id);
                }
                for(Iterator<String> iter=obj.keys();iter.hasNext();){
                    String key=iter.next();
                    if(key.startsWith("Mix · ")||key.equals("queue")||key.equals("history")){
                        JSONArray list=new JSONArray(obj.getString(key));
                        for(int j=0;j<list.length();j++)if(!ids.contains(list.getString(j)))throw new IOException();
                    }
                }
                return obj;
            }
        },obj->new AlertDialog.Builder(this).setMessage("Replace your library and settings? Only restore trusted backups. Stream URLs may contact external servers.")
            .setPositiveButton("Restore",(d,i)->{
                SharedPreferences.Editor edit=prefs.edit().clear();
                for(Iterator<String> it=obj.keys();it.hasNext();){
                    String k=it.next();
                    if(k.equals("speed"))edit.putFloat(k,(float)Math.min(2,Math.max(.75,obj.optDouble(k,1))));
                    else if(k.equals("auto")||k.equals("light")||k.startsWith("like"))edit.putBoolean(k,obj.optBoolean(k));
                    else if(k.startsWith("plays"))edit.putInt(k,obj.optInt(k));
                    else if(k.equals("songs")||k.equals("queue")||k.equals("history")||k.startsWith("name")||k.startsWith("text")||k.startsWith("Mix · ")||k.startsWith("yt:"))edit.putString(k,obj.optString(k));
                }
                edit.apply();recreate();
            }).setNegativeButton("Cancel",null).show(),()->note("Invalid backup or local file access missing"));
    }
}
