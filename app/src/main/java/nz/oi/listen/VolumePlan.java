package nz.oi.listen;

/** A single-use lease on a particular output's media index. */
final class VolumePlan {
    final int original, reduced;
    private final String route;
    private int expected;
    private boolean abandoned;

    VolumePlan(String route, int original, int percent) {
        this.route = route;
        this.original = original;
        reduced = Math.max(0, Math.min(original - 1, Math.round(original * (100 - percent) / 100f)));
        expected = original;
    }

    boolean matches(String current, int volume) {
        if (!route.equals(current) || volume != expected) abandoned = true;
        return !abandoned;
    }

    int step(String current, int volume, boolean restoring) {
        if (!matches(current, volume)) return -1;
        return expected = restoring ? Math.min(original, expected + 1) : reduced;
    }
}
