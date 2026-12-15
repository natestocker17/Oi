package nz.oi.listen;

/** Each call consumes 32 ms of mono audio. Cooldown applies to entire utterances. */
final class Gate {
    static final int FRAME = 32;
    private int voiced, gap, quiet = 4000;
    private boolean inConversation;
    private long nextAlert;
    private float floor = -68;
    float threshold;
    boolean voice;

    boolean accept(float probability, float db, long now, int sensitivity, int minimumMs,
                   int minimumDb, boolean adaptive, int cooldownSeconds) {
        float cut = .90f - .008f * sensitivity;
        if (probability < Math.min(.15f, cut) && db > -90) {
            float delta = Math.max(-12, Math.min(12, db - floor));
            floor += delta * (delta > 0 ? .009f : .055f);
        }
        threshold = adaptive ? Math.max(minimumDb, Math.min(-20, floor + 6)) : minimumDb;
        voice = probability >= cut && db >= threshold;
        if (!voice) {
            if ((gap += FRAME) > 160) voiced = 0;
            if ((quiet += FRAME) >= 4000) inConversation = false;
            return false;
        }
        gap = quiet = 0;
        if (inConversation) return false;
        voiced += FRAME;
        if (voiced < minimumMs) return false;
        inConversation = true;
        voiced = 0;
        if (now < nextAlert) return false;
        nextAlert = now + cooldownSeconds * 1000L;
        return true;
    }

    static float level(short[] pcm) {
        double sum = 0;
        for (short s : pcm) sum += (double) s * s;
        return (float) (10 * Math.log10(Math.max(1e-10, sum / pcm.length / 1073741824.0)));
    }
}
