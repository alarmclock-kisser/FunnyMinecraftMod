package de.funnymod.teleport;

import de.funnymod.teleport.MultiWorld.WorldEntryParser;
import de.funnymod.teleport.MultiWorld.WorldEntryParser.Entry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit-Tests für {@link MultiWorld.WorldEntryParser}.
 *
 * Der Parser ist bewusst von Minecraft-getrennt (keine MC-Klassen), damit er
 * ohne laufendes MC/Server lauffähig ist.
 */
class MultiWorldParserTest {

    // ── parse() ──────────────────────────────────────────────────────────────

    @Test
    void parse_emptyProperties_returnsEmptyList() {
        Properties props = new Properties();
        List<Entry> entries = WorldEntryParser.parse(props);
        assertTrue(entries.isEmpty(), "Leere Properties sollten keine Einträge liefern");
    }

    @Test
    void parse_singleWorld_returnsOneEntry() {
        Properties props = new Properties();
        props.setProperty("level1-name", "Skylands+Lore");

        List<Entry> entries = WorldEntryParser.parse(props);

        assertEquals(1, entries.size());
        assertEquals(1, entries.get(0).index());
        assertEquals("Skylands+Lore", entries.get(0).name());
        assertNull(entries.get(0).type(), "type ist optional");
        assertNull(entries.get(0).seed(), "seed ist optional");
    }

    @Test
    void parse_multipleWorlds_returnsAllInOrder() {
        Properties props = new Properties();
        props.setProperty("level1-name", "Welt1");
        props.setProperty("level2-name", "Welt2");
        props.setProperty("level3-name", "Welt3");

        List<Entry> entries = WorldEntryParser.parse(props);

        assertEquals(3, entries.size());
        assertEquals("Welt1", entries.get(0).name());
        assertEquals("Welt2", entries.get(1).name());
        assertEquals("Welt3", entries.get(2).name());
    }

    @Test
    void parse_skipsBlankEntries() {
        Properties props = new Properties();
        props.setProperty("level1-name", "Welt1");
        props.setProperty("level2-name", "   ");  // nur Whitespace
        props.setProperty("level3-name", "Welt3");

        List<Entry> entries = WorldEntryParser.parse(props);

        assertEquals(2, entries.size());
        assertEquals("Welt1", entries.get(0).name());
        assertEquals("Welt3", entries.get(1).name());
    }

    @Test
    void parse_skipsNullEntries() {
        Properties props = new Properties();
        props.setProperty("level1-name", "Welt1");
        // level2-name fehlt komplett
        props.setProperty("level3-name", "Welt3");

        List<Entry> entries = WorldEntryParser.parse(props);

        assertEquals(2, entries.size());
        assertEquals("Welt1", entries.get(0).name());
        assertEquals("Welt3", entries.get(1).name());
    }

    @Test
    void parse_withTypeAndSeed_capturesThem() {
        Properties props = new Properties();
        props.setProperty("level1-name", "Skylands");
        props.setProperty("level1-type", "minecraft:level1_type");
        props.setProperty("level1-seed", "123456789");

        List<Entry> entries = WorldEntryParser.parse(props);

        assertEquals(1, entries.size());
        Entry e = entries.get(0);
        assertEquals("Skylands", e.name());
        assertEquals("minecraft:level1_type", e.type());
        assertEquals("123456789", e.seed());
    }

    @Test
    void parse_maxEntries_cappedAt20() {
        Properties props = new Properties();
        // 25 Einträge einfügen, nur 20 sollten gelesen werden
        for (int i = 1; i <= 25; i++) {
            props.setProperty("level" + i + "-name", "Welt" + i);
        }

        List<Entry> entries = WorldEntryParser.parse(props);

        assertEquals(20, entries.size(), "Maximal 20 Einträge (level1 bis level20)");
        assertEquals("Welt20", entries.get(19).name());
    }

    @Test
    void parse_trimsWhitespace() {
        Properties props = new Properties();
        props.setProperty("level1-name", "  Mein Welt  ");

        List<Entry> entries = WorldEntryParser.parse(props);

        assertEquals(1, entries.size());
        assertEquals("Mein Welt", entries.get(0).name(), "Name sollte getrimmt werden");
    }

