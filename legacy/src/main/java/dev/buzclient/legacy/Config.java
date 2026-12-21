package dev.buzclient.legacy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/** Impostazioni salvate in config/buzclient-1.8.9.json. */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Posizione di un elemento: frazione dello schermo, così resta al suo posto cambiando finestra o scala. */
	public static final class Element {
		public boolean enabled = true;
		public float x;
		public float y;

		Element(float x, float y) {
			this.x = x;
			this.y = y;
		}
	}

	public Map<String, Element> elements = new LinkedHashMap<>();
	public boolean sprintToggled;
	public boolean zoomEnabled = true;
	/** Cosmetici ed emote condivisi con gli altri giocatori BuzClient (BuzClient Sync). */
	public boolean shareLooks = true;
	/** Gli amici vedono il server in cui giochi. */
	public boolean shareServer = true;
	public boolean discordActivity = true;

	// ---- PvP
	/** Illumina tutto, come la Visione notturna. */
	public boolean fullbright;
	/** Animazioni 1.7: la spada parata, il cibo e l'arco si muovono con il colpo. */
	public boolean animations17 = true;
	/** Colore del lampo quando un'entità viene colpita (ARGB); quello di Minecraft è rosso al 30%. */
	public int hitColor = 0x4DFF0000;
	/** Mirino: 0 quello di Minecraft, 1 croce, 2 punto, 3 croce con punto, 4 cerchio. */
	public int crosshair;
	public int crosshairColor = 0xFFFFFFFF;
	/** Particelle dei colpi critici e incantati: 0 nessuna, 1 normali, 2 doppie, 4 quadruple. */
	public int hitParticles = 1;

	// ---- prestazioni
	/** Le entità che non sono giocatori più lontane di così non si disegnano; 0 = tutte. */
	public int entityDistance = 64;

	private static File file() {
		return FabricLoader.getInstance().getConfigDir().resolve("buzclient-1.8.9.json").toFile();
	}

	public static Config load() {
		Config c = null;
		File f = file();
		if (f.exists()) {
			try (Reader r = new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8)) {
				c = GSON.fromJson(r, Config.class);
			} catch (Exception e) {
				BuzLegacy.LOG.warn("[BuzClient] configurazione illeggibile, riparto da zero", e);
			}
		}
		if (c == null) {
			c = new Config();
		}
		if (c.elements == null) {
			c.elements = new LinkedHashMap<>();
		}
		c.defaults();
		return c;
	}

	private void defaults() {
		put("fps", 0.005f, 0.01f);
		put("cps", 0.005f, 0.09f);
		put("keystrokes", 0.005f, 0.17f);
		put("armor", 1f, 0.5f);
		put("potions", 1f, 0.01f);
		put("togglesprint", 0.005f, 1f);
		put("zoom", -1, -1);
		put("ping", 0.005f, 0.5f);
		put("coords", 0.005f, 0.56f);
		put("combo", 0.5f, 0.62f);
		put("reach", 0.5f, 0.68f);
	}

	private void put(String id, float x, float y) {
		if (!elements.containsKey(id)) {
			elements.put(id, new Element(x, y));
		}
	}

	public Element element(String id) {
		return elements.get(id);
	}

	public boolean enabled(String id) {
		Element e = elements.get(id);
		return e != null && e.enabled;
	}

	public void save() {
		File f = file();
		try {
			f.getParentFile().mkdirs();
			File tmp = new File(f.getPath() + ".tmp");
			try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) {
				GSON.toJson(this, w);
			}
			if (!tmp.renameTo(f)) {
				f.delete();
				tmp.renameTo(f);
			}
		} catch (Exception e) {
			BuzLegacy.LOG.warn("[BuzClient] impossibile salvare la configurazione", e);
		}
	}
}
