package cn.grow.personal;

public class ChartScaleTest {
    public static void main(String[] args) {
        int[] durations = {3, 60, 61, 1500, 3600, 3700, 43200};
        String[] tops = {"30s", "60s", "2m", "26m", "60m", "2h", "12h"};
        for (int i = 0; i < durations.length; i++) {
            ChartScale scale = new ChartScale(new int[]{0, durations[i], 1});
            if (scale.max < durations[i] || !scale.labels[2].equals(tops[i]))
                throw new AssertionError(durations[i] + " seconds plotted as " + scale.labels[2]);
        }
        if (!ChartScale.duration(17).equals("17s") || !ChartScale.duration(1500).equals("25m"))
            throw new AssertionError("Duration units");
    }
}
