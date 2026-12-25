package net.developer.chromavisuals.module.visuals;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

public final class InventoryPhotoChecks {
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static InventoryPhotoLoader.Result waitFor(InventoryPhotoLoader loader, Path root) throws Exception {
        long end=System.nanoTime()+8_000_000_000L;
        while (System.nanoTime()-end<0) {
            InventoryPhotoLoader.Result result=loader.take();
            if (result != null) return result;
            loader.request(root);
            Thread.sleep(10);
        }
        throw new AssertionError("Worker did not complete");
    }

    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("chromavisuals-photo-check");
        Path root=dir.resolve("backgrounds");
        Files.createDirectories(root);
        try (var loader=new InventoryPhotoLoader()) {
            BufferedImage source = new BufferedImage(2048,1024,BufferedImage.TYPE_INT_RGB);
            try { ImageIO.write(source,"png",root.resolve("large.png").toFile()); } finally { source.flush(); }
            BufferedImage small = new BufferedImage(10,20,BufferedImage.TYPE_INT_RGB);
            try { ImageIO.write(small,"png",root.resolve("small.png").toFile()); } finally { small.flush(); }
            loader.select("large.png");
            var large=waitFor(loader,root);
            require(large.state()==InventoryPhotoLoader.State.READY && large.width()==512 && large.height()==256
                    && large.pixels().length==512*256, "bounded downsample");
            loader.select("small.png");
            var tiny=waitFor(loader,root);
            require(tiny.width()==10 && tiny.height()==20,"native size for small input");

            loader.select("large.png");
            loader.request(root);
            loader.select("small.png"); // invalidate even if the older job has finished
            long gen=loader.generation();
            var current=waitFor(loader,root);
            require(current.generation()==gen && current.width()==10 && current.height()==20, "obsolete result discarded");

            Files.writeString(root.resolve("invalid.png"),"not an image");
            loader.select("invalid.png");
            var bad=waitFor(loader,root);
            require(bad.state()==InventoryPhotoLoader.State.ERROR && bad.pixels()==null,"invalid image falls back");
            loader.select("../outside.png");
            var outside=waitFor(loader,root);
            require(outside.state()==InventoryPhotoLoader.State.ERROR && outside.permanent(),"folder traversal rejected");
            loader.select("");
            require(loader.take()==null,"disable clears pending pixels");
        } finally {
            try (var paths=Files.walk(dir)) {
                for (Path p:paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
        System.out.println("InventoryPhotoChecks: PASS");
    }
}
