#!/usr/bin/env python3
"""Exact Chroma lease/compat classes with local Gson, typed Sodium schema doubles.

Optional --upstream points to a local read-only tree of independently obtained
SodiumOptions.java and FileUtil.java matching official release (for independent
proof with actual upstream save/load, never fetched by this test).
"""
import argparse, subprocess, tempfile
from pathlib import Path
a=argparse.ArgumentParser()
a.add_argument("--gson",type=Path,required=True)
a.add_argument("--root",type=Path,default=Path(__file__).resolve().parents[3])
a.add_argument("--upstream",type=Path)
args=a.parse_args()
prefix='net/caffeinemc/mods/sodium/client/'
src={
 "net/fabricmc/loader/api/FabricLoader.java":'''package net.fabricmc.loader.api;
import java.util.*;import java.nio.file.*;
public class FabricLoader {
 public static String version="0.9.2+mc26.1.2";public static Path dir;
 public static FabricLoader getInstance(){return new FabricLoader();}
 public boolean isModLoaded(String id){return id.equals("sodium");}
 public Path getConfigDir(){return dir;}
 public Optional<Mod> getModContainer(String id){return Optional.of(new Mod());}
 public static class Mod{public Mod getMetadata(){return this;}public Mod getVersion(){return this;}public String getFriendlyString(){return version;}}
}
''',
 prefix+'SodiumClientMod.java':'''package net.caffeinemc.mods.sodium.client;import net.caffeinemc.mods.sodium.client.gui.SodiumOptions;
public class SodiumClientMod{public static SodiumOptions config;public static SodiumOptions options(){return config;}}
''',
 prefix+'services/PlatformRuntimeInformation.java':'''package net.caffeinemc.mods.sodium.client.services;import java.nio.file.*;import net.fabricmc.loader.api.FabricLoader;
public class PlatformRuntimeInformation{public static PlatformRuntimeInformation getInstance(){return new PlatformRuntimeInformation();}public Path getConfigDirectory(){return FabricLoader.dir;}}
''',
 prefix+'render/chunk/DeferMode.java':'''package net.caffeinemc.mods.sodium.client.render.chunk;public enum DeferMode{ALWAYS,ONE_FRAME,ZERO_FRAMES}''',
 prefix+'render/chunk/translucent_sorting/QuadSplittingMode.java':'''package net.caffeinemc.mods.sodium.client.render.chunk.translucent_sorting;public enum QuadSplittingMode{SAFE}''',
 'com/mojang/blaze3d/textures/FilterMode.java':'''package com.mojang.blaze3d.textures;public enum FilterMode{NEAREST,LINEAR}''',
 prefix+'gui/SodiumOptions.java':'''package net.caffeinemc.mods.sodium.client.gui;
import com.google.gson.*;import java.nio.file.*;import java.io.*;import java.lang.reflect.Modifier;import net.fabricmc.loader.api.FabricLoader;import net.caffeinemc.mods.sodium.client.render.chunk.DeferMode;
public class SodiumOptions {
 public final Performance performance=new Performance();
 public final Advanced advanced=new Advanced();private boolean readOnly;
 public static class Performance{public boolean useEntityCulling=true,useFogOcclusion=true,useBlockFaceCulling=true,animateOnlyVisibleTextures=true;public DeferMode chunkBuildDeferMode=DeferMode.ALWAYS;}
 public static class Advanced{public int cpuRenderAheadLimit=3;}
 private static final Gson GSON=new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).setPrettyPrinting().excludeFieldsWithModifiers(Modifier.PRIVATE).create();
 public static SodiumOptions loadFromDisk(){try{var p=FabricLoader.dir.resolve("sodium-options.json");if(!Files.exists(p))return new SodiumOptions();return GSON.fromJson(Files.readString(p),SodiumOptions.class);}catch(IOException e){throw new RuntimeException(e);}}
 public static void writeToDisk(SodiumOptions o)throws IOException{if(o.readOnly)throw new IOException();Files.writeString(FabricLoader.dir.resolve("sodium-options.json"),GSON.toJson(o));}
 public boolean isReadOnly(){return readOnly;}public void setReadOnly(){readOnly=true;}
}
''',
}
if args.upstream:
 for n in ('gui/SodiumOptions.java','util/FileUtil.java'):
  p=args.upstream/prefix/n
  src[prefix+n]=p.read_text(encoding='utf8')
probe=Path(__file__).with_name("Probe.java.in").read_text(encoding='utf8')
src['Probe.java']=probe
with tempfile.TemporaryDirectory(prefix="chroma-sodium-lease-") as d:
 d=Path(d); java=[]
 for n,v in src.items():
  p=d/n;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(v,encoding='utf8');java.append(str(p))
 for n in ('SodiumCompat.java','SodiumOptionLease.java'):
  java.append(str(args.root/'src/main/java/net/developer/chromavisuals/compat'/n))
 out=d/'classes';out.mkdir()
 gson=args.gson.resolve()
 subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-encoding','UTF-8','-cp',str(gson),'-d',str(out),*java],check=True)
 base=d/'fixtures';base.mkdir()
 subprocess.run(['java','-ea','-cp',f'{out}:{gson}','Probe',str(base)],check=True)
 # A separate JVM loads the actual on-disk file after capped settings were saved
 # and later released. The fixture did not recreate or edit that file at startup.
 subprocess.run(['java','-ea','-cp',f'{out}:{gson}','Probe',str(base),'cold'],check=True)
