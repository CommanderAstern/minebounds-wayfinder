package wayfinder;

import wayfinder.Atlas.Point;
import static wayfinder.Verify.check;

final class EchoMineTest {
    static void run(){
        var e=new EchoMine();
        check(EchoMine.panelY(EchoMine.TOP,480,4)==4,"no gap when timers are off");
        check(EchoMine.panelY(EchoMine.TOP,480,30)==33,"two timers");
        check(EchoMine.panelY(EchoMine.TOP,480,45)==48,"two timers and warning");
        for(int h:new int[]{240,270,360,480,720})for(boolean warning:new boolean[]{false,true}){
            int rows=Math.min(6,EchoMine.timerLimit(h,warning));
            int end=4+rows*13+(warning?15:0);
            int y=EchoMine.panelY(EchoMine.TOP,h,end);
            check(y>end&&y+EchoMine.HEIGHT<=h/2-12,"clear timers and crosshair");
        }
        check(EchoMine.panelY(1,480,45)==381,"existing Turbo preset");
        long t=1_000_000;
        for(String s:new String[]{"[MEMBER] Player: Echo 7 is now active.","Echo 0 is now active.",
                "Echo 17 is now active.","Echo 2 is now active. Trade me","Echo 1 is now sealed, and",
                "Chat:\nEcho 7 is now active."," ".repeat(512)+"Echo 1 is now active."}){
            e.message(s,t);
            check(e.target(t)==0,"ignore non-announcement");
        }
        e.observe(7);
        check(e.target(t)==0,"no single-sample guess");
        e.observe(7);
        check(e.target(t)==7&&e.remaining(t)==0,"no guessed countdown");
        e.observe(0);
        check(e.target(t)==0,"drop ambiguous block hint");
        e.message("          §bEcho 12 is now active.",t);
        check(e.target(t)==12&&e.remaining(t)==240,"start Echo");
        e.message("Echo 12 is now active.",t+3000);
        check(e.remaining(t+3000)==237,"ignore duplicate");
        e.message("Echo Mine has shifted!\n  Echo 12 is now sealed, and\n  Echo 8 is now active.\n",t+8000);
        check(e.target(t+8000)==8&&e.remaining(t+8000)==240,"early shift");
        check(e.remaining(t+247999)==1&&e.target(t+248000)==0,"expire without guessing");
        check(EchoMine.clock(61).equals("1:01")&&EchoMine.clock(0).equals("--:--"),"clock format");
        for(int i=1;i<=16;i++){
            e.message("Echo "+i+" is now active.",t);
            check(e.target(t)==i,"all island ids");
            check(EchoMine.inside(new Point(EchoMine.x(i)+.5,12,EchoMine.z(i)+.5),i),"island footprint");
        }
        e.message("Echo 16 is now sealed, and",t+1000);
        check(e.target(t+1000)==0,"drop sealed island");
        check(EchoMine.x(1)==2&&EchoMine.z(1)==-222&&EchoMine.x(16)==212&&EchoMine.z(16)==-12,"grid orientation");
        check(EchoMine.cave(new Point(107.5,23.5,59.5))&&!EchoMine.cave(new Point(107,110,59)),"exclude surface");
        check(Math.abs(EchoMine.bearing(0,10,0))<.001,"south ahead");
        check(Math.sin(EchoMine.bearing(10,0,180))>.99,"east right when facing north");
        check(Math.sin(EchoMine.bearing(10,0,0))<-.99,"east left when facing south");
        check(Math.cos(EchoMine.bearing(0,-10,0))<-.99,"turn around");
        e.message("Echo 6 is now active.",t);
        e.reset();
        check(e.target(t)==0,"new session");
    }
}
