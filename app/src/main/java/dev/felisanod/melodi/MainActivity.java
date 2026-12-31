package dev.felisanod.melodi;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;
import static dev.felisanod.melodi.RadioArt.*;

/** Radio is the only playback mode. The activity never owns a network connection. */
public final class MainActivity extends Activity {
    static final int BG=0xff08191d, SURFACE=0xff12292e, EDGE=0xff213b40, TEXT=0xfff5f9f7, MUTED=0xff9fb7b8;
    static final int HOME=0,FIND=1,FAVORITES=2,RECENT=3;
    RadioStore store;
    PlaybackService service;
    Directory directory;
    private boolean bound;
    private FrameLayout root;
    private LinearLayout page,body,mini,nav;
    private ScrollView player;
    private TextView timerIcon;
    private StationBrowser browser;
    private final Handler main=new Handler(Looper.getMainLooper());
    int tab;
    String region,genre="",query="";
    boolean expanded;
    private final ServiceConnection connection=new ServiceConnection(){
        @Override public void onServiceConnected(ComponentName name,IBinder binder){
            service=((PlaybackService.Connection)binder).service();
            service.listener=MainActivity.this::update;
            setMediaController(service.controller());
            update();
        }
        @Override public void onServiceDisconnected(ComponentName name){
            service=null;
            setMediaController(null);
            update();
        }
    };
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        store=RadioStore.get(this);
        directory=store.directory;
        region=store.prefs.getString("region","TZ");
        if(!Directory.REGIONS.containsKey(region)&&!region.equals("EA"))region="TZ";
        if(state!=null){
            tab=state.getInt("tab");
            query=state.getString("query","");
            genre=state.getString("genre","");
            expanded=state.getBoolean("expanded");
        }
        if(Build.VERSION.SDK_INT<35){
            getWindow().setStatusBarColor(BG);
            getWindow().setNavigationBarColor(BG);
        }
        root=new FrameLayout(this);
        root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()
                |WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);return insets;
        });
        setContentView(root);
        build();
        bound=bindService(new Intent(this,PlaybackService.class),connection,BIND_AUTO_CREATE);
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putInt("tab",tab);out.putString("genre",genre);out.putString("query",query);
        out.putBoolean("expanded",expanded);super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy(){
        if(service!=null)service.listener=null;
        if(bound)unbindService(connection);
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
    @Override protected void onResume(){super.onResume();main.post(refreshClock);}
    @Override protected void onPause(){main.removeCallbacks(refreshClock);super.onPause();}
    private final Runnable refreshClock=new Runnable(){
        public void run(){
            if(service!=null&&service.remaining()>0)updateTimer();
            main.postDelayed(this,15000);
        }
    };
    @Override public void onBackPressed(){
        if(expanded){collapse();return;}
        if(tab!=HOME){navigate(HOME);return;}
        if(!genre.isEmpty()){genre="";browser.reload(true);return;}
        super.onBackPressed();
    }
    String t(String english,String swahili){return store.t(english,swahili);}
    int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean vertical){
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    void pad(View v,int side,int vertical){v.setPadding(dp(side),dp(vertical),dp(side),dp(vertical));}
    void round(View v,int color,int radius){
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color);shape.setCornerRadius(dp(radius));
        v.setBackground(shape);
    }
    TextView text(String value,int size,int color,boolean bold){
        TextView v=new TextView(this);
        v.setText(value);v.setTextSize(size);v.setTextColor(color);
        v.setSingleLine(true);v.setEllipsize(TextUtils.TruncateAt.END);
        if(bold)v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return v;
    }
    void weight(LinearLayout parent,View v){
        boolean vertical=parent.getOrientation()==LinearLayout.VERTICAL;
        parent.addView(v,new LinearLayout.LayoutParams(vertical?-1:0,vertical?0:-2,1));
    }
    void gap(LinearLayout parent,int n){parent.addView(new Space(this),dp(n),dp(n));}
    RadioArt art(int kind,int color,int size){
        RadioArt v=new RadioArt(this,kind,color);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));return v;
    }
    RadioArt button(int kind,int tint,int size,int icon,String label,View.OnClickListener click){
        RadioArt v=art(kind,tint,size);
        pad(v,(size-icon)/2,(size-icon)/2);
        v.setContentDescription(label);v.setOnClickListener(click);v.setFocusable(true);
        return v;
    }
    void keyboard(boolean show,View v){
        InputMethodManager ime=getSystemService(InputMethodManager.class);
        if(show){v.requestFocus();v.post(()->{if(v.isAttachedToWindow())ime.showSoftInput(v,InputMethodManager.SHOW_IMPLICIT);});}
        else ime.hideSoftInputFromWindow(root.getWindowToken(),0);
    }
    void build(){
        root.removeAllViews();
        page=box(true);root.addView(page,-1,-1);
        LinearLayout top=box(false);
        top.setPadding(dp(20),0,dp(12),0);page.addView(top,-1,dp(68));
        top.addView(art(LOGO,GOLD,31));gap(top,9);
        TextView title=text("Melodi",26,TEXT,true);title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(-.035f);top.addView(title);gap(top,8);
        TextView radio=text("RADIO",11,MINT,true);radio.setLetterSpacing(.16f);
        radio.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,2);
        weight(top,radio);
        timerIcon=text("",12,GOLD,true);timerIcon.setGravity(Gravity.CENTER);
        timerIcon.setOnClickListener(v->timer());top.addView(timerIcon);
        top.addView(button(TIMER,TEXT,46,24,t("Sleep timer","Kipima muda"),v->timer()));
        TextView language=text(store.sw?"EN":"SW",13,TEXT,true);
        language.setGravity(Gravity.CENTER);language.setContentDescription(store.sw?"English":"Kiswahili");
        round(language,SURFACE,18);top.addView(language,dp(46),dp(36));
        language.setOnClickListener(v->changeLanguage());
        body=box(true);weight(page,body);
        mini=box(false);page.addView(mini,-1,-2);mini.setVisibility(View.GONE);
        nav=box(false);nav.setBackgroundColor(0xff0c2024);page.addView(nav,-1,dp(69));
        player=new ScrollView(this);player.setFillViewport(true);
        player.setBackgroundColor(BG);player.setVisibility(View.GONE);root.addView(player,-1,-1);
        browser=new StationBrowser(this);
        showTab(false);
        if(service!=null) update();
    }
    void changeLanguage(){
        store.sw=!store.sw;store.prefs.edit().putBoolean("sw",store.sw).apply();
        keyboard(false,null);build();
        if(service!=null)service.publish();
    }
    void navigate(int target){
        keyboard(false,null);
        if(tab==target){browser.list.setSelection(0);return;}
        tab=target;showTab(target==FIND);
    }
    private void showTab(boolean focus){
        nav.removeAllViews();
        String[] labels={t("Radio","Redio"),t("Search","Tafuta"),t("Saved","Pendwa"),t("Recent","Historia")};
        int[] icons={RADIO,SEARCH,HEART,CLOCK};
        for(int i=0;i<labels.length;i++){
            int index=i,color=tab==i?GOLD:MUTED;
            LinearLayout item=box(true);item.setGravity(Gravity.CENTER);
            item.addView(art(icons[i],color,23));gap(item,4);
            TextView label=text(labels[i],12,color,tab==i);
            label.setGravity(Gravity.CENTER);
            item.addView(label);
            item.setSelected(tab==i);item.setOnClickListener(v->navigate(index));
            nav.addView(item,new LinearLayout.LayoutParams(0,-1,1));
        }
        body.removeAllViews();
        browser.create(body,focus);
    }
    void saved(String id){
        store.toggle(id);
        if(tab==FAVORITES)browser.reload(false);else browser.refresh();
        if(expanded)renderPlayer();
    }
    void clearRecent(){
        new AlertDialog.Builder(this).setMessage(t("Clear listening history?","Futa historia ya kusikiliza?"))
            .setNegativeButton(t("Cancel","Ghairi"),null)
            .setPositiveButton(t("Clear","Futa"),(d,i)->{store.clearRecent();browser.reload(false);}).show();
    }
    void tune(String id,List<String> stations){
        if(directory.get(id)==null)return;
        keyboard(false,null);
        store.setQueue(stations);
        start(id);
    }
    private void start(String id){
        try{
            startForegroundService(new Intent(this,PlaybackService.class).setAction(PlaybackService.TUNE).putExtra("id",id));
        }catch(RuntimeException e){Toast.makeText(this,t("Could not start radio","Redio haijaanza"),Toast.LENGTH_SHORT).show();}
    }
    RadioStation current(){return service==null?null:service.station;}
    boolean selected(String id){return current()!=null&&current().id.equals(id);}
    boolean playing(String id){return selected(id)&&service.state==PlaybackService.State.PLAYING;}
    private void toggle(){
        if(current()==null)return;
        if(service.state==PlaybackService.State.UNAVAILABLE)start(current().id);
        else service.toggle();
    }
    private void skip(int direction){
        if(current()==null||store.queue.size()<2)return;
        start(Directory.adjacent(store.queue,current().id,direction));
    }
    void update(){
        if(tab==RECENT)browser.reload(false);else browser.refresh();
        updateTimer();
        mini.removeAllViews();
        RadioStation s=current();
        if(s==null){mini.setVisibility(View.GONE);collapse();return;}
        mini.setVisibility(View.VISIBLE);mini.setBackgroundColor(0xff1a383d);
        mini.setPadding(dp(15),dp(10),dp(8),dp(10));
        mini.setOnClickListener(v->expand());
        RadioArt logo=art(BADGE,0,44);logo.station(s);mini.addView(logo);gap(mini,10);
        LinearLayout info=box(true);weight(mini,info);
        info.addView(text(s.name,15,TEXT,true));gap(info,2);
        info.addView(text(service.status(),12,MINT,false));
        mini.addView(playButton(44));
        mini.addView(skipButton(1,45));
        if(expanded)renderPlayer();
    }
    private RadioArt playButton(int size){
        boolean on=service.active();
        RadioArt play=button(on?PAUSE:PLAY,BG,size,size/2,on?t("Pause","Sitisha"):t("Play","Cheza"),v->toggle());
        round(play,GOLD,size);return play;
    }
    private RadioArt skipButton(int direction,int size){
        boolean next=direction>0;
        RadioArt b=button(next?NEXT:PREV,TEXT,size,size>48?30:23,
            next?t("Next station","Kituo kinachofuata"):t("Previous station","Kituo kilichopita"),v->skip(direction));
        b.setEnabled(store.queue.size()>1);b.setAlpha(b.isEnabled()?1f:.25f);return b;
    }
    void timer(){
        if(current()==null||service.state==PlaybackService.State.UNAVAILABLE){
            Toast.makeText(this,t("Play a station to start the sleep timer","Cheza kituo ili kuweka muda wa kulala"),Toast.LENGTH_SHORT).show();
            return;
        }
        int[] minutes={15,30,45,60,90,120,0};
        String[] choices=new String[minutes.length];
        for(int i=0;i<minutes.length;i++)choices[i]=minutes[i]==0?t("Turn off","Zima"):minutes[i]+" "+t("minutes","dakika");
        new AlertDialog.Builder(this).setTitle(t("Sleep timer","Kipima muda"))
            .setItems(choices,(d,i)->{if(service!=null)service.setTimer(minutes[i]);}).show();
    }
    private void updateTimer(){
        int n=service==null?0:service.remaining();
        timerIcon.setText(n==0?"":n+"m");
        if(timerText!=null)timerText.setText(n==0?t("Sleep timer","Kipima muda"):t("Sleep in ","Zima baada ya dakika ")+n+(store.sw?"":" min"));
    }
    private TextView timerText;
    void expand(){
        if(current()==null)return;
        keyboard(false,null);expanded=true;page.setVisibility(View.GONE);player.setVisibility(View.VISIBLE);renderPlayer();
    }
    void collapse(){
        expanded=false;timerText=null;
        player.setVisibility(View.GONE);page.setVisibility(View.VISIBLE);
    }
    private TextView center(String value,int size,int color){
        TextView v=text(value,size,color,true);v.setGravity(Gravity.CENTER);
        v.setSingleLine(false);v.setMaxLines(2);return v;
    }
    private void renderPlayer(){
        RadioStation s=current();if(s==null)return;
        page.setVisibility(View.GONE);player.setVisibility(View.VISIBLE);
        player.removeAllViews();
        LinearLayout panel=box(true);panel.setGravity(Gravity.CENTER_HORIZONTAL);pad(panel,20,16);
        player.addView(panel,-1,-2);
        LinearLayout top=box(false);panel.addView(top,-1,dp(56));
        top.addView(button(DOWN,TEXT,48,26,t("Minimize","Punguza"),v->collapse()));
        TextView heading=center(t("NOW PLAYING","INACHEZA"),13,MUTED);
        heading.setLetterSpacing(.14f);weight(top,heading);
        top.addView(browser.favorite(s));
        weight(panel,new Space(this));
        gap(panel,14);
        int width=getResources().getConfiguration().screenWidthDp;
        int diameter=Math.min(Math.max(170,width-95),300);
        RadioArt disc=art(DIAL,0,diameter);disc.station(s);panel.addView(disc);
        gap(panel,26);
        TextView live=center((playing(s.id)?t("●  LIVE   ·   ","●  HEWANI   ·   "):"")
            +Directory.region(s.region,store.sw).toUpperCase(Locale.ROOT),12,MINT);
        live.setLetterSpacing(.12f);panel.addView(live);
        gap(panel,9);
        TextView name=center(s.name,28,TEXT);name.setTypeface(Typeface.DEFAULT_BOLD);panel.addView(name);
        gap(panel,5);panel.addView(center(service.status(),16,MUTED));
        gap(panel,30);
        LinearLayout controls=box(false);controls.setGravity(Gravity.CENTER);panel.addView(controls,-1,dp(82));
        controls.addView(skipButton(-1,56));gap(controls,23);controls.addView(playButton(76));
        gap(controls,23);controls.addView(skipButton(1,56));
        weight(panel,new Space(this));gap(panel,24);
        LinearLayout actions=box(false);actions.setGravity(Gravity.CENTER);panel.addView(actions,-1,dp(60));
        timerText=center("",14,MINT);timerText.setOnClickListener(v->timer());
        actions.addView(button(TIMER,MINT,42,22,t("Sleep timer","Kipima muda"),v->timer()));
        actions.addView(timerText);gap(actions,14);
        actions.addView(button(STOP,TEXT,42,22,t("Stop","Zima"),v->service.stop()));
        TextView stop=center(t("Stop","Zima"),14,TEXT);stop.setOnClickListener(v->service.stop());actions.addView(stop);
        updateTimer();
    }
    List<String> visible(){return new ArrayList<>(browser.visible);}
}
