package nz.oi.listen;

import org.junit.Test;
import static org.junit.Assert.*;

public class SafetyTest {
    private final Gate gate = new Gate();
    private int now;
    private int count;

    private void frames(int n, float score, int db) {
        for (int i=0;i<n;i++) {
            if (gate.accept(score,db,now,65,320,-55,true,20)) count++;
            now += 32;
        }
    }

    @Test public void durationIgnoresShortBursts() {
        frames(9,1,-40); frames(10,0,-80); frames(9,1,-40);
        assertEquals(0,count);
        frames(1,1,-40); assertEquals(1,count);
    }
    @Test public void durationAllowsSmallGapsWithoutCountingThemAsSpeech() {
        frames(5,1,-40); frames(3,0,-80); frames(4,1,-40);
        assertEquals(0,count);
        frames(1,1,-40); assertEquals(1,count);
    }
    @Test public void oneAlertDuringConversationAndCooldown() {
        frames(1000,1,-40); frames(100,0,-80); frames(50,1,-40);
        assertEquals(1,count);
        frames(130,0,-80); frames(20,1,-40);
        assertEquals(2,count);
        frames(130,0,-80); frames(800,1,-40);
        assertEquals(2,count);
        frames(130,0,-80); frames(20,1,-40);
        assertEquals(3,count);
    }
    @Test public void rejectsQuietSpeechAndLoudNoise() {
        frames(400,1,-65); frames(20,0,-20); frames(20,.2f,-30);
        assertEquals(0,count);
    }
    @Test public void adaptiveFloorLearnsSteadyNoise() {
        frames(700,0,-42); frames(20,.95f,-40);
        assertEquals(0,count);
        frames(20,.95f,-33); assertEquals(1,count);
    }
    @Test public void sensitivityAndManualFloor() {
        for(int i=0;i<10;i++) assertFalse(gate.accept(.25f,-50,i*32,35,32,-55,false,0));
        assertTrue(gate.accept(.25f,-50,320,95,32,-55,false,0));
    }
    @Test public void silenceAndFullScale() {
        assertEquals(-100,Gate.level(new short[512]),.01f);
        assertEquals(0,Gate.level(new short[]{32767,-32768}),.01f);
    }
    @Test public void defaultRampAndMute() {
        var v = new VolumePlan("btr",15,80);
        assertEquals(3,v.step("btr",15,false));
        for(int i=3;i<15;i++) assertEquals(i+1,v.step("btr",i,true));
        assertEquals(15,v.step("btr",15,true));
        assertEquals(0,new VolumePlan("btr",10,100).step("btr",10,false));
    }
    @Test public void manualChangePermanentlyCancelsRestore() {
        var v = new VolumePlan("btr",10,80);
        assertEquals(2,v.step("btr",10,false));
        assertEquals(-1,v.step("btr",1,true));
        assertEquals(-1,v.step("btr",2,true));
    }
    @Test public void outputChangeCancelsEvenAtSameIndex() {
        var v = new VolumePlan("btr",10,80);
        v.step("btr",10,false);
        assertEquals(-1,v.step("speaker",2,true));
        assertEquals(-1,v.step("btr",2,true));
        assertFalse(new VolumePlan("btr",10,50).matches(null,10));
    }
    @Test public void speechDuringRampReturnsToReducedIndex() {
        var v = new VolumePlan("usb",12,50);
        assertEquals(6,v.step("usb",12,false));
        assertEquals(7,v.step("usb",6,true));
        assertEquals(6,v.step("usb",7,false));
    }
}
