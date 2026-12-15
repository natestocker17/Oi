package nz.oi.listen;

import java.util.Objects;

/** A fresh instance is created only for a pause sent to a playing local session. */
final class ResumeGuard {
    private final long requested;
    private final String track;
    private long position, update;
    private boolean confirmed, invalid;

    ResumeGuard(long requested, String track, long position) {
        this.requested = requested;
        this.track = track;
        this.position = position;
    }

    boolean matches(String current) {
        return track != null && Objects.equals(track, current);
    }

    boolean valid(long now) {
        return !invalid && (confirmed || now - requested <= 1500);
    }

    boolean confirmed() { return confirmed && !invalid; }

    boolean observe(long now, boolean paused, long offset, long timestamp) {
        if (!valid(now) || !paused || track == null || offset < 0 || position < 0) invalid = true;
        else if (!confirmed) {
            if (timestamp < requested || timestamp > now || Math.abs(offset - position) > 2500) invalid = true;
            else {
                position = offset;
                update = timestamp;
                confirmed = true;
            }
        } else if (position != offset || update != timestamp) invalid = true;
        return confirmed();
    }
}
