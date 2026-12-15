package nz.oi.listen;

import android.content.Context;
import android.content.SharedPreferences;

final class Options {
    final SharedPreferences prefs;

    Options(Context context) {
        prefs = context.getSharedPreferences("oi", Context.MODE_PRIVATE);
    }

    boolean on(String key) {
        return prefs.getBoolean(key, switch (key) {
            case "notify", "vibrate", "adaptive" -> true;
            default -> false;
        });
    }

    int value(String key) {
        return prefs.getInt(key, switch (key) {
            case "sensitivity" -> 65;
            case "duration" -> 320;
            case "minimum" -> -55;
            case "cooldown" -> 20;
            case "reduction" -> 80;
            case "delay", "resumeDelay" -> 5;
            case "chimeLevel" -> 30;
            default -> 0;
        });
    }
}
