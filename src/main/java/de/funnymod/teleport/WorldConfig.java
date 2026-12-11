package de.funnymod.teleport;

import de.funnymod.FunnyMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Konfiguration für mehrere Welten. Liest level-name, level1-name, level2-name, etc.
 * aus einer properties-Datei im Konfigurationsordner des Mods.
 */
public class WorldConfig {
    private static final Path CONFIG_FILE = FabricLoader.getInstance().getConfigDir().resolve("funnymod-worlds.properties");
    private static final Map<String, String> WORLDS = new LinkedHashMap<>();

    static {
        load();
    }

    /**
     * Lädt die Welten-Konfiguration aus der properties-Datei.
     */
    private static void load() {
        if (!Files.exists(CONFIG_FILE)) {
            // Standard-Konfiguration erstellen
            save();
            return;
        }

        try (Reader reader = Files.newBufferedReader(CONFIG_FILE)) {
            Properties props = new Properties();
            props.load(reader);

            // Hauptwelt (level-name)
            String mainWorld = props.getProperty("level-name");
            if (mainWorld != null && !mainWorld.isBlank()) {
                WORLDS.put("0", mainWorld);
            }

            // Zusätzliche Welten (level1-name, level2-name, etc.)
            for (int i = 1; i <= 20; i++) {
                String world = props.getProperty("level" + i + "-name");
                if (world != null && !world.isBlank()) {
                    WORLDS.put(String.valueOf(i), world);
                }
            }

            FunnyMod.LOGGER.info("Geladen: {} Welt(en) konfiguriert: {}", WORLDS.size(), WORLDS);
        } catch (IOException e) {
            FunnyMod.LOGGER.error("Fehler beim Laden der Welt-Konfiguration: {}", e.getMessage());
        }
    }

    /**
     * Speichert die aktuelle Konfiguration.
     */
    public static void save() {
        try (Writer writer = Files.newBufferedWriter(CONFIG_FILE)) {
            Properties props = new Properties();
            for (Map.Entry<String, String> entry : WORLDS.entrySet()) {
                if (entry.getKey().equals("0")) {
                    props.setProperty("level-name", entry.getValue());
                } else {
                    props.setProperty("level" + entry.getKey() + "-name", entry.getValue());
                }
            }
            props.store(writer, "FunnyMod World Configuration\n" +
                    "Define additional worlds with level1-name, level2-name, etc.");
            FunnyMod.LOGGER.info("Welt-Konfiguration gespeichert: {}", CONFIG_FILE);
        } catch (IOException e) {
            FunnyMod.LOGGER.error("Fehler beim Speichern der Welt-Konfiguration: {}", e.getMessage());
        }
    }

    /**
     * Gibt eine Liste aller konfigurierten Welten zurück.
     */
    public static List<String> getWorldNames() {
        return new ArrayList<>(WORLDS.values());
    }

    /**
     * Fügt eine neue Welt hinzu.
     */
    public static void addWorld(String worldName) {
        // Finde die nächste freie Nummer
        int nextIndex = WORLDS.size();
        WORLDS.put(String.valueOf(nextIndex), worldName);
        save();
    }

    /**
     * Entfernt eine Welt aus der Konfiguration.
     */
    public static void removeWorld(String worldName) {
        WORLDS.entrySet().removeIf(entry -> entry.getValue().equals(worldName));
        save();
    }
}