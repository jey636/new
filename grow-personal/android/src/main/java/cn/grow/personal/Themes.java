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
        0xFFF4F6FB, 0xFFEBF0F9, 0xFFFFFFFF, 0xFFE3E8F3, 0xFF1A202C, 0xFF4C596E, 0xFF7D8A9E,
        0xFF3A7AFE, 0xFFE6F0FF, 0xFFFFFFFF, 0xFFE04F4F, 0xFFFEEEEE, 0xFF7B61FF,
        0xFFFFF4E2, 0xFFB86A14, 0xFFE4EEFF,
        0xE8FFFFFF, 0xCCFFFFFF, 0x62B8D8FF, 0x56DFC8FF, 0x4CF9D2EB
    );

    static final Themes XUAN = new Themes(
        "xuan", "宣纸松烟", false,
        0xFFF8F7F2, 0xFFEFF1EC, 0xFFFDFCF9, 0xFFE1E3DC, 0xFF222925, 0xFF525C56, 0xFF656F69,
        0xFF2D5A44, 0xFFE3ECE6, 0xFFFAFBF9, 0xFFB54231, 0xFFFCECE9, 0xFF4A6882,
        0xFFFBF3E4, 0xFF8C5B20, 0xFFF4F2EA,
        0xE0FDFCF9, 0xAAFFFFFF, 0x3AD7E9DF, 0x35EAE4D3, 0x32CFE4EA
    );

    static final Themes LINEN = new Themes(
        "linen", "暖阳亚麻", false,
        0xFFFAF6F0, 0xFFF2ECE2, 0xFFFFFDFA, 0xFFE6DDD1, 0xFF2C231D, 0xFF615349, 0xFF76675C,
        0xFF9B4E30, 0xFFF3E3D8, 0xFFFFFDFB, 0xFFB63A2E, 0xFFFBEAE7, 0xFF6A6578,
        0xFFFBF0DE, 0xFF8A541C, 0xFFF6E8D8,
        0xE0FFFDFA, 0xAAFFFFFF, 0x40F7D6BE, 0x38F2E2C4, 0x30E4D4EC
    );

    static final Themes NIGHT = new Themes(
        "night", "静夜炭松", true,
        0xFF11161C, 0xFF1A222B, 0xFF202A35, 0xFF2E3B49, 0xFFE8EEF5, 0xFFA6B4C4, 0xFF7D8C9E,
        0xFF69A8FF, 0xFF1E324D, 0xFF0E141B, 0xFFEB7368, 0xFF3A2022, 0xFF9E8CFF,
        0xFF332919, 0xFFE4B76A, 0xFF1B2430,
        0xC4212B37, 0x3AFFFFFF, 0x3A2E62B0, 0x30553B96, 0x281D6F66
    );

    static final Themes[] ALL = {AURORA, XUAN, LINEN, NIGHT};

    static Themes byKey(String k) {
        if ("xuan".equals(k)) return XUAN;
        if ("linen".equals(k)) return LINEN;
        if ("night".equals(k)) return NIGHT;
        return AURORA;
    }

    /** Atmospheric Scenic Card Palettes (sky gradient + mountain/cloud silhouette tints) */
    static final class Scene {
        final String name;
        final int top, mid, bottom, hillFar, hillNear, accentGlow;
        final int style; // 0=ocean/horizon, 1=mist peaks, 2=meadow/clouds, 3=twilight, 4=alpine dusk, 5=aurora night
        Scene(String name, int top, int mid, int bottom, int hillFar, int hillNear, int accentGlow, int style) {
            this.name = name; this.top = top; this.mid = mid; this.bottom = bottom;
            this.hillFar = hillFar; this.hillNear = hillNear; this.accentGlow = accentGlow; this.style = style;
        }
    }

    static final Scene[] SCENES = {
        new Scene("晴空蓝", 0xFF5A9AE4, 0xFF79B3ED, 0xFF9ACCF5, 0x38386DA8, 0x5628568A, 0x68FFFFFF, 0),
        new Scene("薄雾晨", 0xFF8EAEC9, 0xFFB1C8DC, 0xFFD1E0EC, 0x4858738E, 0x6C425B76, 0x72FFFFFF, 1),
        new Scene("青岚风", 0xFF68BEB0, 0xFF88D0C0, 0xFFA9E1D2, 0x383B827A, 0x582B6560, 0x68F7FFEE, 2),
        new Scene("晚霞紫", 0xFF8D7EC6, 0xFFB195D0, 0xFFDAB4D0, 0x40654F91, 0x644E3B74, 0x6CFFE6DE, 3),
        new Scene("暮雪山", 0xFF9D8B99, 0xFFB7A3AD, 0xFFCDBCC2, 0x5A4C5574, 0x9438415E, 0x62FFF2E6, 4),
        new Scene("松海青", 0xFF3D7A82, 0xFF5D9BA1, 0xFF85BCB9, 0x4422545A, 0x6E183F45, 0x5AD6FFF5, 5)
    };

    static Scene sceneAt(int idx) {
        if (idx < 0) idx = 0;
        return SCENES[idx % SCENES.length];
    }

    static final int[] SET_COLORS = {
        0xFF7B879B, 0xFF4598E6, 0xFFF28CA8, 0xFF57C29E, 0xFF8C7AE6,
        0xFF8FA0B5, 0xFFF0985B, 0xFFD96459, 0xFF58B9D6, 0xFFA66DE3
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
