package nz.oi.listen;

import android.app.*;
import android.content.Intent;
import android.media.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;

public final class ListenService extends Service {
    static volatile boolean running, ready;
    static volatile long until, lastEvent, voiceTime;
    static volatile float db = -100, limit = -55;
    static volatile String issue = "", media = "";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private PowerManager.WakeLock cpu;
    private Options options;
    private Notices notices;
    private Music music;
    private volatile int generation;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        notices = new Notices(this);
        options = new Options(this);
        music = new Music(this, options);
        cpu = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Oi:monitor");
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if ("start".equals(action) && !running) {
            issue = media = "";
            try {
                notices.clearIssue();
                cpu.setReferenceCounted(false);
                main.post(renew);
                running = true;
                begin();
                main.post(ticker);
            } catch (RuntimeException denied) {
                issue = "Couldn’t start. Open Oi and check microphone access.";
                stopSelf();
            }
        } else if (!running || "stop".equals(action)) {
            stopSelf();
        } else if ("5".equals(action) || "15".equals(action)) {
            until = SystemClock.elapsedRealtime() + Integer.parseInt(action) * 60000L;
            generation++;
            ready = false;
            voiceTime = 0;
            db = -100;
            notices.dismiss();
            music.stop();
            startForeground(Notices.STATUS, notices.status(true));
        } else if ("resume".equals(action) && until != 0) begin();
        return START_NOT_STICKY;
    }

    private void begin() {
        until = voiceTime = 0;
        ready = false;
        startForeground(Notices.STATUS, notices.status(false));
        int token = ++generation;
        reader.execute(() -> listen(token));
    }

    private final Runnable renew = new Runnable() {
        public void run() {
            if (!running) return;
            cpu.acquire(20 * 60_000L);
            main.postDelayed(this, 15 * 60_000L);
        }
    };

    private final Runnable ticker = new Runnable() {
        public void run() {
            if (!running) return;
            if (until != 0 && SystemClock.elapsedRealtime() >= until) begin();
            if (until == 0) music.tick(voiceTime);
            main.postDelayed(this, until == 0 ? 90 : 1000);
        }
    };

    private void fire(long event, int token) {
        if (generation != token) return;
        lastEvent = event;
        if (options.on("notify")) notices.speech(event, null, false, true);
        if (options.on("vibrate")) Notices.buzz(this, options.value("pattern"));
        media = music.alert();
    }

    private void listen(int token) {
        AudioRecord mic = null;
        Captions captions = null;
        String problem = "Couldn’t load the speech detector.";
        try (InputStream data = getAssets().open("silero.onnx"); Silero detector = new Silero(data.readAllBytes())) {
            problem = "Phone mic unavailable. Check access, calls and other recording apps.";
            AudioManager audio = getSystemService(AudioManager.class);
            AudioDeviceInfo builtIn = null;
            for (var input : audio.getDevices(AudioManager.GET_DEVICES_INPUTS))
                if (input.getType() == AudioDeviceInfo.TYPE_BUILTIN_MIC) { builtIn = input; break; }
            if (builtIn == null || audio.isMicrophoneMute()) throw new IOException();
            int minimum = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED) throw new IOException();
            mic = new AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(16000)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(16384, minimum * 2)).build();
            if (!mic.setPreferredDevice(builtIn)) throw new IOException();
            if (generation != token) return;
            mic.startRecording();
            var gate = new Gate();
            short[] frame = new short[512];
            int frames = 0;
            while (generation == token) {
                problem = "Microphone stopped. Check access and start listening again.";
                int filled = 0;
                while (filled < frame.length) {
                    int n = mic.read(frame, filled, frame.length - filled, AudioRecord.READ_BLOCKING);
                    if (n <= 0) throw new IOException();
                    filled += n;
                }
                if (generation != token) break;
                if (frames++ % 8 == 0) {
                    var actual = mic.getRoutedDevice();
                    var config = mic.getActiveRecordingConfiguration();
                    problem = "Listening stopped. The phone mic was muted, busy or rerouted.";
                    if (actual == null || actual.getType() != AudioDeviceInfo.TYPE_BUILTIN_MIC ||
                            audio.isMicrophoneMute() || (config != null && config.isClientSilenced()))
                        throw new IOException();
                }
                problem = "Speech detection interrupted. Try starting again.";
                long now = SystemClock.elapsedRealtime();
                float level = Gate.level(frame);
                boolean alert = gate.accept(detector.score(frame), level, now, options.value("sensitivity"),
                        options.value("duration"), options.value("minimum"), options.on("adaptive"), options.value("cooldown"));
                if (generation != token) break;
                ready = true;
                db = level;
                limit = gate.threshold;
                if (gate.voice) voiceTime = now;
                long event = System.currentTimeMillis();
                if (alert) main.post(() -> fire(event, token));
                if (options.on("notify") && options.on("caption")) {
                    if (captions == null) captions = new Captions(this, (id, text) -> main.post(() -> {
                        if (token != generation || id != lastEvent || !options.on("caption") || !options.on("notify")) return;
                        if (text == null) issue = "Transcription unavailable. Speech alerts still work.";
                        else if (!text.isBlank()) notices.speech(id, text, false, true);
                    }));
                    captions.frame(frame, gate.voice, alert, event, now);
                } else if (captions != null) {
                    captions.close();
                    captions = null;
                }
            }
        } catch (Exception | LinkageError failure) {
            String reason = problem;
            main.post(() -> {
                if (generation == token) { issue = reason; notices.interrupted(reason); stopSelf(); }
            });
        } finally {
            if (mic != null) mic.release();
            if (captions != null) captions.close();
        }
    }

    @Override public void onDestroy() {
        generation++;
        running = ready = false;
        until = voiceTime = 0;
        db = -100;
        main.removeCallbacksAndMessages(null);
        reader.shutdown();
        music.release();
        if (cpu.isHeld()) cpu.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
