package net.developer.chromavisuals.client.gui;

import java.util.*;
import java.util.function.ToIntFunction;

public final class SocialTextChecks {
    private static void check(boolean condition) { if (!condition) throw new AssertionError(); }
    public static void main(String[] args) {
        ToIntFunction<String> count = s -> s.codePointCount(0,s.length());
        check(SocialText.safe("/say hi",30).equals("/say hi"));
        check(SocialText.safe("ab§z\u0001\u202Exe",20).equals("ab z  xe"));
        check(SocialText.safe("👩‍💻",8).equals("👩‍💻"));
        check(SocialText.safe("abc💜d",4).equals("abc💜"));
        check(SocialText.wrap("one two three",5,count).equals(List.of("one","two","three")));
        check(SocialText.wrap("абвгде",2,count).equals(List.of("аб","вг","де")));
        check(SocialText.wrap("💜💜💜",1,count).equals(List.of("💜","💜","💜")));
        check(SocialText.wrap("🌙a",0,count).equals(List.of("🌙","a")));
        check(SocialText.wrap("",5,count).equals(List.of("")));
        check(SocialText.wrap("a".repeat(600),499,count).stream().mapToInt(String::length).sum()==500);
        check(!SocialText.safe("a\u202E\u200Fb\u2066c\n",12).codePoints().anyMatch(cp->
                Character.getType(cp)==Character.FORMAT || Character.isISOControl(cp)));
        System.out.println("Social plain-text display checks passed");
    }
}
