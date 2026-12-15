package nz.oi.listen;

import androidx.test.platform.app.InstrumentationRegistry;
import java.nio.*;
import java.util.concurrent.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ModelsTest {
    @Test public void speechTriggersOnceAndDecodesEnglish() throws Exception {
        var inst = InstrumentationRegistry.getInstrumentation();
        var app = inst.getTargetContext();
        var result = new CompletableFuture<String>();
        Captions captions = new Captions(app, (event, words) -> result.complete(words));
        try (var model = app.getAssets().open("silero.onnx");
             var vad = new Silero(model.readAllBytes());
             var speech = inst.getContext().getAssets().open("speech.wav")) {
            var gate = new Gate();
            ByteBuffer data = ByteBuffer.wrap(speech.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            data.position(44);
            short[] block = new short[512];
            int alerts = 0;
            for (long now = 0; now < 12000; now += 32) {
                for (int i=0; i<block.length; i++) block[i] = data.remaining() >= 2 ? data.getShort() : 0;
                boolean alert = gate.accept(vad.score(block),Gate.level(block),now,65,320,-55,true,20);
                if (alert) alerts++;
                captions.frame(block,gate.voice,alert,42,now);
            }
            assertEquals(1, alerts);
            String text = result.get(90, TimeUnit.SECONDS);
            assertNotNull(text);
            assertTrue(text, text.contains("one") && text.contains("zero"));
        } finally { captions.close(); }
    }
}
