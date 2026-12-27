package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.api.module.BooleanSetting;
import net.developer.chromavisuals.api.module.ColorSetting;
import net.developer.chromavisuals.api.module.KeybindSetting;
import net.developer.chromavisuals.api.module.ModeSetting;
import net.developer.chromavisuals.api.module.NumberSetting;
import net.developer.chromavisuals.config.SafeJsonFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;

public final class ConfigGuiChecks {
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        WindowAnchorChecks.run();
        TextFieldChecks.run();
        ProfileBackupChecks.run();
        var color = new ColorSetting("Color","",20,30,40,50);
        color.makeCustom();
        var before = color.serialize();
        color.deserialize("255,no,25,80");
        require(before.equals(color.serialize()), "invalid color is atomic");
        color.deserialize("255,10,5,80,c");
        require("255,10,5,80,c".equals(color.serialize()), "custom color round trip");
        color.deserialize("1,2,3,4,bad");
        require("255,10,5,80,c".equals(color.serialize()),"invalid custom bit ignored");
        var bool = new BooleanSetting("Flag","",true);
        bool.deserialize("broken");
        require(bool.get(),"invalid boolean preserves value");
        bool.deserialize("false");
        require(!bool.get(),"valid boolean");
        var key = new KeybindSetting("Key",65);
        for (String invalid : new String[]{"-2","0","42","270","349","1008","99999","NaN"}) {
            key.deserialize(invalid);
            require(key.key()==65,"invalid key rejected: "+invalid);
        }
        for (int valid:new int[]{-1,32,39,65,93,96,256,314,336,348,1000,1007}) {
            key.deserialize(Integer.toString(valid));
            require(key.key()==valid,"valid key: "+valid);
        }

        var number = new NumberSetting("N","",0,100,1,5,"");
        var mode = new ModeSetting("M","",new String[]{"A","B","C"},0);
        require(!LocalProfiles.validSerialized(number,"NaN"),"profile NaN");
        require(!LocalProfiles.validSerialized(number,"Infinity"),"profile infinity");
        require(!LocalProfiles.validSerialized(mode,"999"),"invalid profile mode");
        require(LocalProfiles.validSerialized(mode,"2"),"valid profile mode");
        require(!LocalProfiles.validSerialized(key,"2147483647"),"invalid profile key");
        require(!LocalProfiles.validSerialized(color,"255,bad,0,255"),"invalid profile color");

        int[] counts={5,5,7,6,4,5,4,3};
        int[] modern={4,4,6,5,3,4,3,2}; // Prism trails and Koi companion
        String code=StudioSceneCode.encode(42,12,modern,false,13,counts);
        var scene=StudioSceneCode.decode(code,13,counts);
        require(scene!=null && scene.bits()==42 && scene.theme()==12 && !scene.neon()
                && Arrays.equals(scene.modes(), modern),"modern CV1 roundtrip");
        require(StudioSceneCode.decode("CV1-1f00122041",13,counts)==null,"wrong length rejected");
        require(StudioSceneCode.decode(code.substring(0,10)+"9"+code.substring(11),13,counts)==null,"invalid live mode rejected");
        require(StudioSceneCode.decode(code.substring(0,6)+"f"+code.substring(7),13,counts)==null,"invalid theme rejected");
        require(StudioSceneCode.decode(code+"0",13,counts)==null,"trailing data rejected");
        String legacy=StudioSceneCode.encode(0x3f,0,new int[]{0,1,2,2,1,0,0,1},true,13,counts);
        require(StudioSceneCode.decode(legacy,13,counts)!=null,"legacy scene accepted");

        Path dir=Files.createTempDirectory("chromavisuals-config-check");
        try {
            Path file=dir.resolve("state.json"), backup=dir.resolve("state.json.bak");
            require(SafeJsonFile.write(file,"{\"n\":1}"),"first save");
            require(SafeJsonFile.write(file,"{\"n\":2}"),"second save");
            require(Files.readString(backup).equals("{\"n\":1}"),"backup valid");
            Files.writeString(file,"{\"n\":x "); // malformed JSON, exact same length as previous
            require(SafeJsonFile.write(file,"{\"n\":2}"),"same length corrupt file rewritten");
            require(Files.readString(file).equals("{\"n\":2}"),"file fixed");
            require(Files.readString(backup).equals("{\"n\":1}"),"corrupt file never overwrites backup");
            Files.writeString(file,"{\"n\":3}");
            require(SafeJsonFile.write(file,"{\"n\":2}"),"same length external edit recognized");
            require(Files.readString(backup).equals("{\"n\":3}"),"valid external version backed up");
            Files.writeString(file,"{");
            String recovered=SafeJsonFile.load(file, text -> text.startsWith("{\"n\":") && text.endsWith("}") ? text : null);
            require("{\"n\":3}".equals(recovered),"backup recovers corrupt main");
            Path text=dir.resolve("lastserver.txt");
            require(SafeJsonFile.write(text,"Name\nlocalhost"),"non-JSON text still supported");
        } finally {
            try (var paths=Files.walk(dir)) {
                for (Path path:paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
        System.out.println("ConfigGuiChecks: PASS");
    }
}
