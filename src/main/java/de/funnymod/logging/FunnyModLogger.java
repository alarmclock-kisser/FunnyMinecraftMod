package de.funnymod.logging;

import de.funnymod.FunnyMod;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Erweiterter Logger für FunnyMinecraftMod.
 * Schreibt in eine separate Datei unter %appdata%/.minecraft/logs/FunnyMinecraftMod/
 */
public class FunnyModLogger {
    
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final Logger CONSOLE_LOG = LoggerFactory.getLogger("FunnyMod");
    private static final boolean VERBOSE_CHUNK_LOGGING = Boolean.getBoolean("funnymod.verboseChunkLogging");
    
    private static PrintWriter fileLogger;
    private static File logFile;
    private static boolean initialized = false;
    
    /**
     * Initialisiert den Logger. Erstellt das Log-Verzeichnis und die Datei.
     * Sollte beim Mod-Start aufgerufen werden.
     */
    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        
        try {
            // Log-Verzeichnis erstellen
            String appdata = System.getenv("APPDATA");
            if (appdata == null) {
                CONSOLE_LOG.warn("APPDATA Umgebungsvariable nicht gefunden - File-Logging deaktiviert");
                initialized = true;
                return;
            }
            
            File logDir = new File(appdata, ".minecraft/logs/FunnyMinecraftMod");
            
            // Verzeichnis erstellen, falls nicht vorhanden
            if (!logDir.exists()) {
                boolean created = logDir.mkdirs();
                if (created) {
                    CONSOLE_LOG.info("Log-Verzeichnis erstellt: {}", logDir.getAbsolutePath());
                } else {
                    CONSOLE_LOG.error("Konnte Log-Verzeichnis nicht erstellen: {}", logDir.getAbsolutePath());
                    initialized = true;
                    return;
                }
            } else if (!logDir.isDirectory()) {
                CONSOLE_LOG.error("Log-Pfad ist kein Verzeichnis: {}", logDir.getAbsolutePath());
                initialized = true;
                return;
            }
            
            // Alte Logs aufräumen (max. 10 behalten)
            cleanupOldLogs(logDir);
            
            // Log-Datei mit Zeitstempel erstellen
            String fileName = "FunnyMinecraftMod_" + 
                    LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".txt";
            logFile = new File(logDir, fileName);
            
            // Logger initialisieren
            fileLogger = new PrintWriter(new FileWriter(logFile, true), true);
            
            // Header schreiben
            log("=== FunnyMinecraftMod Log gestartet ===");
            log("Zeit: " + LocalDateTime.now().format(TIMESTAMP_FORMAT));
            log("Version: " + FunnyMod.class.getPackage().getImplementationVersion());
            log("Java: " + System.getProperty("java.version"));
            log("OS: " + System.getProperty("os.name") + " " + System.getProperty("os.version"));
            log("=========================================");
            
            CONSOLE_LOG.info("FunnyMod File-Logging aktiviert: {}", logFile.getAbsolutePath());
            initialized = true;
            
            // Shutdown-Hook für sauberes Beenden
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                log("=== FunnyMinecraftMod Log beendet ===");
                log("Zeit: " + LocalDateTime.now().format(TIMESTAMP_FORMAT));
                close();
            }));
            
        } catch (Exception e) {
            CONSOLE_LOG.error("Fehler beim Initialisieren des File-Loggers", e);
            e.printStackTrace();
        }
    }
    
    /**
     * Löscht alte Log-Dateien, damit nicht die Festplatte vollläuft.
     * Behält nur die letzten 32 Logs.
     */
    private static void cleanupOldLogs(File logDir) {
        try {
            File[] logFiles = logDir.listFiles((dir, name) -> 
                name.startsWith("FunnyMinecraftMod_") && name.endsWith(".txt"));
            
            if (logFiles == null || logFiles.length <= 32) {
                return; // Nichts zu tun
            }
            
            // Nach Änderungszeit sortieren (neueste zuerst)
            java.util.Arrays.sort(logFiles, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            
            // Lösche alle außer den neuesten 32
            int deleted = 0;
            for (int i = 32; i < logFiles.length; i++) {
                if (logFiles[i].delete()) {
                    CONSOLE_LOG.debug("Altes Log gelöscht: {}", logFiles[i].getName());
                    deleted++;
                }
            }
            
            if (deleted > 0) {
                CONSOLE_LOG.info("Log-Bereinigung: {} alte Logs gelöscht (max. 32 behalten)", deleted);
            }
                
        } catch (Exception e) {
            CONSOLE_LOG.warn("Fehler beim Aufräumen alter Logs: {}", e.getMessage());
        }
    }
    
    /**
     * Schreibt eine Log-Nachricht in die Datei.
     */
    public static void log(String message) {
        if (fileLogger == null) {
            return;
        }
        
        String timestamp = LocalDateTime.now().format(TIMESTAMP_FORMAT);
        String line = "[" + timestamp + "] " + message;
        
        // In Datei schreiben
        fileLogger.println(line);
        fileLogger.flush();
        
        // Auch in Konsole schreiben (für Debugging)
        CONSOLE_LOG.info(message);
    }
    
    /**
     * Schreibt eine Error-Nachricht.
     */
    public static void error(String message) {
        log("[ERROR] " + message);
        CONSOLE_LOG.error(message);
    }
    
    /**
     * Schreibt eine Warning-Nachricht.
     */
    public static void warn(String message) {
        log("[WARN] " + message);
        CONSOLE_LOG.warn(message);
    }
    
    /**
     * Schreibt eine Debug-Nachricht (nur in Datei, nicht in Konsole).
     */
    public static void debug(String message) {
        if (fileLogger == null || !VERBOSE_CHUNK_LOGGING) {
            return;
        }
        
        String timestamp = LocalDateTime.now().format(TIMESTAMP_FORMAT);
        String line = "[" + timestamp + "] [DEBUG] " + message;
        
        fileLogger.println(line);
        fileLogger.flush();
    }
    
    /**
     * Schreibt einen Thread-Separator.
     */
    public static void thread(String threadName) {
        debug("=== Thread: " + threadName + " ===");
    }
    
    /**
     * Loggt World-Generation Informationen.
     */
    public static void logWorldGen(String worldType, String message) {
        log("[WorldGen:" + worldType + "] " + message);
    }
    
    /**
     * Loggt Chunk-Loading Informationen.
     */
    public static void logChunkLoad(String worldType, int chunkX, int chunkZ, String message) {
        if (!VERBOSE_CHUNK_LOGGING && (worldType == null || !worldType.endsWith("_RENDER"))) return;
        log("[ChunkLoad:" + worldType + "] Chunk (" + chunkX + "," + chunkZ + "): " + message);
    }
    
    /**
     * Loggt Player-Position Informationen.
     */
    public static void logPlayer(ServerPlayer player, String message) {
        String pos = String.format("Pos(%.1f, %.1f, %.1f)", 
            player.getX(), player.getY(), player.getZ());
        log("[Player:" + player.getName().getString() + "] " + pos + " - " + message);
    }
    
    /**
     * Loggt eine Exception mit Stacktrace.
     */
    public static void logException(String message, Throwable throwable) {
        log("[EXCEPTION] " + message);
        if (fileLogger != null) {
            throwable.printStackTrace(fileLogger);
            fileLogger.flush();
        }
        CONSOLE_LOG.error(message, throwable);
    }
    
    /**
     * Schließt den Logger.
     */
    public static synchronized void close() {
        if (fileLogger != null) {
            fileLogger.close();
            fileLogger = null;
        }
    }
    
    /**
     * Gibt den Pfad zur aktuellen Log-Datei zurück.
     */
    public static String getLogFilepath() {
        return logFile != null ? logFile.getAbsolutePath() : null;
    }
    
    /**
     * Prüft, ob der Logger initialisiert ist.
     */
    public static boolean isInitialized() {
        return initialized;
    }
}
