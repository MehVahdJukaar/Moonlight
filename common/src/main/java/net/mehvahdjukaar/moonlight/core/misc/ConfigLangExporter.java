package net.mehvahdjukaar.moonlight.core.misc;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.mehvahdjukaar.moonlight.api.platform.PlatHelper;
import net.mehvahdjukaar.moonlight.api.platform.configs.ConfigBuilder;
import net.mehvahdjukaar.moonlight.core.Moonlight;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

// A hack that allows us to automatically keep en_us config lang entries up to date when booting
public class ConfigLangExporter {

    public static final Set<String> BUILTIN_NAMES = Set.of(
            ConfigBuilder.FEATURE_TOGGLE_NAME, "min", "max", "x", "y", "z");

    private static final String ENABLED_PROPERTY = "moonlight.langExport";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final boolean ENABLED = Boolean.parseBoolean(System.getProperty(ENABLED_PROPERTY, "true"));
    private static final Set<String> OPTED_OUT = new HashSet<>();
    private static final Map<String, Set<String>> KNOWN_KEYS = new HashMap<>();
    private static final Set<String> PRUNED = new HashSet<>();

    /**
     * call this in your mod init if you don't want moonlight writing config lang keys into your en_us.json in dev
     */
    public static void disableFor(String modId) {
        OPTED_OUT.add(modId);
    }

    public static void exportInDev(String modId, Map<String, String> translations, Map<String, String> alreadyTranslated) {
        if (isDisabled(modId)) {
            return;
        }
        KNOWN_KEYS.computeIfAbsent(modId, k -> new HashSet<>()).addAll(translations.keySet());

        editLangFile(modId, json -> {
            int changed = 0;
            for (var e : translations.entrySet()) {
                String key = e.getKey();
                if (alreadyTranslated.containsKey(key)) continue;
                JsonElement old = json.get(key);
                //names can be hand edited. descriptions always follow comment
                if (old != null && (!key.endsWith(".description") || old.getAsString().equals(e.getValue()))) {
                    continue;
                }
                //  if (json.has(key)) continue;
                json.addProperty(key, e.getValue());
                changed++;
            }
            return changed;
        });
    }


    public static void pruneInDev(String modId) {
        Set<String> known = KNOWN_KEYS.get(modId);
        if (!PlatHelper.getPlatform().isForge() || isDisabled(modId) || known == null || !PRUNED.add(modId)) {
            return;
        }
        String prefix = modId + ".configuration.";

        editLangFile(modId, json -> {
            List<String> unused = json.keySet().stream()
                    .filter(k -> k.startsWith(prefix) && !known.contains(k))
                    //these are used by neoforge screen
                    .filter(k -> !k.startsWith(prefix + "section.") && !k.endsWith(".title") && !k.endsWith(".tooltip"))
                    .toList();
            unused.forEach(json::remove);
            return unused.size();
        });
    }


    private static boolean isDisabled(String modId) {
        return !ENABLED || OPTED_OUT.contains(modId) || !PlatHelper.isDev();
    }

    private static void editLangFile(String modId, ToIntFunction<JsonObject> edit) {
        try {
            Path langFile = findLangFile(modId);
            if (langFile == null) {
                return;
            }
            JsonObject json = new JsonObject();
            if (Files.exists(langFile)) {
                try (BufferedReader reader = Files.newBufferedReader(langFile, StandardCharsets.UTF_8)) {
                    json = GsonHelper.parse(reader);
                }
            }
            int changed = edit.applyAsInt(json);
            if (changed == 0) return;
            Files.createDirectories(langFile.getParent());
            Files.writeString(langFile, GSON.toJson(json) + "\n", StandardCharsets.UTF_8);
            Moonlight.LOGGER.info("Changed {} config lang entries in {}", changed, langFile);
        } catch (Exception e) {
            Moonlight.LOGGER.warn("Failed to export config lang keys for mod {}", modId, e);
        }
    }

    @Nullable
    private static Path findLangFile(String modId) {
        String langPath = "assets/" + modId + "/lang/en_us.json";
        Path root = classpathRoot(langPath);
        if (root == null) root = classpathRoot("assets/" + modId);
        if (root == null) return null;

        Path buildDir = root;
        while (buildDir != null && !isBuildDirName(buildDir.getFileName().toString())) {
            buildDir = buildDir.getParent();
        }
        if (buildDir == null || buildDir.getParent() == null) return null;
        Path module = buildDir.getParent();

        List<Path> candidates = new ArrayList<>();
        candidates.add(module.resolve("src/main/resources"));
        Path parent = module.getParent();
        if (parent != null && Files.isDirectory(parent)) {
            try (Stream<Path> siblings = Files.list(parent)) {
                siblings.filter(Files::isDirectory)
                        .map(s -> s.resolve("src/main/resources"))
                        .forEach(candidates::add);
            } catch (Exception ignored) {
            }
        }
        for (Path c : candidates) {
            if (Files.exists(c.resolve(langPath))) {
                return c.resolve(langPath);
            }
        }
        Path ownResources = candidates.getFirst();
        return Files.isDirectory(ownResources) ? ownResources.resolve(langPath) : null;
    }

    private static boolean isBuildDirName(String name) {
        return name.equals("build") || name.equals("out");
    }

    @Nullable
    private static Path classpathRoot(String resource) {
        URL url = ConfigLangExporter.class.getClassLoader().getResource(resource);
        if (url == null || !"file".equals(url.getProtocol())) return null;
        try {
            Path path = Paths.get(url.toURI());
            int segments = resource.split("/").length;
            for (int i = 0; i < segments && path != null; i++) {
                path = path.getParent();
            }
            return path;
        } catch (Exception e) {
            return null;
        }
    }
}
