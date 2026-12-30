package dev.felisanod.melodi;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Color;
import android.os.SystemClock;
import android.view.ViewGroup;
import android.webkit.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Owns one visible YouTube IFrame instance. Android never receives the media URL. */
final class EmbeddedPlayer {
    interface Listener {
        void update(int state,int position,int duration,boolean blocked,String shareUrl);
        void error(String reason);
    }
    private final WebView view;
    private final Listener listener;
    private final long deadline=SystemClock.elapsedRealtime()+30000;
    private boolean destroyed, polling, initialized, failed;
    int state=-1;

    @SuppressLint("SetJavaScriptEnabled")
    EmbeddedPlayer(Activity activity,ViewGroup container,String id,Listener listener) throws IOException {
        if(!id.matches("[A-Za-z0-9_-]{11}"))throw new IOException("Invalid video ID");
        this.listener=listener;
        StringBuilder page=new StringBuilder();
        try(BufferedReader input=new BufferedReader(new InputStreamReader(
                activity.getAssets().open("player.html"),StandardCharsets.UTF_8))){
            String line;
            while((line=input.readLine())!=null)page.append(line).append('\n');
        }
        view=new WebView(activity);
        view.setBackgroundColor(Color.BLACK);
        WebSettings settings=view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setMediaPlaybackRequiresUserGesture(false);
        view.setWebChromeClient(new WebChromeClient());
        view.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){
                // Keep the trusted local shell in the main frame.
                return request.isForMainFrame();
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
                if(r.isForMainFrame())fail(-1);
            }
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){
                close();
                fail(-1);
                return true;
            }
        });
        container.addView(view,ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);
        String origin="https://"+activity.getPackageName()+"/";
        view.loadDataWithBaseURL(origin,page.toString().replace("__VIDEO_ID__",id),"text/html","UTF-8",null);
    }

    private void fail(int code){
        if(failed)return;
        failed=true;
        String message;
        switch(code){
            case 101: case 150: message="This owner does not allow embedded playback.";break;
            case 100: message="Video unavailable or private.";break;
            case 153: message="YouTube could not verify this app.";break;
            case -1: message="Could not load YouTube. Check your connection.";break;
            default: message="YouTube playback error "+code+".";
        }
        listener.error(message);
    }
    void poll(){
        if(destroyed||failed||polling)return;
        if(!initialized&&SystemClock.elapsedRealtime()>deadline){fail(-1);return;}
        polling=true;
        view.evaluateJavascript("typeof snapshot==='function'?snapshot():null",raw->{
            polling=false;
            if(destroyed||failed||raw==null||"null".equals(raw))return;
            try{
                JSONObject data=new JSONObject(raw);
                if(data.optInt("error")!=0){fail(data.optInt("error"));return;}
                if(!data.optBoolean("ready"))return;
                initialized=true;
                state=data.optInt("state",-1);
                listener.update(state,millis(data,"time"),millis(data,"duration"),
                    data.optBoolean("blocked"),data.optString("url",""));
            }catch(JSONException ignored){/* The next poll can run after navigation settles. */}
        });
    }
    private int millis(JSONObject data,String k){
        return (int)Math.max(0,data.optDouble(k,0)*1000);
    }
    private void command(String command){
        if(!destroyed&&!failed)view.evaluateJavascript("if(typeof ready!=='undefined' && ready){player."+command+";}",null);
    }
    void toggle(){command(state==1||state==3?"pauseVideo()":"playVideo()");}
    void seek(int ms){command("seekTo("+Math.max(0,ms)/1000.0+",true)");}
    void rate(float speed){command("setPlaybackRate("+speed+")");}
    void replay(){command("seekTo(0,true);player.playVideo()");}
    void foreground(boolean active){
        if(destroyed)return;
        if(active)view.onResume();
        view.evaluateJavascript("if(typeof setForeground==='function')setForeground("+active+")",null);
        if(!active)view.onPause();
    }
    void close(){
        if(destroyed)return;
        destroyed=true;
        if(view.getParent() instanceof ViewGroup)((ViewGroup)view.getParent()).removeView(view);
        view.destroy();
    }
}
