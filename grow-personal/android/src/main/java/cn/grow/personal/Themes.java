package cn.grow.personal;

public class Themes {
    final String key, name;
    final boolean dark;
    final int canvas, recessed, elevated, hairline, ink, sub, muted;
    final int accent, accentSoft, onAccent, urgent, urgentBg, evening, amberBg, amberInk, swatch;
    final int glassCard, glassStroke, auroraA, auroraB, auroraC;

    Themes(String key, String name, boolean dark,
           int canvas, int recessed, int elevated, int hairline, int ink, int sub, int muted,
           int accent, int accentSoft, int onAccent, int urgent, int urgentBg, int evening,
           int amberBg, int amberInk, int swatch,
           int glassCard, int glassStroke, int auroraA, int auroraB, int auroraC) {
        this.key = key; this.name = name; this.dark = dark;
        this.canvas = canvas; this.recessed = recessed; this.elevated = elevated; this.hairline = hairline;
        this.ink = ink; this.sub = sub; this.muted = muted;
        this.accent = accent; this.accentSoft = accentSoft; this.onAccent = onAccent;
        this.urgent = urgent; this.urgentBg = urgentBg; this.evening = evening;
        this.amberBg = amberBg; this.amberInk = amberInk; this.swatch = swatch;
        this.glassCard = glassCard; this.glassStroke = glassStroke;
        this.auroraA = auroraA; this.auroraB = auroraB; this.auroraC = auroraC;
    }

    static final Themes AURORA = new Themes(
        "aurora", "流光白昼", false,
        0xFFF6F4EE, 0xFFECE9E1, 0xFFFFFFFF, 0xFFE2DDD3, 0xFF1C2421, 0xFF45504C, 0xFF5D6864,
        0xFF1F5C51, 0xFFE3ECE9, 0xFFFFFFFF, 0xFFA63A2E, 0xFFF9EAE7, 0xFF54537A,
        0xFFF6EBD4, 0xFF754B14, 0xFFEDEAE2,
        0xF8FFFFFF, 0x80E2DDD3, 0x14E4E8E2, 0x10EFE9DC, 0x0EE0E6E4
    );

    static final Themes XUAN = new Themes(
        "xuan", "宣纸松烟", false,
        0xFFF4F5F6, 0xFFE9ECEE, 0xFFFCFCFD, 0xFFDADFE3, 0xFF1B2630, 0xFF3E4F5E, 0xFF566673,
        0xFF2F546E, 0xFFE3EAF0, 0xFFFFFFFF, 0xFFA3382C, 0xFFF9EAE7, 0xFF5A4E78,
        0xFFF6ECD6, 0xFF744814, 0xFFE7ECEF,
        0xF8FCFCFD, 0x80DADFE3, 0x12DCE3E8, 0x10E4E8EC, 0x0ED8E0E6
    );

    static final Themes LINEN = new Themes(
        "linen", "暖阳亚麻", false,
        0xFFF9F3EA, 0xFFEFE6D9, 0xFFFFFCF7, 0xFFE4D8C8, 0xFF2C221C, 0xFF594539, 0xFF6B584B,
        0xFF8A4326, 0xFFF4E4D6, 0xFFFFFFFF, 0xFFA13038, 0xFFF9E8E8, 0xFF625478,
        0xFFF7E9CC, 0xFF73420C, 0xFFF2E8DA,
        0xF8FFFCF7, 0x80E4D8C8, 0x14F0DFCC, 0x10F4E8D4, 0x0EEAD8CA
    );

    static final Themes NIGHT = new Themes(
        "night", "静夜炭松", true,
        0xFF12181B, 0xFF1A2226, 0xFF202A2F, 0xFF303D44, 0xFFEDF2F0, 0xFFBDC9C7, 0xFF9AA8A6,
        0xFF7CCBB8, 0xFF213B38, 0xFF0C2220, 0xFFFF968B, 0xFF3D2629, 0xFFC0BAEE,
        0xFF3D3322, 0xFFF5D487, 0xFF1B252A,
        0xF0202A2F, 0x66303D44, 0x181A3836, 0x1420303A, 0x12242838
    );

