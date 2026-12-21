package cn.grow.personal;

final class ChartScale {
    final int max;
    final String[] labels = new String[3];

    ChartScale(int[] values) {
        int peak = 30;
        for (int v : values) peak = Math.max(peak, v);
        int unit = peak <= 60 ? 1 : peak <= 3600 ? 60 : 3600;
        String suffix = unit == 1 ? "s" : unit == 60 ? "m" : "h";
        int half = (int) Math.ceil(peak / (2.0 * unit));
        max = (int) Math.min(Integer.MAX_VALUE, 2L * unit * half);
        labels[0] = "0";
        labels[1] = half + suffix;
        labels[2] = 2 * half + suffix;
    }

    static String duration(int sec) {
        if (sec < 60) return sec + "s";
        if (sec < 3600) return sec / 60 + "m";
        int minutes = (sec / 60) % 60;
        return sec / 3600 + "h" + (minutes == 0 ? "" : String.valueOf(minutes));
    }
}
