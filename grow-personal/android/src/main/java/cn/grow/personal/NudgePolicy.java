package cn.grow.personal;

final class NudgePolicy {
    static boolean quiet(int t,int start,int end) {
        return start<=end ? t>=start && t<end : t>=start || t<end;
    }
    static boolean risk(long remaining,long seconds) {
        return remaining>0 && remaining<10800000 && seconds==0;
    }
    static boolean ready(long now,long previous,int ignored) {
        return previous==0 || now-previous >= (ignored>=3 ? 14400000 : 7200000);
    }
    static boolean scrolling(long active,boolean priority,int ignored) {
        return priority && active>(ignored>=3 ? 2100000 : 1500000);
    }
    static boolean night(int minute,long lit,int switches) {
        return minute>=1380 && (lit>900000 || switches>=8);
    }
    static boolean digest(int minute,boolean charging,boolean idle,boolean exists) {
        return minute>=1350 && charging && idle && !exists;
    }
}
