package net.fabricmc.loader.api;
import java.nio.file.Path;
public class FabricLoader {public static FabricLoader getInstance(){return new FabricLoader();} public Path getGameDir(){return Path.of(System.getProperty("cv.gameDir"));}}

