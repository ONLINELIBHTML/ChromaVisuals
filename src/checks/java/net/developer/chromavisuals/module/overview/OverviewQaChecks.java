package net.developer.chromavisuals.module.overview;

public final class OverviewQaChecks {
    public static void main(String[] args) {
        String text = "İ: hello ALICE and alice_2";
        assert ChatAuditSupport.findWord(text, "alice", 0, text.length()) == text.indexOf("ALICE");
        assert ChatAuditSupport.findWord(text, "alice", text.indexOf("alice_2"), text.length()) == -1;
        String nonBmp = "𝔄Alice";
        assert ChatAuditSupport.findWord(nonBmp, "alice", 0, nonBmp.length()) == -1;
        String repeated = "Alice, ALICE!";
        assert ChatAuditSupport.findWord(repeated, "alice", 5, repeated.length()) == 7;
        assert ChatAuditSupport.findWord("Alice", "alice", 0, 4) == -1;
    }
}