    @Test
    void parse_fromPropertiesFile_loadsCorrectly(@TempDir Path tmpDir) throws IOException {
        Path propsFile = tmpDir.resolve("server.properties");
        Files.writeString(propsFile, """
                # Minecraft server properties
                level1-name=Skylands+Lore
                level1-type=default
                level1-seed=98765
                level2-name=Second-Skyland-Sparse
                level3-name=
                level4-name=
                """);

        Properties props = new Properties();
        try (Reader r = Files.newBufferedReader(propsFile)) {
            props.load(r);
        }

        List<Entry> entries = WorldEntryParser.parse(props);

        assertEquals(2, entries.size(), "Leere Einträge (level3, level4) sollten übersprungen werden");
        assertEquals("Skylands+Lore", entries.get(0).name());
        assertEquals("Second-Skyland-Sparse", entries.get(1).name());
    }

    // ── resolveDir() ─────────────────────────────────────────────────────────

    @Test
    void resolveDir_absolutePathWithLevelDat_returnsPath(@TempDir Path tmpDir) throws IOException {
        Path worldDir = tmpDir.resolve("MyWorld");
        Files.createDirectories(worldDir);
        Files.writeString(worldDir.resolve("level.dat"), "fake");

        Entry entry = new Entry(1, worldDir.toString());
        Path result = WorldEntryParser.resolveDir(tmpDir, entry);

        assertNotNull(result);
        assertEquals(worldDir, result);
    }

    @Test
    void hasSavedChunks_rejectsLevelDatWithoutRegionFiles(@TempDir Path worldDir) throws IOException {
        Files.writeString(worldDir.resolve("level.dat"), "fake");
        Files.createDirectories(worldDir.resolve("dimensions/minecraft/overworld"));

        assertFalse(WorldEntryParser.hasSavedChunks(worldDir));
    }

    @Test
    void hasSavedChunks_acceptsOverworldRegionFile(@TempDir Path worldDir) throws IOException {
        Path regionDir = Files.createDirectories(worldDir.resolve("region"));
        Files.writeString(regionDir.resolve("r.0.0.mca"), "fake");

        assertTrue(WorldEntryParser.hasSavedChunks(worldDir));
    }

    @Test
    void hasSavedChunks_acceptsDimensionRegionFile(@TempDir Path worldDir) throws IOException {
        Path regionDir = Files.createDirectories(worldDir.resolve("dimensions/minecraft/overworld/region"));
        Files.writeString(regionDir.resolve("r.0.0.mca"), "fake");

        assertTrue(WorldEntryParser.hasSavedChunks(worldDir));
    }

    @Test
    void hasSavedChunks_ignoresOldFunnyModRuntimeDimensionCache(@TempDir Path worldDir) throws IOException {
        Path staleCache = Files.createDirectories(worldDir.resolve(
                "dimensions/funnymod/multiworld_second_skyland_sparse/region"));
        Files.writeString(staleCache.resolve("r.0.0.mca"), "generated with wrong path");

        assertFalse(WorldEntryParser.hasSavedChunks(worldDir));
    }

    @Test
    void resolveDir_relativePathWithLevelDat_returnsPath(@TempDir Path tmpDir) throws IOException {
        Path baseDir = tmpDir.resolve("server");
        Path worldDir = baseDir.resolve("Welt2");
        Files.createDirectories(worldDir);
        Files.writeString(worldDir.resolve("level.dat"), "fake");

        Entry entry = new Entry(1, "Welt2");
        Path result = WorldEntryParser.resolveDir(baseDir, entry);

        assertNotNull(result);
        assertEquals(worldDir, result);
    }

    @Test
    void resolveDir_absolutePathWithoutLevelDat_stillReturnsPath(@TempDir Path tmpDir) throws IOException {
        Path worldDir = tmpDir.resolve("NoLevelDat");
        Files.createDirectories(worldDir);
        // kein level.dat!

        Entry entry = new Entry(1, worldDir.toString());
        Path result = WorldEntryParser.resolveDir(tmpDir, entry);

        assertNotNull(result, "Absoluter Pfad ohne level.dat sollte trotzdem zurückgegeben werden");
        assertEquals(worldDir, result);
    }

