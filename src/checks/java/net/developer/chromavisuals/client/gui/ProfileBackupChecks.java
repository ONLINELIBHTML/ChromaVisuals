package net.developer.chromavisuals.client.gui;

import net.developer.chromavisuals.ModConfig;
import java.io.IOException;
import java.nio.file.*;
import java.util.Comparator;
import java.util.Map;

/** Production profile reader/writer with synthetic profiles; does not use or mutate the game config. */
public final class ProfileBackupChecks {
    private static Map<String,Object> profile(int red){
        return Map.of("modConfig",Map.of("menuAccentR",red),"modules",Map.of());
    }
    private static int red(Map<String,Object> p){return ((Number)((Map<?,?>)p.get("modConfig")).get("menuAccentR")).intValue();}
    private static void require(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    @FunctionalInterface private interface Read {void run() throws IOException;}
    private static void rejected(Read fn,String what)throws IOException{
        try{fn.run();}catch(IOException | RuntimeException expected){return;}
        throw new AssertionError(what);
    }
    public static void main(String[] args)throws IOException{run();}
    static void run()throws IOException{
        Path dir=Files.createTempDirectory("cv-profile-backup-check");
        try{
            Path file=dir.resolve("demo.json"), backup=dir.resolve("demo.json.bak");
            require(LocalProfiles.write(file,profile(17))&&LocalProfiles.write(file,profile(29)),"first and second write");
            var normal=LocalProfiles.readForPreview(file);
            require(!normal.backup()&&red(normal.data())==29&&red(LocalProfiles.read(backup))==17,"prefer valid main");
            String oldBackup=Files.readString(backup);
            String invalid="{\"modConfig\":\"wrong schema\",\"modules\":{}}";
            Files.writeString(file,invalid);
            int before=ModConfig.menuAccentR;
            var recovered=LocalProfiles.readForPreview(file);
            require(recovered.backup()&&red(recovered.data())==17,"recover valid backup from wrong schema");
            LocalProfiles.describe(recovered.data());
            require(ModConfig.menuAccentR==before&&Files.readString(file).equals(invalid)&&Files.readString(backup).equals(oldBackup),
                    "preview must not apply, rename or rewrite anything");
            // Hotkeys still require a valid main; only a visible backup preview may choose the fallback.
            rejected(()->LocalProfiles.read(file),"direct primary-only reader unexpectedly accepted fallback");
            require(!LocalProfiles.write(file,Map.of("modConfig","bad")),"invalid new profile accepted");
            require(Files.readString(file).equals(invalid)&&Files.readString(backup).equals(oldBackup),"failed save changed previous files");
            // Saving a new valid version may not rotate the corrupted main into the only good backup.
            require(LocalProfiles.write(file,profile(81)),"replace invalid file");
            require(red(LocalProfiles.read(file))==81&&Files.readString(backup).equals(oldBackup),"damaged main overwrote useful backup");
            require(LocalProfiles.write(file,profile(92))&&red(LocalProfiles.read(backup))==81,"healthy main still rotates backup");
            // Truncated and invalid UTF-8 main also recover without writing to either file.
            Files.writeString(file,"{");
            require(LocalProfiles.readForPreview(file).backup()&&red(LocalProfiles.readForPreview(file).data())==81,"truncated main");
            byte[] broken={(byte)0xc3,(byte)0x28};
            Files.write(file,broken);
            require(LocalProfiles.readForPreview(file).backup()&&java.util.Arrays.equals(broken,Files.readAllBytes(file)),"bad UTF-8 main");
            Files.writeString(backup,"{");
            rejected(()->LocalProfiles.readForPreview(file),"both corrupt accepted");
            Files.writeString(backup,oldBackup);
            Files.delete(file);
            rejected(()->LocalProfiles.readForPreview(file),"deleted profile resurrected from stale backup");
            require(!Files.exists(file)&&Files.readString(backup).equals(oldBackup),"deleted profile changed on preview");
            // A backup symlink cannot be used to import a different file.
            Files.writeString(file,invalid);
            Files.delete(backup);
            Path outside=dir.resolve("other.json");
            require(LocalProfiles.write(outside,profile(30)),"symlink source");
            boolean linked=false;
            try{Files.createSymbolicLink(backup,outside);linked=true;}
            catch(UnsupportedOperationException | IOException unsupported){/* may require OS privilege */}
            if(linked) rejected(()->LocalProfiles.readForPreview(file),"linked backup accepted");
            System.out.println("ProfileBackupChecks: PASS");
        }finally{
            try(var paths=Files.walk(dir)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
