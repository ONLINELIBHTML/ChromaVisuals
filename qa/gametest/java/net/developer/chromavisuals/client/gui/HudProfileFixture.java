package net.developer.chromavisuals.client.gui;
import java.util.Map;
public final class HudProfileFixture{
 @SuppressWarnings("unchecked") public static void show(boolean value){
  var p=LocalProfiles.capture();((Map<String,Object>)p.get("modConfig")).put("hudEnabled",value);
  var r=LocalProfiles.applySafely(p,true);if(r.error()!=null)throw new AssertionError(r.error());
 }
}