package de.funnymod.skyblock.config;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Konfiguration für das SkyBlock Modul.
 * Wird in J:\Qwen seine Sachen\FunnyMinecraftMod\...\config\funnymod-skyblock.json gespeichert
 * (bzw. im Fabric config-Ordner des Minecraft-Installationsordners).
 */
public class SkyblockConfig {

	private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir();
	private static final Path CONFIG_FILE = CONFIG_DIR.resolve("funnymod-skyblock.json");
	private static final Gson GSON = new Gson();

	// Standard: Erz-Generator ist AN
	private static boolean oreGeneratorEnabled = true;

	/**
	 * Lädt die Config von der Festplatte. Falls keine Datei existiert, werden Standardwerte verwendet.
	 */
	public static void load() {
		try {
			if (Files.exists(CONFIG_FILE)) {
				String json = Files.readString(CONFIG_FILE);
				JsonObject obj = GSON.fromJson(json, JsonObject.class);
				if (obj.has("oreGeneratorEnabled")) {
					oreGeneratorEnabled = obj.get("oreGeneratorEnabled").getAsBoolean();
				}
			}
		} catch (Exception e) {
			// Falls etwas schiefgeht, einfach Standardwerte behalten
		}
	}

	/**
	 * Speichert die aktuelle Config auf die Festplatte.
	 */
	public static void save() {
		try {
			Files.createDirectories(CONFIG_DIR);
			JsonObject obj = new JsonObject();
			obj.addProperty("oreGeneratorEnabled", oreGeneratorEnabled);
			Files.writeString(CONFIG_FILE, GSON.toJson(obj));
		} catch (Exception e) {
			// Falls Speichern fehlschlägt, ignorieren
		}
	}

	public static boolean isOreGeneratorEnabled() {
		return oreGeneratorEnabled;
	}

	public static void setOreGeneratorEnabled(boolean enabled) {
		oreGeneratorEnabled = enabled;
		save();
	}
}