    static final Themes[] ALL = {AURORA, XUAN, LINEN, NIGHT};

    // A single accent is used for links, selected tabs and solid actions.
    int readableAccent(int chosen, int soft) {
        float body = android.graphics.Color.luminance(soft) + 0.05f;
        float label = android.graphics.Color.luminance(onAccent) + 0.05f;
        for (int i = 0; i < 20; i++) {
            int c = CraftViews.blend(chosen, ink, i * .05f);
            float value = android.graphics.Color.luminance(c) + .05f;
            if (dark ? value >= 4.5f * Math.max(body, label) : value * 4.5f <= Math.min(body, label))
                return c;
        }
        return ink;
    }

    static Themes byKey(String k) {
        if ("xuan".equals(k)) return XUAN;
        if ("linen".equals(k)) return LINEN;
        if ("night".equals(k)) return NIGHT;
        return AURORA;
    }

    /** The scene index is stored on tasks. Keep the six entries in this order. */
    static final class Scene {
        final String name;
        final int top, mid, bottom, hillFar, hillNear, accentGlow;
        final int style;
        Scene(String name, int top, int mid, int bottom, int hillFar, int hillNear, int accentGlow, int style) {
            this.name = name; this.top = top; this.mid = mid; this.bottom = bottom;
            this.hillFar = hillFar; this.hillNear = hillNear; this.accentGlow = accentGlow; this.style = style;
        }
    }

    static final Scene[] SCENES = {
        new Scene("海上帆", 0xFF2B4C65, 0xFF5E8296, 0xFFD8D7CE, 0xFF3B6278, 0xFF1C3548, 0x48EFE8D5, 0),
        new Scene("水乡桥", 0xFF4A636E, 0xFF849B9E, 0xFFDCD8CE, 0xFF567073, 0xFF263B40, 0x44EAE0CE, 1),
        new Scene("风车田", 0xFF3B666B, 0xFF789B94, 0xFFDAD7C8, 0xFF587868, 0xFF26443B, 0x44EFEAD6, 2),
        new Scene("落日城", 0xFF433F5C, 0xFF7D6B7D, 0xFFD6B9A4, 0xFF5E5168, 0xFF292538, 0x4CF2C8A6, 3),
        new Scene("雪中屋", 0xFF4A5A73, 0xFF8896AA, 0xFFDADCE0, 0xFF5B6B82, 0xFF2A3648, 0x44EAE6DC, 4),
        new Scene("极光林", 0xFF121E2B, 0xFF254252, 0xFF3C6E6D, 0xFF1B3B44, 0xFF0C1B24, 0x4878C9B9, 5)
    };

    static Scene sceneAt(int idx) {
        if (idx < 0) idx = 0;
        return SCENES[idx % SCENES.length];
    }

    static final int[] SET_COLORS = {
        0xFF2E5E56, 0xFF3D647A, 0xFF6B7C6E, 0xFF8C6B4F, 0xFF5C6278,
        0xFF4A7874, 0xFF7A6358, 0xFF526D82, 0xFF6E7359, 0xFF695D70
    };

    static final int[] ACCENT_COLORS = {
        0,          // 0 = 跟随主题默认色
        0xFF3A7AFE, // 流光蓝
        0xFF2D6A4F, // 松烟绿
        0xFF7B61FF, // 暮山紫
        0xFFD4652F, // 暖陶橘
        0xFFDF5277, // 海棠粉
        0xFF25857A  // 青瓷色
    };
    static final String[] ACCENT_NAMES = {"随主题", "流光蓝", "松烟绿", "暮山紫", "暖陶橘", "海棠粉", "青瓷"};
}
