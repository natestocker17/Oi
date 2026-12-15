package nz.oi.listen;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.IntFunction;
import static android.view.ViewGroup.LayoutParams.*;

public final class MainActivity extends Activity {
    private static final int INK=0xff1e1d35, SUB=0xff67677e, BRAND=0xff5841ce, PALE=0xffedeaff,
            BG=0xfff6f6fb, WHITE=Color.WHITE, DARK=0xff252044, DIM=0xffc9c6e1, LIME=0xffdfff88;
    private static final String[] KEYS={"notify","vibrate","duck","pause","chime"};
    private static final String[] LABELS={"Notify","Vibrate","Lower","Pause","Chime"};
    private Options opt;
    private Notices notices;
    private int page;
    private LinearLayout root, content, primary, extra;
    private TextView stopSnooze;
    private ScrollView scroll;
    private TextView headline, status, level, last, warning, buttonText, detail, meter;
    private Art wave;
    private String buttonState="";
    private boolean visible;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setDecorFitsSystemWindows(false);
        opt = new Options(this);
        notices = new Notices(this);
        root = column();
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets pad=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(pad.left,pad.top,pad.right,pad.bottom);
            return insets;
        });
        setContentView(root);
        page=state==null ? 0 : state.getInt("page");
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("page",page);
        super.onSaveInstanceState(state);
    }

    @Override protected void onResume() {
        super.onResume();
        visible=true;
        drawPage(page,true);
        ui.post(update);
    }

    @Override protected void onPause() {
        visible=false;
        ui.removeCallbacks(update);
        super.onPause();
    }

    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private LinearLayout column() {
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }
    private LinearLayout row() {
        LinearLayout box=new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }
    private GradientDrawable rounded(int tint,int radius) {
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(tint); shape.setCornerRadius(dp(radius)); return shape;
    }
    private void pad(View v,int x,int y) { v.setPadding(dp(x),dp(y),dp(x),dp(y)); }
    private void add(LinearLayout box,View v,int w,int h,float weight) {
        box.addView(v,new LinearLayout.LayoutParams(w>0?dp(w):w,h>0?dp(h):h,weight));
    }
    private void line(LinearLayout box,View v) { add(box,v,MATCH_PARENT,WRAP_CONTENT,0); }
    private void gap(LinearLayout box,int n) { add(box,new Space(this),n,n,0); }
    private TextView text(String label,int size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(label); t.setTextColor(color); t.setTextSize(size);
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF,bold?650:400,false));
        t.setGravity(Gravity.CENTER_VERTICAL);
        if(size>=24)t.setLetterSpacing(-.035f);
        t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(2),1);
        return t;
    }
    private void click(View v,int tint,int radius,Runnable action) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x235e4dcc),rounded(tint,radius),null));
        v.setFocusable(true);
        v.setOnClickListener(view->action.run());
    }
    private TextView link(String name,Runnable action) {
        TextView v=text(name,14,BRAND,true);
        v.setGravity(Gravity.CENTER);
        v.setMinHeight(dp(48)); pad(v,8,4);
        click(v,Color.TRANSPARENT,14,action);
        return v;
    }
    private LinearLayout card(LinearLayout parent,int bg) {
        LinearLayout box=column();
        box.setBackground(rounded(bg,24)); pad(box,19,18);
        line(parent,box); return box;
    }
    private void note(LinearLayout box,String label) {
        gap(box,6);
        TextView v=text(label,14,SUB,false);
        v.setLineSpacing(dp(3),1);
        line(box,v);
    }

    private void drawPage(int to,boolean keep) {
        int y=keep && scroll!=null?scroll.getScrollY():0;
        page=to;
        root.removeAllViews();
        scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        content=column();
        pad(content,20,12);
        scroll.addView(content,new ScrollView.LayoutParams(MATCH_PARENT,WRAP_CONTENT));
        add(root,scroll,MATCH_PARENT,0,1);
        LinearLayout head=row();
        if(page==0) {
            Art mark=new Art(this,"logo",BRAND);
            add(head,mark,31,31,0); gap(head,8);
        }
        add(head,text(new String[]{"Oi","Detection","Alerts"}[page],32,INK,true),0,WRAP_CONTENT,1);
        LinearLayout info=row(); info.setGravity(Gravity.CENTER);
        add(info,new Art(this,"info",SUB),24,24,0);
        info.setContentDescription("About Oi and permissions");
        click(info,Color.TRANSPARENT,24,this::about);
        add(head,info,48,48,0);
        line(content,head); gap(content,14);
        switch(page) { case 0 -> home(); case 1 -> detection(); default -> actions(); }
        gap(content,12);
        LinearLayout nav=row();
        nav.setBackgroundColor(WHITE); pad(nav,10,9);
        for(int i=0;i<3;i++) {
            int tab=i; boolean selected=i==page;
            LinearLayout item=column(); item.setGravity(Gravity.CENTER);
            LinearLayout chip=row(); chip.setGravity(Gravity.CENTER);
            if(selected) chip.setBackground(rounded(PALE,24));
            add(chip,new Art(this,new String[]{"listen","detection","notify"}[i],selected?BRAND:SUB),23,23,0);
            add(item,chip,64,32,0); gap(item,3);
            add(item,text(new String[]{"Listen","Detection","Alerts"}[i],12,selected?BRAND:SUB,selected),WRAP_CONTENT,WRAP_CONTENT,0);
            item.setSelected(selected);
            click(item,Color.TRANSPARENT,18,()->drawPage(tab,false));
            add(nav,item,0,WRAP_CONTENT,1);
        }
        line(root,nav);
        scroll.post(()->scroll.scrollTo(0,y));
        refresh();
    }

    private void home() {
        LinearLayout hero=card(content,DARK);
        LinearLayout top=row();
        add(top,new Art(this,"mic",DIM),18,18,0); gap(top,6);
        add(top,text("Phone mic",14,DIM,true),0,WRAP_CONTENT,1);
        status=text("",12,LIME,true); status.setBackground(rounded(0xff393458,16)); pad(status,11,6);
        top.addView(status); line(hero,top);
        gap(hero,21);
        headline=text("",29,WHITE,true); headline.setGravity(Gravity.CENTER); line(hero,headline);
        gap(hero,8);
        wave=new Art(this,"wave",WHITE);
        add(hero,wave,MATCH_PARENT,90,0); gap(hero,7);
        level=text("",13,DIM,false); level.setGravity(Gravity.CENTER); line(hero,level);
        gap(hero,21);
        primary=row(); primary.setGravity(Gravity.CENTER); primary.setMinimumHeight(dp(56));
        click(primary,LIME,18,this::startOrStop);
        line(hero,primary);
        extra=row(); extra.setGravity(Gravity.CENTER);
        for(String minutes:new String[]{"5","15"}) {
            TextView snooze=link("Snooze "+minutes+" min",()->command(minutes));
            snooze.setTextColor(WHITE);
            add(extra,snooze,0,WRAP_CONTENT,1);
        }
        line(hero,extra);
        stopSnooze=link("Stop listening",()->command("stop"));
        stopSnooze.setTextColor(WHITE);
        line(hero,stopSnooze);
        buttonState="";
        warning=text("",14,0xff973917,true); pad(warning,4,10); line(content,warning);
        gap(content,12);
        LinearLayout title=row();
        add(title,text("Alert actions",19,INK,true),0,WRAP_CONTENT,1);
        title.addView(link("Edit",()->drawPage(2,false)));
        line(content,title); gap(content,3);
        LinearLayout strip=row(); pad(strip,6,16);
        click(strip,WHITE,22,()->drawPage(2,false));
        for(int i=0;i<KEYS.length;i++) {
            boolean active=opt.on(KEYS[i]);
            LinearLayout item=column(); item.setGravity(Gravity.CENTER);
            LinearLayout icon=row(); icon.setGravity(Gravity.CENTER);
            icon.setBackground(rounded(active?PALE:BG,16));
            add(icon,new Art(this,KEYS[i],active?BRAND:0xff888899),23,23,0);
            add(item,icon,43,43,0); gap(item,7);
            add(item,text(LABELS[i],12,active?BRAND:SUB,active),WRAP_CONTENT,WRAP_CONTENT,0);
            item.setContentDescription(LABELS[i]+(active?" enabled":" disabled"));
            add(strip,item,0,WRAP_CONTENT,1);
        }
        line(content,strip); gap(content,15);
        LinearLayout recent=row(); recent.setBackground(rounded(WHITE,22)); pad(recent,16,13);
        add(recent,new Art(this,"clock",SUB),22,22,0); gap(recent,12);
        LinearLayout history=column();
        line(history,text("Last alert",15,INK,true)); gap(history,4);
        last=text("",13,SUB,false); line(history,last);
        add(recent,history,0,WRAP_CONTENT,1);
        recent.addView(link("Test alert",this::test));
        line(content,recent);
        detail=text("",13,SUB,false); pad(detail,4,10); line(content,detail);
    }

    private void refresh() {
        boolean active=ListenService.running, paused=ListenService.until!=0;
        long now=SystemClock.elapsedRealtime();
        if(page==1) {
            meter.setText(ListenService.ready ? Math.round(ListenService.db)+" dBFS   ·   Trigger above "+Math.round(ListenService.limit)+" dBFS"
                    : "Start listening to see live levels");
            return;
        }
        if(page!=0) return;
        boolean speech=ListenService.voiceTime>0 && now-ListenService.voiceTime<600;
        status.setText(!active?"OFF":paused?"SNOOZED":ListenService.ready?"●  LIVE":"STARTING");
        status.setTextColor(active?LIME:DIM);
        headline.setText(!active?"Ready to listen":paused?"Snoozed":speech?"Hearing speech":ListenService.ready?"Listening":"Starting…");
        wave.sample(ListenService.db);
        long seconds=Math.max(0,(ListenService.until-now+999)/1000);
        level.setText(!active?"On-device detection  ·  No audio saved":paused?
                String.format(Locale.getDefault(),"Mic off  ·  Resumes in %d:%02d",seconds/60,seconds%60):
                ListenService.ready?Math.round(ListenService.db)+" dBFS  ·  Phone microphone":"Checking microphone…");
        String label=!active?"Start listening":paused?"Resume listening":"Stop listening";
        if(!label.equals(buttonState)) {
            buttonState=label;
            primary.removeAllViews();
            add(primary,new Art(this,active&&!paused?"stop":"mic",DARK),21,21,0); gap(primary,8);
            buttonText=text(label,17,DARK,true); primary.addView(buttonText);
            primary.setContentDescription(label);
            extra.setVisibility(active&&!paused?View.VISIBLE:View.GONE);
            stopSnooze.setVisibility(paused?View.VISIBLE:View.GONE);
        }
        String error=ListenService.issue;
        if(error.isEmpty() && opt.on("notify") && (active || opt.on("asked")) && !notices.allowed()) error="Speech notifications are off in Android. See Alerts to allow them.";
        if(error.isEmpty() && Arrays.stream(KEYS).noneMatch(opt::on)) error="All alert actions are off. Tap Edit to choose one.";
        warning.setText(error); warning.setVisibility(error.isEmpty()?View.GONE:View.VISIBLE);
        last.setText(ListenService.lastEvent==0?"No speech alerts yet":
                DateFormat.getTimeFormat(this).format(new Date(ListenService.lastEvent)));
        detail.setText(ListenService.media);
    }

    private final Runnable update=new Runnable() {
        public void run() { if(visible) { refresh(); ui.postDelayed(this,120); } }
    };

    private void slider(LinearLayout box,String title,String key,int min,int max,int step,IntFunction<String> format) {
        gap(box,16);
        LinearLayout titleRow=row();
        add(titleRow,text(title,15,INK,true),0,WRAP_CONTENT,1);
        TextView value=text(format.apply(opt.value(key)),14,BRAND,true);
        titleRow.addView(value); line(box,titleRow);
        SeekBar bar=new SeekBar(this);
        bar.setMax((max-min)/step);
        bar.setProgress((opt.value(key)-min)/step);
        bar.setContentDescription(title);
        bar.setStateDescription(value.getText());
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar view) {}
            public void onStopTrackingTouch(SeekBar view) {}
            public void onProgressChanged(SeekBar view,int progress,boolean user) {
                int v=min+step*progress;
                value.setText(format.apply(v)); view.setStateDescription(value.getText());
                if(user) opt.prefs.edit().putInt(key,v).apply();
            }
        });
        add(box,bar,MATCH_PARENT,48,0);
    }

    private void toggle(LinearLayout box,String title,String key) {
        Switch sw=new Switch(this);
        sw.setText(title); sw.setTextSize(16); sw.setTextColor(INK);
        sw.setTypeface(Typeface.create(Typeface.SANS_SERIF,650,false));
        sw.setSwitchPadding(dp(12)); sw.setMinHeight(dp(48)); sw.setChecked(opt.on(key));
        sw.setOnCheckedChangeListener((v,enabled)->{
            opt.prefs.edit().putBoolean(key,enabled).apply();
            if(!enabled && (key.equals("notify") || key.equals("caption"))) notices.dismiss();
            drawPage(page,true);
            if(enabled && key.equals("notify")) askNotifications();
            if(enabled && key.equals("pause") && !hasAccess()) explainAccess();
        });
        line(box,sw);
    }

    private void detection() {
        LinearLayout live=card(content,DARK);
        line(live,text("Phone microphone",17,WHITE,true)); gap(live,6);
        meter=text("",14,DIM,false); line(live,meter);
        gap(content,14);
        LinearLayout box=card(content,WHITE);
        line(box,text("Speech filter",20,INK,true));
        note(box,"Raise sensitivity for distant voices. Lower it if household sounds trigger alerts.");
        slider(box,"Sensitivity","sensitivity",0,100,1,n->n+"%");
        slider(box,"Minimum speech","duration",80,2000,40,n->n+" ms");
        slider(box,"Minimum level","minimum",-80,-15,1,n->n+" dBFS");
        note(box,"More negative levels let quieter speech through. dBFS measures the digital mic signal.");
        gap(box,12);
        toggle(box,"Adapt to room noise","adaptive");
        note(box,"Keep the trigger about 6 dB above background noise, with your minimum as the lower limit.");
        gap(content,14);
        LinearLayout timing=card(content,WHITE);
        slider(timing,"Alert cooldown","cooldown",0,180,1,n->n+" s");
        note(timing,"One alert per conversation. Oi also waits for four seconds of quiet before rearming.");
        line(content,link("Reset detection settings",()->{
            var edit=opt.prefs.edit();
            for(String k:new String[]{"sensitivity","duration","minimum","adaptive","cooldown"}) edit.remove(k);
            edit.apply(); drawPage(1,true);
        }));
    }

    private LinearLayout option(String name,String key) {
        LinearLayout box=card(content,WHITE);
        toggle(box,name,key); gap(content,13); return box;
    }

    private void actions() {
        LinearLayout phone=option("Phone notification","notify");
        if(opt.on("notify")) {
            note(phone,"Mirror Oi in your watch app for wrist alerts. Watch vibration follows its own settings.");
            line(phone,link(notices.allowed()?"Speech notification settings":"Allow speech notifications",()->{
                if(denied(Manifest.permission.POST_NOTIFICATIONS) && (!opt.on("asked") || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
                    askNotifications(); return;
                }
                Intent intent=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());
                if(notices.allowed()) intent.setAction(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_CHANNEL_ID,Notices.EVENTS);
                startActivity(intent);
            }));
            toggle(phone,"English transcript","caption");
            note(phone,"Add an offline estimate of the first phrase. Words may appear on your watch or lock screen. Uses extra memory.");
        }
        LinearLayout vibration=option("Phone vibration","vibrate");
        if(opt.on("vibrate")) {
            String[] patterns={"Double tap","Long pulse","Three taps"};
            line(vibration,link("Pattern · "+patterns[opt.value("pattern")],()->new AlertDialog.Builder(this)
                    .setTitle("Vibration pattern").setSingleChoiceItems(patterns,opt.value("pattern"),(dialog,i)->{
                        opt.prefs.edit().putInt("pattern",i).apply();
                        Notices.buzz(this,i); dialog.dismiss(); drawPage(2,true);
                    }).show()));
        }
        LinearLayout duck=option("Lower music volume","duck");
        if(opt.on("duck")) {
            slider(duck,"Reduction","reduction",10,100,1,n->n+"%");
            slider(duck,"Restore after quiet","delay",1,30,1,n->n+" s");
            note(duck,"Uses Android media volume on a single headphone or USB output. Changing volume or output cancels restoration.");
        }
        LinearLayout pause=option("Pause music","pause");
        if(opt.on("pause")) {
            note(pause,"Pauses a compatible local player on headphones. Pause takes priority. Lower volume is the fallback if no player is available.");
            line(pause,link(hasAccess()?"Manage notification access":"Grant notification access",this::explainAccess));
            toggle(pause,"Resume automatically","resume");
            if(opt.on("resume")) {
                slider(pause,"Resume after quiet","resumeDelay",1,30,1,n->n+" s");
                note(pause,"Only after a confirmed pause on the same track and output. Android cannot report every user action. Leave off for manual control.");
            }
        }
        LinearLayout chime=option("Audible chime","chime");
        if(opt.on("chime")) {
            slider(chime,"Chime volume","chimeLevel",1,100,1,n->n+"%");
            note(chime,"Plays softly on the media output, including the phone speaker if disconnected. Follows reduced or muted volume.");
        }
        line(content,link("Test alert",this::test));
    }

    private void test() {
        if(opt.on("notify") && denied(Manifest.permission.POST_NOTIFICATIONS)) { askNotifications(); return; }
        if(opt.on("notify")) notices.speech(System.currentTimeMillis(),null,true,ListenService.running);
        if(opt.on("vibrate")) Notices.buzz(this,opt.value("pattern"));
        if(opt.on("chime")) Music.preview(this,opt);
        Toast.makeText(this,"Test uses enabled notification, vibration and chime only.",Toast.LENGTH_SHORT).show();
    }

    private void about() {
        new AlertDialog.Builder(this).setTitle("About Oi").setMessage(
                "Oi listens through the phone mic until you stop it. It can continue with your screen locked. Continuous detection uses battery.\n\n"+
                "Audio stays in memory. Oi has no internet permission. Optional English text goes into Android notifications, where your phone or watch may keep a history.\n\n"+
                "Voices on TV or from a speaker can trigger Oi. Test with someone calling from another room.\n\n"+
                "Speech detection by Silero VAD with ONNX Runtime. Offline English by Vosk and JNA.")
                .setPositiveButton("Done",null).setNeutralButton("Licences",(d,i)->licenses()).show();
    }

    private void licenses() {
        StringBuilder notes=new StringBuilder("Silero VAD and ONNX Runtime · MIT\nVosk, its small US English model and JNA · Apache 2.0\n\n");
        for(String name:new String[]{"SILERO-LICENSE.txt","ONNX-LICENSE.txt","APACHE-2.0.txt"}) {
            try(var source=getAssets().open(name)) { notes.append(new String(source.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).append("\n"); }
            catch(java.io.IOException ignored) {}
        }
        new AlertDialog.Builder(this).setTitle("Open source licences").setMessage(notes).setPositiveButton("Done",null).show();
    }

    private boolean hasAccess() {
        return getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(new ComponentName(this,PlaybackAccess.class));
    }

    private void explainAccess() {
        new AlertDialog.Builder(this).setTitle("Media controls")
                .setMessage("Android requires notification access to control other apps’ media sessions. This is broad access. Oi uses it to find the player and check track and playback changes. It doesn't read your notification messages.\n\nIn Settings, select Oi media controls. You can skip this and use volume reduction.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Open settings",(dialog,which)->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))).show();
    }

    private boolean denied(String permission) { return checkSelfPermission(permission)!=PackageManager.PERMISSION_GRANTED; }
    private void askNotifications() {
        if(denied(Manifest.permission.POST_NOTIFICATIONS)) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},2);
    }
    private void command(String action) {
        Intent i=new Intent(this,ListenService.class).setAction(action);
        if(action.equals("start")) startForegroundService(i);
        else startService(i);
    }
    private void startOrStop() {
        if(ListenService.running) { command(ListenService.until==0?"stop":"resume"); return; }
        ArrayList<String> permissions=new ArrayList<>();
        if(denied(Manifest.permission.RECORD_AUDIO)) permissions.add(Manifest.permission.RECORD_AUDIO);
        if(opt.on("notify") && denied(Manifest.permission.POST_NOTIFICATIONS)) permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        if(!permissions.isEmpty()) requestPermissions(permissions.toArray(new String[0]),1);
        else command("start");
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        opt.prefs.edit().putBoolean("asked",true).apply();
        if(code!=1 || results.length==0) return;
        if(!denied(Manifest.permission.RECORD_AUDIO)) command("start");
        else new AlertDialog.Builder(this).setTitle("Microphone access needed")
                .setMessage("To listen for voices, allow microphone use while using Oi.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Settings",(dialog,which)->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:"+getPackageName())))).show();
    }
}
