package net.developer.chromavisuals.client.gui;

import com.google.gson.JsonParser;
import net.developer.chromavisuals.ModConfig;
import net.developer.chromavisuals.api.module.*;
import net.developer.chromavisuals.api.module.Module;
import net.developer.chromavisuals.config.LegacyConfigIO;
import net.developer.chromavisuals.config.ModuleConfigStore;
import java.nio.file.*;
import java.util.*;

/** Synthetic settings over the actual module/setting/store classes, isolated filesystem only. */
public final class ProfilePersistenceChecks {
    static final class FixtureModule extends Module {
        final NumberSetting strength=register(new NumberSetting("Strength","",0,100,1,5,""));
        final BooleanSetting flag=register(new BooleanSetting("Flag","",true));
        final ColorSetting color=register(new ColorSetting("Color","",10,20,30,255));
        final ModeSetting mode=register(new ModeSetting("Mode","",new String[]{"A","B"},0));
        final KeybindSetting nested=register(new KeybindSetting("Nested",66));
        final BooleanSetting local=register(new BooleanSetting("Local Permission","",false){
            @Override public boolean portable(){return false;}
        });
        boolean failEnable;
        int onEnableStrength=-1;
        FixtureModule(String name,boolean initial){super(name,"",Category.HUD,initial,65);}
        @Override protected void onEnable(){
            if(failEnable)throw new IllegalStateException("synthetic module callback");
            onEnableStrength=Math.round(strength.get());
        }
    }
    static void require(boolean b,String m){if(!b)throw new AssertionError(m);}
    static Map<String,Object> desired(){
        return Map.of("modConfig",Map.of("menuAccentR",91),
                "modules",Map.of(
                    "Aura",Map.of("enabled",false,"Strength","33","Flag","false","Color","20,40,60,80,c",
                            "Mode","1","Nested","71","__key","70","Local Permission",true),
                    "Ground Aura",Map.of("enabled",true,"Strength","42","Local Permission","false"),
                    "Auras",Map.of("enabled",false)));
    }
    static void snapshot(Map<String,Object> expected,String what){require(expected.equals(LocalProfiles.capture()),what);}
    static void untouched(Path global,String g,Path modules,String m,String what)throws Exception{
        require(Files.readString(global).equals(g)&&Files.readString(modules).equals(m),what);
    }
    public static void main(String[] args)throws Exception{
        Path dir=Path.of(System.getProperty("cv.configDir")).resolve("chromavisuals");
        Files.createDirectories(dir);
        Path global=dir.resolve("legacy.json"), modules=dir.resolve("modules.json");
        Path unrelated=dir.resolve("waypoints.json");
        Files.writeString(unrelated,"[\"synthetic unrelated document\"]");
        FixtureModule a=new FixtureModule("Aura",true), b=new FixtureModule("Ground Aura",false),
                fault=new FixtureModule("Config Fault",false);
        b.local.set(true);
        ModuleManager.register(a);ModuleManager.register(b);ModuleManager.register(fault);FeatureGroups.install();ModuleManager.syncGroups();
        ModuleGroup group=(ModuleGroup)ModuleManager.all().stream().filter(x->x.name().equals("Auras")).findFirst().orElseThrow();
        require(group.isEnabled()&&group.parts().size()==2,"fixture group");
        ModConfig.menuAccentR=101;
        require(LegacyConfigIO.saveChecked()&&ModuleConfigStore.saveChecked(),"seed initial files");
        require(!Files.readString(modules).contains("Local Permission")&&!LocalProfiles.json(LocalProfiles.capture()).contains("Local Permission"),"device-only permission exported");
        var noConsent=Map.<String,Object>of("modules",Map.of("Aura",Map.of("Local Permission",true),
                "Ground Aura",Map.of("Local Permission","false")));
        require(LocalProfiles.describe(noConsent).settings()==0,"permission shown in preview changes");
        // Even a crafted local modules.json cannot change a device-only setting.
        var injected=JsonParser.parseString(Files.readString(modules)).getAsJsonObject();
        injected.getAsJsonObject("Aura").addProperty("Local Permission","true");
        injected.getAsJsonObject("Ground Aura").addProperty("Local Permission","false");
        Files.writeString(modules,injected.toString());
        ModuleConfigStore.load();
        require(!a.local.get()&&b.local.get(),"generic config imported device-only permission");
        require(ModuleConfigStore.saveChecked()&&!Files.readString(modules).contains("Local Permission"),"permission persisted on next save");
        var initial=LocalProfiles.capture();
        String oldGlobal=Files.readString(global),oldModules=Files.readString(modules);
        int history=StudioPanel.invalidated;
        var r=LocalProfiles.applySafely(desired(),true);
        require(r.error()==null&&r.before().equals(initial),"profile Apply falsely failed or changed Undo snapshot");
        require(!a.isEnabled()&&b.isEnabled()&&group.isEnabled(),"group did not mirror parts");
        require(b.onEnableStrength==42&&a.strength.get()==33&&!a.flag.get()&&a.mode.index()==1&&a.color.isCustom(),"settings not restored before enable");
        require(a.keybind().key()==65&&a.nested.key()==66,"keep-key setting lost");
        require(!a.local.get()&&b.local.get()&&StudioPanel.invalidated==history+1,"profile changed device permission or missing successful history invalidation");
        var applied=LocalProfiles.capture();
        // Reload both real files after deliberately disturbing global, module, keys and group state.
        ModConfig.menuAccentR=5;a.strength.set(4);a.keybind().setKey(90);a.nested.setKey(89);b.setEnabled(false);ModuleManager.syncGroups();
        LegacyConfigIO.load();ModuleConfigStore.load();
        snapshot(applied,"disk reload disagreed with successful Apply");
        require(group.isEnabled()&&!a.local.get()&&b.local.get(),"disk reload changed group or consent");
        require(LocalProfiles.applySafely(r.before(),false).error()==null,"Undo failed");snapshot(initial,"Undo didn't restore initial fields");
        untouched(global,oldGlobal,modules,oldModules,"Undo disk mismatch");
        // Include keys when explicitly requested and recover them with Undo.
        var withKeys=LocalProfiles.applySafely(desired(),false);
        require(withKeys.error()==null&&a.keybind().key()==70&&a.nested.key()==71,"import requested keys not applied");
        require(LocalProfiles.applySafely(withKeys.before(),false).error()==null,"Undo with changed keys");
        snapshot(initial,"Undo keys");
        // Callback failure must restore previous module state and preserve existing config.
        fault.failEnable=true;history=StudioPanel.invalidated;
        var callback=LocalProfiles.applySafely(Map.of("modConfig",Map.of("menuAccentR",22),
                "modules",Map.of("Config Fault",Map.of("enabled",true))),false);
        require(callback.error()!=null&&callback.before()==null&&StudioPanel.invalidated==history,"callback error reported success");
        snapshot(initial,"callback rollback");
        untouched(global,oldGlobal,modules,oldModules,"callback error wrote failed profile");
        fault.failEnable=false;
        // A directory occupying the temporary save path reproduces failed writes while preserving primary.
        for(Path file:List.of(global,modules)){
            Path obstacle=file.resolveSibling(file.getFileName()+".tmp");
            Files.createDirectory(obstacle);
            history=StudioPanel.invalidated;
            try{
                var failure=LocalProfiles.applySafely(desired(),false);
                require(failure.error()!=null&&failure.before()==null&&failure.error().startsWith("Profile save failed; previous settings restored"),"write error reported successful Apply");
                snapshot(initial,"write failure did not restore previous runtime preferences");
                require(StudioPanel.invalidated==history,"failed write invalidated valid previous history");
                untouched(global,oldGlobal,modules,oldModules,"checked rollback did not preserve previous primary files");
            }finally{Files.delete(obstacle);}
        }
        // If an external write made the disk differ from the active snapshot and even the
        // rollback cannot save, report in-memory restoration only, preserving that file.
        String external=oldGlobal.replace("\"menuAccentR\": 101","\"menuAccentR\": 19");
        require(!external.equals(oldGlobal),"external edit fixture");
        Files.writeString(global,external);
        Path obstacle=global.resolveSibling("legacy.json.tmp");
        Files.createDirectory(obstacle);
        try{
            var uncertain=LocalProfiles.applySafely(desired(),false);
            require(uncertain.error()!=null&&uncertain.error().contains("disk not verified"),"unverifiable disk restoration falsely reported complete");
            snapshot(initial,"unsaved rollback lost active preferences");
            require(Files.readString(global).equals(external)&&Files.readString(modules).equals(oldModules),"unwritable external file changed");
        }finally{Files.delete(obstacle);Files.writeString(global,oldGlobal);}
        require(Files.readString(unrelated).equals("[\"synthetic unrelated document\"]"),"profile touched unrelated document");
        // Restore write access, then exercise save + intentional syntax corruption and backup reload.
        require(LocalProfiles.applySafely(desired(),false).error()==null,"post-fault apply failed");
        Files.writeString(modules,"{");
        ModuleConfigStore.load();
        require(a.isEnabled()&&!b.isEnabled()&&group.isEnabled()&&a.keybind().key()==65&&a.nested.key()==66,
                "module backup reload lost prior states/keybinds/group");
        require(!a.local.get()&&b.local.get(),"backup changed device-only permission");
        require(LocalProfiles.applySafely(initial,false).error()==null,"restore after backup reload failed");
        snapshot(initial,"post-reload restore");
        System.out.println("PROFILE_PERSISTENCE_PASS apply, keep/import keys, reload, group callbacks, Undo, callback rollback, two IO failure orders, backup recovery, nonportable consent");
    }
}
