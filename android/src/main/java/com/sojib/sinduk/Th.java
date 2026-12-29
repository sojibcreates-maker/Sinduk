package com.sojib.sinduk;

import android.content.Context;
import android.content.res.Configuration;

/** Theme colours, taken 1:1 from the approved mockups (gen.py CSS variables). */
final class Th {
    static boolean dark;
    static int acc, acc2, accs, bg, card, tx, tx2, tx3, ln, chip, nav, glow1, glow2, sel, tog, handle;

    static void apply(Context c) {
        int mode = Store.prefs(c).getInt("theme", 0); // 0 light, 1 dark, 2 system
        boolean sys = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        set(mode == 1 || (mode == 2 && sys));
    }

    static void set(boolean d) {
        dark = d;
        if (!d) {
            acc = 0xFF0B67D0; acc2 = 0xFF3D8BFF; accs = 0xFFE7F0FE; bg = 0xFFF4F7FC; card = 0xFFFFFFFF; tx = 0xFF111827; tx2 = 0xFF5B6474; tx3 = 0xFF8A93A3;
            ln = 0xFFE7EBF2; chip = 0xFFEEF2F8; nav = 0xF7FFFFFF; glow1 = 0xFFDCE9FF; glow2 = 0xFFEEF4FF; sel = 0xFFF2F7FF; tog = 0xFFD6DCE6; handle = 0xFFD0D6E0;
        } else {
            acc = 0xFF5A9BFF; acc2 = 0xFF7DB2FF; accs = 0xFF18263D; bg = 0xFF0D1117; card = 0xFF161B24; tx = 0xFFEEF1F6; tx2 = 0xFFA5AEBD; tx3 = 0xFF727C8C;
            ln = 0xFF232A36; chip = 0xFF1E2531; nav = 0xFA12171F; glow1 = 0xFF14284A; glow2 = 0x00000000; sel = 0xFF1A2333; tog = 0xFF333B48; handle = 0xFF3A4250;
        }
    }

    /** Pastel tile background + strong foreground for a colour family, light and dark. */
    static int[] tone(String k) {
        switch (k) {
            case "blue": return dark ? new int[]{0xFF1B2A44, 0xFF7DB2FF} : new int[]{0xFFE6F0FF, 0xFF0B67D0};
            case "green": return dark ? new int[]{0xFF15291D, 0xFF5BC883} : new int[]{0xFFEAF7EF, 0xFF15803D};
            case "orange": return dark ? new int[]{0xFF2E2213, 0xFFF0A44B} : new int[]{0xFFFFF4E5, 0xFFC2650A};
            case "violet": return dark ? new int[]{0xFF241C3A, 0xFFA98BFF} : new int[]{0xFFF1ECFE, 0xFF6D3FD6};
            case "purple": return dark ? new int[]{0xFF1E2433, 0xFFB49BFF} : new int[]{0xFFF1EAFE, 0xFF7C3AED};
            case "amber": return dark ? new int[]{0xFF2C2414, 0xFFF5B544} : new int[]{0xFFFFF5E0, 0xFFF59E0B};
            case "pink": return dark ? new int[]{0xFF301A26, 0xFFF472B6} : new int[]{0xFFFDEAF3, 0xFFDB2777};
            case "teal": return dark ? new int[]{0xFF12292A, 0xFF4FD1C5} : new int[]{0xFFE0F5F2, 0xFF0F766E};
            case "rust": return dark ? new int[]{0xFF2E1C14, 0xFFF08A5D} : new int[]{0xFFFFEEE5, 0xFFC2410C};
            case "red": return dark ? new int[]{0xFF2E1517, 0xFFF87171} : new int[]{0xFFFDECEC, 0xFFB91C1C};
            case "okgreen": return dark ? new int[]{0xFF15291D, 0xFF5BC883} : new int[]{0xFFE6F6EC, 0xFF15803D};
            case "fb": return dark ? new int[]{0xFF17263F, 0xFF5B9DF9} : new int[]{0xFFE8F1FE, 0xFF1877F2};
            case "ink": return dark ? new int[]{0xFF222833, 0xFFE5E7EB} : new int[]{0xFFEEF0F3, 0xFF111827};
            case "gold": return dark ? new int[]{0xFF2C2414, 0xFFF5B544} : new int[]{0xFFFFF5E0, 0xFFB45309};
            default: return dark ? new int[]{0xFF222833, 0xFF9AA5B5} : new int[]{0xFFEEF1F5, 0xFF475569};
        }
    }
}
