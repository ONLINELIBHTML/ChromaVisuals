package net.developer.chromavisuals.client.gui;

public final class WindowAnchorChecks {
    private static void check(boolean ok) { if (!ok) throw new AssertionError("window anchor"); }
    static void run() {
        for (int screen : new int[]{160,240,320,427,854,1280,1920,3840}) {
            for (int window : new int[]{180,240,304,386,486,640}) {
                for (int pos=-20;pos<screen+20;pos++) {
                    int allowed=WindowAnchor.clamp(pos,screen,window);
                    int anchor=WindowAnchor.encode(pos,screen,window,8912);
                    check(anchor >= 0 && anchor <= 10000);
                    check(WindowAnchor.position(anchor,screen,window)==allowed);
                    check(allowed>=0 && allowed+window<=Math.max(screen,window));
                }
                check(WindowAnchor.position(-1,screen,window)==WindowAnchor.position(0,screen,window));
                check(WindowAnchor.position(Integer.MAX_VALUE,screen,window)==WindowAnchor.position(10000,screen,window));
            }
        }
        check(WindowAnchor.encode(0,200,300,8912)==8912);
        check(WindowAnchor.position(5000,640,400)==120);
        System.out.println("WindowAnchorChecks: PASS");
    }
    public static void main(String[] args) { run(); }
}
