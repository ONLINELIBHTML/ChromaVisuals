package net.developer.chromavisuals.notepad;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.developer.chromavisuals.config.SafeJsonFile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Игровой блокнот: заметки, список дел, сохранённые места и история смертей.
 * Хранится в config/chromavisuals/notepad.json.
 */
public final class Notepad {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM HH:mm", Locale.ROOT);
    private static final int MAX_DEATHS = 200;

    public static final class Note {
        public String text = "";
        public String time = "";
        public boolean pinned;
    }

    public static final class Todo {
        public String text = "";
        public boolean done;
    }

    public static final class Place {
        public String name = "";
        public int x;
        public int y;
        public int z;
        public String dimension = "";
        public String world = "";
    }

    public static final class Death {
        public String time = "";
        public int x;
        public int y;
        public int z;
        public String dimension = "";
        public String cause = "";
        public String world = "";
        public int level;
    }

    private static final class Data {
        List<Note> notes = new ArrayList<>();
        List<Todo> todos = new ArrayList<>();
        List<Place> places = new ArrayList<>();
        List<Death> deaths = new ArrayList<>();
    }

    private static Data data;

    private Notepad() {
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("chromavisuals").resolve("notepad.json");
    }

    private static Data data() {
        if (data == null) {
            Data loaded = SafeJsonFile.load(file(), text -> GSON.fromJson(text, Data.class));
            data = loaded != null ? loaded : new Data();
            if (data.notes == null) {
                data.notes = new ArrayList<>();
            }
            if (data.todos == null) {
                data.todos = new ArrayList<>();
            }
            if (data.places == null) {
                data.places = new ArrayList<>();
            }
            if (data.deaths == null) {
                data.deaths = new ArrayList<>();
            }
        }
        return data;
    }

    public static void save() {
        if (data != null) {
            SafeJsonFile.write(file(), GSON.toJson(data));
        }
    }

    public static List<Note> notes() {
        return data().notes;
    }

    public static List<Todo> todos() {
        return data().todos;
    }

    public static List<Place> places() {
        return data().places;
    }

    public static List<Death> deaths() {
        return data().deaths;
    }

    public static String now() {
        return LocalDateTime.now().format(TIME);
    }

    /** Имя мира или сервера, чтобы потом было понятно, где это было. */
    public static String worldName() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCurrentServer() != null) {
            return mc.getCurrentServer().ip;
        }
        if (mc.getSingleplayerServer() != null) {
            return mc.getSingleplayerServer().getWorldData().getLevelName();
        }
        return "";
    }

    public static String shortDimension(String dim) {
        if (dim == null) {
            return "";
        }
        if (dim.endsWith("the_nether")) {
            return net.developer.chromavisuals.Translations.ui("Nether");
        }
        if (dim.endsWith("the_end")) {
            return net.developer.chromavisuals.Translations.ui("End");
        }
        if (dim.endsWith("overworld")) {
            return net.developer.chromavisuals.Translations.ui("Overworld");
        }
        int i = dim.indexOf(':');
        return i >= 0 ? dim.substring(i + 1) : dim;
    }

    public static void addNote(String text) {
        Note n = new Note();
        n.text = text;
        n.time = now();
        data().notes.add(0, n);
        save();
    }

    public static void addTodo(String text) {
        Todo t = new Todo();
        t.text = text;
        data().todos.add(t);
        save();
    }

    public static void addPlace(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        Place p = new Place();
        p.name = name.isBlank() ? "Place " + (data().places.size() + 1) : name;
        p.x = mc.player.getBlockX();
        p.y = mc.player.getBlockY();
        p.z = mc.player.getBlockZ();
        p.dimension = mc.level.dimension().identifier().toString();
        p.world = worldName();
        data().places.add(0, p);
        save();
    }

    /** Вызывается трекером смертей в момент смерти. */
    public static void logDeath(double x, double y, double z, String dimension, String cause, int level) {
        Death d = new Death();
        d.time = now();
        d.x = (int) Math.floor(x);
        d.y = (int) Math.floor(y);
        d.z = (int) Math.floor(z);
        d.dimension = dimension;
        d.cause = cause == null ? "" : cause;
        d.world = worldName();
        d.level = level;
        List<Death> list = data().deaths;
        list.add(0, d);
        while (list.size() > MAX_DEATHS) {
            list.remove(list.size() - 1);
        }
        save();
    }
}
