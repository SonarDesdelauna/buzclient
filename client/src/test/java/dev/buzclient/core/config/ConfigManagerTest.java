package dev.buzclient.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.buzclient.core.module.Category;
import dev.buzclient.core.module.Module;
import dev.buzclient.core.module.ModuleManager;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.NumberSetting;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigManagerTest {
	static final class TestModule extends Module {
		final BoolSetting flag = add(new BoolSetting("flag", "k", false));
		final NumberSetting size = add(new NumberSetting("size", "k", 1.0, 0.0, 10.0, 0.5));

		TestModule(String id, boolean enabledByDefault) {
			super(id, Category.UTILITY, enabledByDefault);
		}
	}

	private static ModuleManager newModules() {
		ModuleManager m = new ModuleManager();
		m.register(new TestModule("alpha", true));
		m.register(new TestModule("beta", false));
		return m;
	}

	@Test
	void createsDefaultProfileWhenMissing(@TempDir Path dir) {
		ConfigManager cfg = new ConfigManager(dir, newModules(), 10);
		cfg.load("default");
		assertTrue(Files.exists(cfg.profilePath("default")));
		assertFalse(Files.exists(dir.resolve("profile_default.json.tmp")));
	}

	@Test
	void saveAndReloadRestoresState(@TempDir Path dir) {
		ModuleManager a = newModules();
		ConfigManager cfg = new ConfigManager(dir, a, 10);
		cfg.load("default");
		TestModule alpha = (TestModule) a.get("alpha");
		alpha.setEnabled(false);
		alpha.flag.set(true);
		alpha.size.set(7.5);
		alpha.setToggleKey(72);
		a.get("beta").setEnabled(true);
		cfg.saveNow();

		ModuleManager b = newModules();
		new ConfigManager(dir, b, 10).load("default");
		TestModule alpha2 = (TestModule) b.get("alpha");
		assertFalse(alpha2.isEnabled());
		assertTrue(alpha2.flag.get());
		assertEquals(7.5, alpha2.size.get());
		assertEquals(72, alpha2.toggleKey());
		assertTrue(b.get("beta").isEnabled());
	}

	@Test
	void corruptFileIsBackedUpAndDefaultsUsed(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("profile_default.json"), "{ not json", StandardCharsets.UTF_8);
		ModuleManager m = newModules();
		new ConfigManager(dir, m, 10).load("default");
		assertTrue(Files.exists(dir.resolve("profile_default.json.corrupt")));
		assertTrue(m.get("alpha").isEnabled());
		JsonParser.parseString(Files.readString(dir.resolve("profile_default.json")));
	}

	@Test
	void migratesLegacyFormatWithoutModulesWrapper() {
		JsonObject legacy = JsonParser.parseString("{\"alpha\":{\"enabled\":false}}").getAsJsonObject();
		JsonObject migrated = ConfigManager.migrate(legacy);
		assertEquals(ConfigManager.CONFIG_VERSION, migrated.get("configVersion").getAsInt());
		assertFalse(migrated.getAsJsonObject("modules").getAsJsonObject("alpha").get("enabled").getAsBoolean());
	}

	@Test
	void unknownModulesAndBadValuesAreIgnored(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("profile_default.json"),
				"{\"configVersion\":1,\"modules\":{\"ghost\":{\"enabled\":true},\"alpha\":{\"settings\":{\"size\":\"big\",\"flag\":true}}}}",
				StandardCharsets.UTF_8);
		ModuleManager m = newModules();
		new ConfigManager(dir, m, 10).load("default");
		TestModule alpha = (TestModule) m.get("alpha");
		assertEquals(1.0, alpha.size.get());
		assertTrue(alpha.flag.get());
	}

	@Test
	void exportImportRoundTrip(@TempDir Path dir) {
		ModuleManager a = newModules();
		ConfigManager cfg = new ConfigManager(dir, a, 10);
		cfg.load("default");
		((TestModule) a.get("beta")).size.set(4.0);
		String code = cfg.exportProfile();
		assertTrue(code.startsWith("BUZ1:"));

		ModuleManager b = newModules();
		ConfigManager cfg2 = new ConfigManager(dir.resolve("other"), b, 10);
		cfg2.load("default");
		cfg2.importProfile(code);
		assertEquals(4.0, ((TestModule) b.get("beta")).size.get());
		assertThrows(IllegalArgumentException.class, () -> cfg2.importProfile("garbage"));
	}

	@Test
	void profilesAreListedAndNamesValidated(@TempDir Path dir) {
		ConfigManager cfg = new ConfigManager(dir, newModules(), 10);
		cfg.load("default");
		cfg.switchProfile("PvP");
		assertEquals(java.util.List.of("PvP", "default"), cfg.listProfiles());
		assertThrows(IllegalArgumentException.class, () -> cfg.load("../evil"));
	}

	@Test
	void debouncedSaveWritesOnce(@TempDir Path dir) throws Exception {
		ModuleManager m = newModules();
		ConfigManager cfg = new ConfigManager(dir, m, 50);
		cfg.load("default");
		m.setChangeListener(cfg::scheduleSave);
		m.get("beta").setEnabled(true);
		m.get("beta").setEnabled(false);
		m.get("beta").setEnabled(true);
		Thread.sleep(400);
		JsonObject root = JsonParser.parseString(Files.readString(cfg.profilePath("default"))).getAsJsonObject();
		assertTrue(root.getAsJsonObject("modules").getAsJsonObject("beta").get("enabled").getAsBoolean());
	}
}
