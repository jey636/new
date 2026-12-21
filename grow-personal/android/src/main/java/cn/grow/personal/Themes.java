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
        0xFFF8F6EF, 0xFFECEFE7, 0xFFFFFEF9, 0xFFD9E1D8, 0xFF162F30, 0xFF395557, 0xFF526967,
        0xFF136258, 0xFFD9EEE5, 0xFFFFFFFF, 0xFFB23D31, 0xFFFBE9E4, 0xFF56548C,
        0xFFFFEDC6, 0xFF805010, 0xFFE4F1E7,
        0xEAFFFEF9, 0xB8C9DAD2, 0x67B5E1D1, 0x54FFD99F, 0x48ABCFDE
    );

    static final Themes XUAN = new Themes(
        "xuan", "宣纸松烟", false,
        0xFFF4F6F6, 0xFFE8EDF1, 0xFFFCFEFF, 0xFFD3DEE4, 0xFF172B3C, 0xFF385367, 0xFF50697A,
        0xFF365C77, 0xFFDFEAF1, 0xFFFFFFFF, 0xFFA5382C, 0xFFFBEAE7, 0xFF644D84,
        0xFFFFF0D5, 0xFF794914, 0xFFE3EAF2,
        0xEAFBFEFF, 0xBCC7D6E0, 0x50C0D0DD, 0x55D3DBE3, 0x46BECCD6
    );

    static final Themes LINEN = new Themes(
        "linen", "暖阳亚麻", false,
        0xFFFDF4E7, 0xFFF5E7D7, 0xFFFFFBF5, 0xFFE8D9C9, 0xFF372720, 0xFF674737, 0xFF735D4C,
        0xFF924324, 0xFFF7E1CD, 0xFFFFFFFF, 0xFFA52D3A, 0xFFFBE7E7, 0xFF685783,
        0xFFFFEAC1, 0xFF774208, 0xFFFAE5CE,
        0xEBFFFBF5, 0xBAE6CDBB, 0x63FFCA97, 0x5FFAE5B3, 0x47E9B19B
    );

    static final Themes NIGHT = new Themes(
        "night", "静夜炭松", true,
        0xFF101E26, 0xFF192C36, 0xFF203540, 0xFF354D58, 0xFFF1F7F4, 0xFFC0D4D6, 0xFFA2BBC1,
        0xFF83DDC6, 0xFF274948, 0xFF0A2528, 0xFFFF968B, 0xFF462C32, 0xFFC5BCFF,
        0xFF473923, 0xFFFFDA8C, 0xFF1D3547,
        0xDA203540, 0x534C737C, 0x48155958, 0x3533536B, 0x33363265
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
        new Scene("海上帆", 0xFF337AC1, 0xFF8DD8EF, 0xFFFFEDCA, 0xFF358EB6, 0xFF124B82, 0xB8FFF7C5, 0),
        new Scene("水乡桥", 0xFF708DA1, 0xFFB1CBC6, 0xFFFFEDCF, 0xFF749997, 0xFF244B56, 0xB6FFDDAB, 1),
        new Scene("风车田", 0xFF3C9EAC, 0xFFAADECA, 0xFFFFEDAD, 0xFFA8C85D, 0xFF24634A, 0xB2FFF3B5, 2),
        new Scene("落日城", 0xFF63499A, 0xFFEF8090, 0xFFFFB85F, 0xFF9A5685, 0xFF2A254E, 0xF4FF9A4B, 3),
        new Scene("雪中屋", 0xFF7589C2, 0xFFE3B8C4, 0xFFFFDCB7, 0xFF7584A9, 0xFF2C4367, 0xD8FFCAA7, 4),
        new Scene("极光林", 0xFF111339, 0xFF283E79, 0xFF42AFAC, 0xFF185266, 0xFF071931, 0xA66CFFD0, 5)
    };

    static Scene sceneAt(int idx) {
        if (idx < 0) idx = 0;
        return SCENES[idx % SCENES.length];
    }

    static final int[] SET_COLORS = {
        0xFF678489, 0xFF4684A5, 0xFFCA747B, 0xFF439579, 0xFF8875B3,
        0xFF7F91A3, 0xFFD78841, 0xFFC05D47, 0xFF4499A8, 0xFFAE6D97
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
