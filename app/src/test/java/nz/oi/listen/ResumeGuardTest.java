package nz.oi.listen;

import org.junit.Test;
import static org.junit.Assert.*;

public class ResumeGuardTest {
    private final ResumeGuard guard = new ResumeGuard(1000, "Song", 7800);

    @Test public void needsFreshPauseAndSameTrack() {
        assertFalse(guard.confirmed());
        assertTrue(guard.observe(1300,true,8100,1290));
        assertTrue(guard.observe(8000,true,8100,1290));
        assertTrue(guard.matches("Song"));
        assertFalse(guard.matches("Next song"));
        assertTrue(guard.confirmed());
    }
    @Test public void staleLateAndUnidentifiedPausesAreUnsafe() {
        assertFalse(guard.observe(1200,true,7800,999));
        assertFalse(new ResumeGuard(1000,"Song",7800).observe(2600,true,7800,2590));
        assertFalse(new ResumeGuard(1000,null,7800).observe(1100,true,7800,1100));
        assertFalse(new ResumeGuard(1000,"Song",-1).observe(1100,true,7800,1100));
    }
    @Test public void playingOrSeekingCancels() {
        assertTrue(guard.observe(1100,true,7800,1100));
        assertFalse(guard.observe(1300,false,7800,1300));
        assertFalse(guard.observe(1500,true,7800,1500));
        var seek = new ResumeGuard(1000,"Song",7800);
        assertTrue(seek.observe(1100,true,7800,1100));
        assertFalse(seek.observe(1500,true,8500,1500));
    }
    @Test public void anotherPauseOrTimeoutCancels() {
        assertFalse(guard.valid(2501));
        assertTrue(guard.observe(1100,true,7800,1100));
        assertFalse(guard.observe(1400,true,7800,1400));
    }
}
