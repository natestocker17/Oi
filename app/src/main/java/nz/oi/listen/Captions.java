package nz.oi.listen;

import android.content.Context;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.zip.*;
import org.json.JSONObject;
import org.vosk.*;

/** Keeps just the lead-in and the first phrase. Only model files go to disk. */
final class Captions {
    private final short[] ring = new short[48000];
    private int cursor, used, length;
    private short[] phrase;
    private long last, id;
    private final Context context;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.DiscardPolicy());
    private Model model;
    interface Result { void show(long event, String text); }
    private final Result result;

    Captions(Context context, Result result) {
        this.context = context.getApplicationContext();
        this.result = result;
    }

    void frame(short[] pcm, boolean voice, boolean alert, long event, long now) {
        if (alert) {
            phrase = new short[160000];
            length = used;
            int start = (cursor + ring.length - used) % ring.length;
            for (int i = 0; i < used; i++) phrase[i] = ring[(start + i) % ring.length];
            id = event;
        }
        for (short s : pcm) {
            ring[cursor] = s;
            cursor = (cursor + 1) % ring.length;
        }
        used = Math.min(ring.length, used + pcm.length);
        if (phrase == null) return;
        if (voice) last = now;
        int count = Math.min(phrase.length - length, pcm.length);
        System.arraycopy(pcm, 0, phrase, length, count);
        length += count;
        if (length == phrase.length || now - last >= 800) {
            short[] samples = phrase;
            int size = length;
            long eventId = id;
            phrase = null;
            worker.execute(() -> decode(samples, size, eventId));
        }
    }

    private File unpack() throws IOException {
        File root = new File(context.getNoBackupFilesDir(), "vosk-model-small-en-us-0.15");
        File ready = new File(root, ".complete");
        if (ready.exists()) return root;
        try (var zip = new ZipInputStream(new BufferedInputStream(context.getAssets().open("vosk.zip")))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                File file = new File(root.getParentFile(), entry.getName()).getCanonicalFile();
                if (!file.getPath().startsWith(root.getCanonicalPath() + File.separator))
                    throw new IOException("Unexpected model path");
                file.getParentFile().mkdirs();
                try (var out = new FileOutputStream(file)) { zip.transferTo(out); }
            }
        }
        ready.createNewFile();
        return root;
    }

    private void decode(short[] samples, int size, long event) {
        try {
            if (model == null) {
                LibVosk.vosk_set_log_level(-1);
                model = new Model(unpack().getAbsolutePath());
            }
            try (Recognizer recognizer = new Recognizer(model, 16000f)) {
                StringBuilder text = new StringBuilder();
                for (int offset = 0; offset < size; offset += 4000) {
                    short[] block = Arrays.copyOfRange(samples, offset, Math.min(offset + 4000, size));
                    if (recognizer.acceptWaveForm(block, block.length))
                        text.append(new JSONObject(recognizer.getResult()).optString("text")).append(" ");
                }
                text.append(new JSONObject(recognizer.getFinalResult()).optString("text"));
                result.show(event, text.toString().trim());
            }
        } catch (Exception | LinkageError error) {
            result.show(event, null);
        } finally { Arrays.fill(samples, (short) 0); }
    }

    void close() {
        Arrays.fill(ring, (short) 0);
        if (phrase != null) Arrays.fill(phrase, (short) 0);
        worker.getQueue().clear();
        worker.execute(() -> { if (model != null) model.close(); });
        worker.shutdown();
    }
}
