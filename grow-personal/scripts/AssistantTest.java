package cn.grow.personal;

public final class AssistantTest {
    static void check(boolean b) {
        if (!b) throw new AssertionError();
    }
    public static void main(String[] args) {
        check(NudgePolicy.quiet(1410,1410,420));
        check(NudgePolicy.quiet(419,1410,420));
        check(!NudgePolicy.quiet(420,1410,420));
        check(!NudgePolicy.quiet(0,0,0));
        check(NudgePolicy.quiet(90,60,120));
        check(!NudgePolicy.risk(10800000,0));
        check(!NudgePolicy.risk(0,0));
        check(!NudgePolicy.risk(60000,1));
        check(NudgePolicy.risk(10799999,0));
        check(!NudgePolicy.ready(7200000,1,0));
        check(NudgePolicy.ready(7200001,1,0));
        check(!NudgePolicy.ready(7200001,1,3));
        check(NudgePolicy.ready(14400001,1,3));
        check(!NudgePolicy.scrolling(1500000,true,0));
        check(!NudgePolicy.scrolling(1500001,false,0));
        check(NudgePolicy.scrolling(1500001,true,0));
        check(!NudgePolicy.scrolling(1500001,true,3));
        check(!NudgePolicy.night(1379,950000,12));
        check(!NudgePolicy.night(1380,900000,7));
        check(NudgePolicy.night(1380,900001,0));
        check(NudgePolicy.night(1380,0,8));
        check(!NudgePolicy.digest(1349,true,true,false));
        check(!NudgePolicy.digest(1350,true,true,true));
        check(!NudgePolicy.digest(1350,true,false,false));
        check(!NudgePolicy.digest(1350,false,true,false));
        check(NudgePolicy.digest(1350,true,true,false));
        System.out.println("ASSISTANT_POLICY_PASS");
    }
}