    @Test
    void resolveDir_nonExistentPath_returnsNull(@TempDir Path tmpDir) {
        Entry entry = new Entry(1, "/definitely/does/not/exist");
        Path result = WorldEntryParser.resolveDir(tmpDir, entry);

        assertNull(result, "Nicht-existenter Pfad sollte null liefern");
    }

    @Test
    void resolveDir_relativeNotFound_returnsNull(@TempDir Path tmpDir) throws IOException {
        Path baseDir = tmpDir.resolve("server");
        Files.createDirectories(baseDir);

        Entry entry = new Entry(1, "GhostWorld");
        Path result = WorldEntryParser.resolveDir(baseDir, entry);

        assertNull(result, "Relativer Pfad, der nicht existiert, sollte null liefern");
    }

    @Test
    void resolveDir_windowsPath_backslashes(@TempDir Path tmpDir) throws IOException {
        // Auf Windows: Pfad mit Backslashes
        Path worldDir = tmpDir.resolve("Skylands");
        Files.createDirectories(worldDir);
        Files.writeString(worldDir.resolve("level.dat"), "fake");

        String pathStr = worldDir.toString().replace('/', '\\');
        Entry entry = new Entry(1, pathStr);
        Path result = WorldEntryParser.resolveDir(tmpDir, entry);

        assertNotNull(result, "Windows-Pfad sollte erkannt werden");
    }

    @Test
    void resolveDir_windowsPath_driveLetter(@TempDir Path tmpDir) throws IOException {
        // Windows-Test: wir erstellen einen echten Pfad auf dem aktuellen Laufwerk
        Path worldDir = tmpDir.resolve("TestWelt");
        Files.createDirectories(worldDir);
        Files.writeString(worldDir.resolve("level.dat"), "fake");

        Entry entry = new Entry(1, worldDir.toString());
        Path result = WorldEntryParser.resolveDir(tmpDir, entry);

        assertNotNull(result, "Existierender Pfad sollte erkannt werden");
        assertTrue(Files.isDirectory(result), "Ergebnis sollte ein Verzeichnis sein");
    }

    // ── Entry-Record ─────────────────────────────────────────────────────────

    @Test
    void entry_twoArgConstructor_setsTypeAndSeedToNull() {
        Entry e = new Entry(5, "TestWelt");
        assertEquals(5, e.index());
        assertEquals("TestWelt", e.name());
        assertNull(e.type());
        assertNull(e.seed());
    }

    @Test
    void entry_fourArgConstructor_setsAllFields() {
        Entry e = new Entry(3, "Welt3", "default", "42");
        assertEquals(3, e.index());
        assertEquals("Welt3", e.name());
        assertEquals("default", e.type());
        assertEquals("42", e.seed());
    }

    // ── Integration: parse + resolveDir kombiniert ───────────────────────────

    @Test
    void parseAndResolve_combinedFlow(@TempDir Path tmpDir) throws IOException {
        // Simuliere eine realistische server.properties
        Path baseDir = tmpDir.resolve("saves");
        Files.createDirectories(baseDir);

        Path world1 = baseDir.resolve("WeltAlpha");
        Files.createDirectories(world1);
        Files.writeString(world1.resolve("level.dat"), "fake");

        Path world2 = tmpDir.resolve("ExternWelt");
        Files.createDirectories(world2);
        Files.writeString(world2.resolve("level.dat"), "fake");

        Properties props = new Properties();
        props.setProperty("level1-name", "WeltAlpha");
        props.setProperty("level2-name", world2.toString());

        List<Entry> entries = WorldEntryParser.parse(props);
        assertEquals(2, entries.size());

        Path resolved1 = WorldEntryParser.resolveDir(baseDir, entries.get(0));
        Path resolved2 = WorldEntryParser.resolveDir(baseDir, entries.get(1));

        assertNotNull(resolved1, "Relativer Pfad sollte aufgelöst werden");
        assertEquals(world1, resolved1);
        assertNotNull(resolved2, "Absoluter Pfad sollte aufgelöst werden");
        assertEquals(world2, resolved2);
    }
}
