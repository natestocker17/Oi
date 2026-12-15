package nz.oi.listen;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Art extends View {
    private final String name;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] history = new float[53];
    private final float density;
    private final int color;

    private final Path b = new Path();
    private static final int[] VIBRATION_LINES = {1,4,20,23};
    private static final float[] HEIGHTS = {2,5,9,4,1.5f};

    public Art(Context c) { this(c,"logo",0xff5841ce); }
    Art(Context c, String name, int color) {
        super(c);
        this.name = name;
        this.color = color;
        density = getResources().getDisplayMetrics().density;
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void sample(float db) {
        System.arraycopy(history, 1, history, 0, history.length - 1);
        history[history.length - 1] = Math.max(0, Math.min(1, (db + 85) / 65));
        invalidate();
    }

    private void wave(Canvas c) {
        float w = getWidth(), h = getHeight() / 2f;
        p.setStrokeWidth(w / 86);
        for (int i = 0; i < history.length; i++) {
            double t = (i - 26) / 26.0;
            double a = Math.exp(-t*t*5.3) * (.64 + .25*Math.cos(i*1.8) + .14*Math.cos(i*.46));
            float bar = (float) (ListenService.ready ? history[i] : ListenService.running ? 0 : a);
            float height = Math.max(.5f, (h - 4*density)*bar);
            float x = (i + .5f)*w / history.length;
            p.setColor(ListenService.ready && bar > .5f ? 0xffe0fc89 :
                    Color.rgb((int)(180-65*Math.abs(t)), (int)(162-65*Math.abs(t)), 255));
            c.drawLine(x, h-height, x, h+height, p);
        }
    }

    @Override protected void onDraw(Canvas c) {
        if ("wave".equals(name)) { wave(c); return; }
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.85f);
        float size = Math.min(getWidth(), getHeight());
        c.translate((getWidth()-size)/2, (getHeight()-size)/2);
        c.scale(size/24, size/24);
        b.reset();
        switch (name) {
            case "listen", "logo" -> {
                float[] heights = HEIGHTS;
                p.setStrokeWidth(2.5f);
                for (int i=0; i<5; i++) c.drawLine(3+4.5f*i,12-heights[i],3+4.5f*i,12+heights[i],p);
            }
            case "mic" -> {
                c.drawRoundRect(9,2,15,15,4,4,p);
                c.drawArc(5,5,19,19,0,180,false,p);
                c.drawLine(12,19,12,22,p);
            }
            case "stop" -> { p.setStyle(Paint.Style.FILL); c.drawRoundRect(4,4,20,20,3,3,p); }
            case "detection" -> {
                for(int i=0; i<3; i++) {
                    int x = i==1 ? 9 : 16, y = 5+7*i;
                    c.drawLine(3,y,x-2.5f,y,p); c.drawLine(x+2.5f,y,21,y,p); c.drawCircle(x,y,2.5f,p);
                }
            }
            case "notify" -> {
                b.moveTo(4,17); b.quadTo(6,14,6,9); b.cubicTo(6,0,18,0,18,9);
                b.quadTo(18,14,20,17); b.close(); c.drawPath(b,p);
                c.drawArc(9.5f,16,14.5f,21,35,110,false,p);
            }
            case "vibrate" -> {
                c.drawRoundRect(7,4,17,20,2,2,p);
                for(int x : VIBRATION_LINES) {
                    int h = x==1 || x==23 ? 2 : 4;
                    c.drawLine(x,12-h,x,12+h,p);
                }
            }
            case "duck" -> {
                b.moveTo(3,9); b.lineTo(7,9); b.lineTo(12,5); b.lineTo(12,19);
                b.lineTo(7,15); b.lineTo(3,15); b.close(); c.drawPath(b,p);
                c.drawLine(16,12,22,12,p);
            }
            case "pause" -> {
                p.setStrokeWidth(3.7f);
                c.drawLine(8,5,8,19,p); c.drawLine(16,5,16,19,p);
            }
            case "chime" -> {
                c.drawOval(3,15,10,21,p); c.drawOval(14,13,21,19,p);
                c.drawLine(10,18,10,5,p); c.drawLine(21,16,21,3,p); c.drawLine(10,5,21,3,p);
            }
            case "info" -> {
                c.drawCircle(12,12,9,p); c.drawPoint(12,8,p); c.drawLine(12,12,12,16,p);
            }
            case "clock" -> {
                c.drawCircle(12,12,9,p); c.drawLine(12,7,12,12,p); c.drawLine(12,12,15,14,p);
            }
            case "test" -> {
                b.moveTo(7,5); b.lineTo(19,12); b.lineTo(7,19); b.close(); c.drawPath(b,p);
            }
        }
    }
}
