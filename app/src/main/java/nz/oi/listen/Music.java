package nz.oi.listen;

import android.content.*;
import android.media.*;
import android.media.session.*;
import android.os.*;
import java.util.*;
import static android.media.AudioManager.STREAM_MUSIC;
import static android.media.session.PlaybackState.*;

/** All state and callbacks are serialized on the main looper. */
final class Music extends MediaController.Callback {
    private static final AudioAttributes MEDIA = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private final AudioManager audio;
    private final MediaSessionManager sessions;
    private final ComponentName listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Options options;
    private VolumePlan volume;
    private MediaController player;
    private String route;
    private ResumeGuard guard;
    private final Context context;
    private final BroadcastReceiver unplugged = new BroadcastReceiver() {
        @Override public void onReceive(Context sender, Intent intent) { abandon(); silence(); }
    };
    private int initialIndex;
    private long lastVoice, nextStep;
    private boolean restoring;
    private AudioTrack bell;
    private final MediaSessionManager.OnActiveSessionsChangedListener changed = list -> check();
    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
            for (AudioDeviceInfo device : removed)
                if (device.isSink()) { abandon(); silence(); break; }
        }
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added) { check(); }
    };

    Music(Context context, Options options) {
        this.options = options;
        this.context = context;
        context.registerReceiver(unplugged, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                Context.RECEIVER_NOT_EXPORTED);
        audio = context.getSystemService(AudioManager.class);
        sessions = context.getSystemService(MediaSessionManager.class);
        listener = new ComponentName(context, PlaybackAccess.class);
        audio.registerAudioDeviceCallback(devices, handler);
    }

    // Only these private media routes are eligible. Every other output is rejected.
    @android.annotation.SuppressLint("SwitchIntDef")
    private String output() {
        var outputs = audio.getAudioDevicesForAttributes(MEDIA);
        if (outputs.size() != 1 || audio.getMode() != AudioManager.MODE_NORMAL) return null;
        AudioDeviceInfo device = outputs.get(0);
        return switch (device.getType()) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET,
                 AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE,
                 AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES ->
                    device.getId() + "/" + device.getType() + "/" + device.getAddress();
            default -> null;
        };
    }

    private int index() { return audio.getStreamVolume(STREAM_MUSIC); }
    private long now() { return SystemClock.elapsedRealtime(); }
    private boolean playing(MediaController controller) {
        PlaybackState state = controller.getPlaybackState();
        return state != null && state.getState() == STATE_PLAYING;
    }

    String alert() {
        lastVoice = now();
        String result = "";
        try {
            if (player == null && volume == null && (options.on("pause") || options.on("duck"))) {
                route = output();
                initialIndex = index();
                if (route == null) result = "Music unchanged · no single headphone output";
                else if (!audio.isMusicActive()) result = "No active music";
                else if (options.on("pause") && pause()) result = "Pause requested";
                else if (options.on("duck") && initialIndex > 0 && !audio.isVolumeFixed()) {
                    volume = new VolumePlan(route, initialIndex, options.value("reduction"));
                    change(false);
                    result = volume == null ? "Volume unchanged" : "Media volume lowered";
                } else result = "No compatible player";
            }
        } catch (RuntimeException unavailable) { abandon(); result = "Media controls unavailable"; }
        if (options.on("chime")) {
            try { chime(); } catch (RuntimeException unavailable) { silence(); result = "Chime unavailable"; }
        }
        return result;
    }

    private boolean pause() {
        List<MediaController> list;
        try { list = sessions.getActiveSessions(listener); }
        catch (SecurityException denied) { return false; }
        if (list.isEmpty() || list.stream().filter(this::playing).count() != 1) return false;
        var target = list.get(0);
        if (!playing(target) || target.getPlaybackInfo() == null ||
                target.getPlaybackInfo().getPlaybackType() != MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL ||
                (target.getPlaybackState().getActions() & (ACTION_PAUSE | ACTION_PLAY_PAUSE)) == 0) return false;
        if (!route.equals(output())) return false;
        if (options.on("resume")) {
            player = target;
            String track = identity(player.getMetadata());
            PlaybackState playing = player.getPlaybackState();
            long position = playing.getPosition();
            if (position >= 0 && playing.getLastPositionUpdateTime() > 0)
                position += (long) (playing.getPlaybackSpeed() * (now() - playing.getLastPositionUpdateTime()));
            guard = new ResumeGuard(now(), track, position);
            player.registerCallback(this, handler);
            sessions.addOnActiveSessionsChangedListener(changed, listener, handler);
        }
        target.getTransportControls().pause();
        return true;
    }

    private static String identity(MediaMetadata data) {
        if (data == null) return null;
        var d = data.getDescription();
        if (d.getMediaId() == null && d.getTitle() == null) return null;
        return d.getMediaId() + "/" + d.getTitle() + "/" + d.getSubtitle() + "/" +
                data.getLong(MediaMetadata.METADATA_KEY_DURATION);
    }

    @Override public void onMetadataChanged(MediaMetadata data) {
        if (player != null && !guard.matches(identity(data))) abandon();
    }
    @Override public void onSessionDestroyed() { if (player != null) abandon(); }
    @Override public void onPlaybackStateChanged(PlaybackState state) {
        if (player == null) return;
        if (state == null || !guard.observe(now(), state.getState() == STATE_PAUSED,
                state.getPosition(), state.getLastPositionUpdateTime())) abandon();
    }

    private void check() {
        try {
            if (volume != null && (!volume.matches(output(), index()) || audio.isVolumeFixed())) abandon();
            if (player == null) return;
            var list = sessions.getActiveSessions(listener);
            if (!options.on("pause") || !options.on("resume") || !route.equals(output()) ||
                    initialIndex != index() || list.isEmpty() || !player.getSessionToken().equals(list.get(0).getSessionToken()) ||
                    list.stream().anyMatch(c -> !player.getSessionToken().equals(c.getSessionToken()) && playing(c)) ||
                    !guard.matches(identity(player.getMetadata())) || !guard.valid(now()) ||
                    player.getPlaybackInfo() == null ||
                    player.getPlaybackInfo().getPlaybackType() != MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL) { abandon(); return; }
            if (guard.confirmed()) onPlaybackStateChanged(player.getPlaybackState());
        } catch (RuntimeException lost) { abandon(); }
    }

    void tick(long voiceTime) {
        check();
        lastVoice = Math.max(lastVoice, voiceTime);
        long quiet = now() - lastVoice;
        try {
            if (volume != null) {
                boolean ready = !options.on("duck") || quiet >= options.value("delay") * 1000L;
                if (!ready && restoring) change(false);
                else if (ready && now() >= nextStep) change(true);
            }
            if (player != null && guard.confirmed() && quiet >= options.value("resumeDelay") * 1000L) {
                var target = player;
                boolean safe = (target.getPlaybackState().getActions() & (ACTION_PLAY | ACTION_PLAY_PAUSE)) != 0
                        && !audio.isMusicActive() && route.equals(output());
                abandon();
                if (safe) target.getTransportControls().play();
            }
        } catch (RuntimeException lost) { abandon(); }
    }

    private void change(boolean restore) {
        int value = volume.step(output(), index(), restore);
        if (value < 0) { abandon(); return; }
        audio.setStreamVolume(STREAM_MUSIC, value, 0);
        restoring = restore;
        nextStep = now() + 80;
        if (value == volume.original) abandon();
    }

    private void abandon() {
        if (player != null) {
            player.unregisterCallback(this);
            try { sessions.removeOnActiveSessionsChangedListener(changed); }
            catch (RuntimeException ignored) { }
        }
        volume = null;
        player = null;
        guard = null;
        restoring = false;
        nextStep = 0;
    }

    void stop() {
        silence();
        try {
            if (volume != null && volume.matches(output(), index()) && !audio.isVolumeFixed())
                audio.setStreamVolume(STREAM_MUSIC, volume.original, 0);
        } catch (RuntimeException ignored) { }
        abandon();
    }

    void release() {
        stop();
        context.unregisterReceiver(unplugged);
        audio.unregisterAudioDeviceCallback(devices);
        handler.removeCallbacksAndMessages(null);
    }

    private void silence() {
        if (bell != null) { bell.release(); bell = null; }
    }

    static void preview(Context context, Options options) {
        Music demo = new Music(context.getApplicationContext(), options);
        try { demo.chime(); } catch (RuntimeException ignored) { }
        demo.handler.postDelayed(demo::release, 900);
    }

    private void chime() {
        silence();
        short[] pcm = new short[15360];
        for (int i = 0; i < pcm.length; i++) {
            double t = i / 48000.0;
            double envelope = Math.min(1, t / .016) * Math.exp(-13 * t) * Math.min(1, (.32 - t) / .03);
            pcm[i] = (short) (2400 * envelope * (Math.sin(2 * Math.PI * 660 * t)
                    + .35 * Math.sin(2 * Math.PI * 990 * t)));
        }
        bell = new AudioTrack.Builder().setAudioAttributes(MEDIA)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(48000)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length * 2).build();
        bell.setVolume(options.value("chimeLevel") / 100f);
        bell.write(pcm, 0, pcm.length);
        bell.play();
        AudioTrack current = bell;
        handler.postDelayed(() -> { if (bell == current) silence(); }, 750);
    }
}
