package dev.felisanod.melodi;

import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Native queue and timed text beside (or below) the visible player. */
final class NowPlaying {
    final MainActivity app;
    final FrameLayout video;
    final LinearLayout panel;
    final TextView lyricTab,queueTab,status,empty;
    final ListView list;
    private boolean queueMode;
    private final ArrayList<Integer> stamps=new ArrayList<>();
    private int selected=-1;
    private long manualUntil;
    private boolean scrolling;

    NowPlaying(MainActivity a,LinearLayout parent,LinearLayout content,boolean wide){
        app=a;
        video=new FrameLayout(a);
        video.setVisibility(View.GONE);
        int width=a.getResources().getConfiguration().screenWidthDp;
        int height=a.dp(Math.max(202,Math.min(290,(width-24)*9/16)));
        parent.addView(video,0,wide?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,height));
        panel=a.box(true);
        panel.setVisibility(View.GONE);
        content.addView(panel,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout tabs=a.box(false);
        panel.addView(tabs);
        a.action(tabs,"‹ Library",v->back());
        lyricTab=a.action(tabs,"Lyrics",v->select(false));
        queueTab=a.action(tabs,"Queue",v->select(true));
        a.action(tabs,"Options",v->a.lyricOptions());
        status=a.label(panel,"",13,a.RED,false);
        status.setSingleLine(false);status.setMaxLines(2);status.setVisibility(View.GONE);
        status.setOnClickListener(v->{if(a.videoFailed)a.play(a.current);});
        empty=a.label(panel,"",16,a.MUTED,false);
        empty.setSingleLine(false);empty.setGravity(Gravity.CENTER);
        empty.setLayoutParams(new LinearLayout.LayoutParams(-1,0,1));
        empty.setOnClickListener(v->a.lyricOptions());
        list=new ListView(a);
        list.setDivider(null);
        list.setAdapter(entries);
        list.setOnScrollListener(new AbsListView.OnScrollListener(){
            public void onScroll(AbsListView v,int first,int visible,int total){}
            public void onScrollStateChanged(AbsListView v,int mode){
                if(mode==SCROLL_STATE_TOUCH_SCROLL)scrolling=true;
                if(mode==SCROLL_STATE_IDLE&&scrolling){
                    scrolling=false;manualUntil=SystemClock.uptimeMillis()+3500;
                    list.postDelayed(()->{if(!manual()&&!queueMode)center();},3600);
                }
            }
        });
        list.setOnItemClickListener((p,v,index,id)->{
            if(queueMode)a.play(a.queue.get(index));
            else{
                manualUntil=0;
                a.seekTo(Math.max(0,stamps.get(index)-a.lyricOffset));
            }
        });
        panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
    }

    private final BaseAdapter entries=new BaseAdapter(){
        public int getCount(){return queueMode?app.queue.size():stamps.size();}
        public Object getItem(int i){return queueMode?app.queue.get(i):stamps.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            TextView row=old==null?new TextView(app):(TextView)old;
            int inset=app.dp(12);
            row.setPadding(inset,inset,inset,inset);
            row.setMinHeight(app.dp(48));
            row.setTextSize(queueMode?16:20);
            row.setTypeface(Typeface.DEFAULT,queueMode?Typeface.NORMAL:Typeface.BOLD);
            row.setTextColor(i==selected?app.RED:app.MUTED);
            if(queueMode)row.setText((i+1)+"   "+app.name(app.queue.get(i)));
            else{
                String words=app.lines.get(stamps.get(i));
                row.setText(words==null||words.isEmpty()?"♪":words);
            }
            return row;
        }
    };
    boolean shown(){return panel.getVisibility()==View.VISIBLE;}
    boolean manual(){return scrolling||SystemClock.uptimeMillis()<manualUntil;}
    void open(boolean hasVideo){
        app.browser.setVisibility(View.GONE);
        panel.setVisibility(View.VISIBLE);
        video.setVisibility(hasVideo?View.VISIBLE:View.GONE);
        select(false);
    }
    void message(String s){
        status.setText(s);
        status.setVisibility(s.isEmpty()?View.GONE:View.VISIBLE);
    }
    void back(){
        if(app.video!=null||app.videoFailed){
            app.release();app.current="";app.title.setText("Nothing playing");app.resetProgress();
        }
        hide();
        app.render();
    }
    void hide(){
        video.setVisibility(View.GONE);
        panel.setVisibility(View.GONE);
        app.browser.setVisibility(View.VISIBLE);
        message("");
    }
    void select(boolean queue){
        queueMode=queue;
        manualUntil=0;scrolling=false;
        lyricTab.setTextColor(queue?app.MUTED:app.RED);
        queueTab.setTextColor(queue?app.RED:app.MUTED);
        refresh();
    }
    void refresh(){
        if(!shown())return;
        stamps.clear();
        stamps.addAll(app.lines.keySet());
        selected=queueMode?app.queue.indexOf(app.current):-1;
        lyricTab.setText(!queueMode&&app.lyricStatus.equals("LRCLIB")?"LRCLIB":"Lyrics");
        empty.setText(queueMode?"Queue is empty":app.lyricStatus);
        empty.setVisibility(entries.isEmpty()?View.VISIBLE:View.GONE);
        list.setVisibility(entries.isEmpty()?View.GONE:View.VISIBLE);
        entries.notifyDataSetChanged();
        if(selected>=0)list.post(this::center);
        else list.setSelection(0);
    }
    private void center(){
        if(shown()&&selected>=0&&!manual())list.setSelectionFromTop(selected,Math.max(0,list.getHeight()/2-app.dp(26)));
    }
    void highlight(Integer stamp){
        if(!shown()||queueMode)return;
        int row=stamp==null?-1:Collections.binarySearch(stamps,stamp);
        if(row==selected)return;
        selected=row;
        entries.notifyDataSetChanged();
        if(row<0&&!manual())list.setSelection(0);
        else center();
    }
}
