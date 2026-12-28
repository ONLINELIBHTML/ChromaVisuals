package net.developer.chromavisuals.client.gui.changelog;

import java.util.*;
import java.util.function.ToIntFunction;

/** Independent content-flow fixture for the two entry points; has no game dependency. */
public final class JournalContractChecks {
  static final ToIntFunction<String> measure=s->s.codePoints().map(c->c<128?5:7).sum();
  static ReleaseJournal.Release release(int n,int count){
    List<ReleaseJournal.Entry> entries=new ArrayList<>();
    for(int i=0;i<count;i++)entries.add(new ReleaseJournal.Entry(String.format("Р%02dх%02d слой цветного света",n,i),String.format("E%02dx%02d more colored light",n,i)));
    return new ReleaseJournal.Release("1.0.0-beta.17-friends."+n,"Friends."+n,entries);
  }
  static void ok(boolean b,String message){if(!b)throw new AssertionError(message);}
  static int cases;
  static void book(List<ReleaseJournal.Release> releases,boolean ru,int width,int rows){
    var pages=JournalPages.paginate(releases,ru,measure,width,rows);
    ok(!pages.isEmpty(),"no pages");StringBuilder body=new StringBuilder();
    for(var page:pages){ok(!page.isEmpty()&&page.size()<=rows,"overflow/empty page "+page.size()+" / "+rows);for(var line:page){ok(measure.applyAsInt(line.text())<=width,"line too wide: «"+line.text()+"» "+width);if(!line.heading())body.append(line.text());}}
    String text=body.toString().replaceAll("[^\\p{L}0-9]", "");int last=-1;
    for(var release:releases)for(var entry:release.entries()){
      String key=(ru?entry.ru():entry.en()).split(" ")[0];int hit=text.indexOf(key);
      ok(hit>last&&text.indexOf(key,hit+1)<0,"missing, repeated or reordered "+key+" width="+width+" rows="+rows+" hit="+hit+" last="+last);last=hit;}
    ok(text.contains(ru?"цветного":"colored"),"wrong locale");cases++;
  }
  public static void main(String[] argv){
    var r12=release(12,3);var r11=release(11,4);var r10=release(10,3);var r9=release(9,2);
    var shortBook=List.of(r12,r11,r10,r9);var recent=JournalPages.recent(shortBook);
    ok(recent.equals(List.of(r12,r11,r10)),"short history must include last three in order: "+recent);
    var bulk=release(13,31);var book=List.of(bulk,r12,r11,r10);var newest=JournalPages.recent(book);
    ok(newest.equals(List.of(bulk)),"31-change release must not mix old notes");
    for(var list:List.of(recent,newest,book))for(boolean ru:new boolean[]{true,false})for(int w:new int[]{72,120,285})for(int h:new int[]{2,3,6,12})book(list,ru,w,h);
    System.out.println("CV_JOURNAL_MODEL_PASS groups="+cases+"; 3/4/3 grouped; 31 alone; both locales, 3 widths x 4 heights x 3 books");
  }
}
