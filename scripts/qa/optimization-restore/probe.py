#!/usr/bin/env python3
"""Dependent on local Gson. Extracts exact file repair methods; fakes only OptionInstance codecs & game dir."""
import argparse
from pathlib import Path
import subprocess,tempfile
HERE=Path(__file__).resolve().parent
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("--gson",type=Path,required=True,help="Existing Gson 2.11+ JAR; the test never downloads dependencies.")
parser.add_argument("--root",type=Path,default=HERE.parents[2],help="ChromaVisuals repository root.")
parser.add_argument("--source",type=Path,help="Optional isolated OptimizationModule.java under review.")
args=parser.parse_args()
source_path=args.source or args.root/"src/main/java/net/developer/chromavisuals/module/effects/OptimizationModule.java"
source=source_path.read_text(encoding="utf-8")
if not args.gson.is_file():
    parser.error("Missing local Gson dependency")
parts=source[source.index('    private static final int MAX_OPTIONS_BYTES'):source.index('    private void restore(Options o) {')]
template=r'''import com.google.gson.*;
import com.google.gson.stream.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;
import java.util.function.*;

class JsonOps { static final JsonOps INSTANCE=new JsonOps(); }
class Result<T> {
  Optional<T> value; Result(T value){this.value=Optional.ofNullable(value);}
  Optional<T> result(){return value;}
}
class FakeCodec<T> {
  Function<JsonElement,T> decode; Function<T,JsonElement> encode;
  FakeCodec(Function<JsonElement,T> d, Function<T,JsonElement> e){decode=d;encode=e;}
  Result<T> parse(JsonOps ops,JsonElement v){try{return new Result<T>(decode.apply(v));}catch(RuntimeException e){return new Result<T>(null);}}
  Result<JsonElement> encodeStart(JsonOps ops,T v){return new Result<JsonElement>(encode.apply(v));}
}
class OptionInstance<T> {
  T v; FakeCodec<T> c; OptionInstance(T v, FakeCodec<T> c){this.v=v;this.c=c;}
  T get(){return v;} FakeCodec<T> codec(){return c;}
}
class FabricLoader {
  static Path path; static final FabricLoader inst=new FabricLoader();
  static FabricLoader getInstance(){return inst;} Path getGameDir(){return path;}
}
public class Probe {
  /*@SOURCE*/
  static int checks=0, samples=0;
  static void ck(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
  static FakeCodec<Integer> INT=new FakeCodec<>(j->j.isJsonPrimitive()&&j.getAsJsonPrimitive().isNumber()&&j.getAsDouble()==(double)j.getAsInt()?j.getAsInt():null,JsonPrimitive::new);
  static FakeCodec<Boolean> BOOL=new FakeCodec<>(j->j.isJsonPrimitive()&&j.getAsJsonPrimitive().isBoolean()?j.getAsBoolean():null,JsonPrimitive::new);
  static FakeCodec<String> STR=new FakeCodec<>(j->j.isJsonPrimitive()&&j.getAsJsonPrimitive().isString()?j.getAsString():null,JsonPrimitive::new);
  static Map<String,OptionInstance<?>> set=Map.of("simulationDistance",new OptionInstance<>(9,INT),"entityShadows",new OptionInstance<>(true,BOOL),"cloudStatus",new OptionInstance<>("fancy",STR));
  static String cloud=diskOptionKey("cloudStatus");
  static Path sample(Path root,String tag){samples++;try{Path p=Files.createDirectory(root.resolve(tag));FabricLoader.path=p;return p.resolve("options.txt");}catch(IOException e){throw new AssertionError(e);}}
  static void bad(Path dir,String tag,byte[] before) throws IOException {
    Path p=sample(dir,tag);
    Files.write(p,before);
    ck(!persistRestoredOptions(set),tag+" accepted");
    ck(Arrays.equals(before,Files.readAllBytes(p)),tag+" changed");
    try(var children=Files.list(p.getParent())){ck(children.count()==1,tag+" temporary leaked");}
  }
  public static void main(String[] args) throws Exception {
    Path root=Path.of(args[0]);
    ck(diskOptionKey("cloudStatus").equals("renderClouds")&&diskOptionKey("ambientOcclusion").equals("ao")&&diskOptionKey("simulationDistance").equals("simulationDistance"),"Minecraft 26.1.2 persisted key aliases");
    String orig="version:4553\r\nkey.пример:weird:🚀\nbobView:false\r\nsimulationDistance:5\r\n"+cloud+":\"off\"\rthird:value:verbatim\nentityShadows:false";
    String want=orig.replace("simulationDistance:5","simulationDistance:9").replace(cloud+":\"off\"",cloud+":\"fancy\"").replace("entityShadows:false","entityShadows:true");
    Path p=sample(root,"mixed");
    Files.writeString(p,orig);
    boolean posix=Files.getFileStore(p).supportsFileAttributeView("posix");
    if(posix) Files.setPosixFilePermissions(p,PosixFilePermissions.fromString("rw-r-----"));
    ck(persistRestoredOptions(set),"failed mixed-line restore");
    ck(Files.readString(p).equals(want),"mixed lines/unrelated bytes altered");
    if(posix) ck(Files.getPosixFilePermissions(p).equals(PosixFilePermissions.fromString("rw-r-----")),"mode altered");
    try(var children=Files.list(p.getParent())){ck(children.count()==1,"temp file leaked");}
    var good=want.replace("simulationDistance:9","simulationDistance: 9 ");
    Files.writeString(p,good);
    Files.setLastModifiedTime(p,FileTime.fromMillis(100000));
    var modified=Files.getLastModifiedTime(p);
    var key=Files.readAttributes(p,BasicFileAttributes.class).fileKey();
    ck(persistRestoredOptions(set),"failed no-op");
    ck(Files.readString(p).equals(good),"no-op rewrote formatting");
    ck(Files.getLastModifiedTime(p).equals(modified),"no-op changed mtime");
    ck(Objects.equals(Files.readAttributes(p,BasicFileAttributes.class).fileKey(),key),"no-op replaced inode");
    bad(root,"missing",orig.replace("entityShadows:false","").getBytes(StandardCharsets.UTF_8));
    bad(root,"duplicate",(orig+"\nsimulationDistance:2\n").getBytes(StandardCharsets.UTF_8));
    bad(root,"empty",new byte[0]);
    for(String raw:List.of("broken","1 true","null","true","9.3","{}","NaN","[5]","5//comment","'5'","")) {
       bad(root,"bad-"+samples,orig.replace("simulationDistance:5","simulationDistance:"+raw).getBytes(StandardCharsets.UTF_8));
    }
    bad(root,"unquoted-enum",orig.replace(cloud+":\"off\"",cloud+":off").getBytes(StandardCharsets.UTF_8));
    bad(root,"oversized",("unrelated:"+"x".repeat(MAX_OPTIONS_BYTES)+"\n"+orig).getBytes(StandardCharsets.UTF_8));
    bad(root,"invalid-utf8",new byte[]{(byte)0xff});
    Path absent=sample(root,"absent");
    ck(persistRestoredOptions(set),"absent file failed");
    ck(!Files.exists(absent,LinkOption.NOFOLLOW_LINKS),"absent file created");
    Path dir=sample(root,"directory");
    Files.createDirectory(dir);
    ck(!persistRestoredOptions(set),"directory accepted");
    ck(Files.isDirectory(dir),"directory altered");
    ck(persistRestoredOptions(Map.of()),"empty tracked should short circuit");
    Path link=sample(root,"symlink");
    Path target=Files.writeString(link.resolveSibling("target"),orig);
    try{
       Files.createSymbolicLink(link,target);
       ck(!persistRestoredOptions(set),"symlink accepted");
       ck(Files.isSymbolicLink(link),"symlink replaced");
       ck(Files.readString(target).equals(orig),"symlink target changed");
       Path brokenLink=sample(root,"broken-symlink");
       Files.createSymbolicLink(brokenLink,brokenLink.resolveSibling("missing"));
       ck(!persistRestoredOptions(set),"broken symlink treated absent");
       ck(Files.isSymbolicLink(brokenLink),"broken symlink altered");
    }catch(UnsupportedOperationException|FileSystemException e) {
       if(posix) throw e;
       System.out.println("SKIP unsupported symlink creation on this fixture filesystem");
    }
    Path encoding=sample(root,"invalid-encode");
    Files.writeString(encoding,orig);
    var failedEncode=new LinkedHashMap<>(set);
    FakeCodec<Integer> noEncode=new FakeCodec<>(INT.decode,v->null);
    failedEncode.put("simulationDistance",new OptionInstance<>(9,noEncode));
    ck(!persistRestoredOptions(failedEncode),"invalid encode accepted");
    ck(Files.readString(encoding).equals(orig),"invalid encode changed file");
    try(var children=Files.list(encoding.getParent())){ck(children.count()==1,"invalid encode leaked temp");}
    Path racing=sample(root,"external-edit");
    Files.writeString(racing,orig);
    String external=orig.replace("bobView:false","bobView:true");
    FakeCodec<Integer> race=new FakeCodec<>(INT.decode,v->{try{Files.writeString(racing,external);}catch(IOException e){throw new UncheckedIOException(e);}return new JsonPrimitive(v);});
    var changed=new LinkedHashMap<>(set);
    changed.put("simulationDistance",new OptionInstance<>(9,race));
    ck(!persistRestoredOptions(changed),"concurrent edit overwritten");
    ck(Files.readString(racing).equals(external),"concurrent edit not preserved");
    try(var children=Files.list(racing.getParent())){ck(children.count()==1,"external edit leaked temp");}
    System.out.println("PASS "+checks+" assertions over "+samples+" synthetic paths; actual file methods, Gson strict, mocked codecs only.");
  }
}
'''
with tempfile.TemporaryDirectory(prefix='chroma23-restore-probe-') as tmp:
    tmp=Path(tmp)
    out=tmp/'Probe.java'
    out.write_text(template.replace('/*@SOURCE*/',parts),encoding="utf-8")
    gson=args.gson.resolve()
    subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-encoding','UTF-8','-cp',str(gson),'-d',str(tmp),str(out)],check=True)
    fixtures=tmp/'fixtures';fixtures.mkdir()
    subprocess.run(['java','-ea','-cp',f'{gson}:{tmp}','Probe',str(fixtures)],check=True)
