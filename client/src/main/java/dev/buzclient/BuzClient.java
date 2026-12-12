package dev.buzclient;

import dev.buzclient.auth.AccountManager;
import dev.buzclient.core.config.ConfigManager;
import dev.buzclient.cosmetic.CosmeticLayer;
import dev.buzclient.cosmetic.EmotePlayer;
import dev.buzclient.cosmetic.Look;
import dev.buzclient.cosmetic.Stage;
import dev.buzclient.cosmetic.Wardrobe;
import dev.buzclient.core.event.EventBus;
import dev.buzclient.core.event.Events;
import dev.buzclient.core.hud.HudRenderer;
import dev.buzclient.core.keybind.Keybinds;
import dev.buzclient.core.module.ModuleManager;
import dev.buzclient.core.stats.GameStats;
import dev.buzclient.module.client.ClientSettingsModule;
import dev.buzclient.module.hud.ArmorModule;
import dev.buzclient.module.hud.BossbarModule;
import dev.buzclient.module.hud.ClockModule;
import dev.buzclient.module.hud.ComboModule;
import dev.buzclient.module.hud.CompassModule;
import dev.buzclient.module.hud.CoordinatesModule;
import dev.buzclient.module.hud.CpsModule;
import dev.buzclient.module.hud.EffectsModule;
import dev.buzclient.module.hud.FpsModule;
import dev.buzclient.module.hud.ItemCounterModule;
import dev.buzclient.module.hud.KeystrokesModule;
import dev.buzclient.module.hud.MemoryModule;
import dev.buzclient.module.hud.PingModule;
import dev.buzclient.module.hud.ReachModule;
import dev.buzclient.module.hud.SaturationModule;
import dev.buzclient.module.hud.ScoreboardModule;
import dev.buzclient.module.hud.ServerModule;
import dev.buzclient.module.hud.SpeedModule;
import dev.buzclient.module.hud.WatermarkModule;
import dev.buzclient.lyrics.LyricsService;
import dev.buzclient.module.music.LyricsKaraokeModule;
import dev.buzclient.module.music.MusicHooks;
import dev.buzclient.module.music.NowPlayingModule;
import dev.buzclient.music.MediaService;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
//? if >=26.1
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Entrypoint client di BuzClient: costruisce i sottosistemi e li collega agli eventi di Fabric. */
public final class BuzClient implements ClientModInitializer {
	public static final String MOD_ID = "buzclient";
	public static final Logger LOG = LoggerFactory.getLogger("BuzClient");

	private static BuzClient instance;
	private static String version = "dev";

	private final EventBus events = new EventBus();
	private final ModuleManager modules = new ModuleManager();
	private final GameStats stats = new GameStats();
	private ConfigManager config;
	private ClientSettingsModule clientSettings;
	private AccountManager accounts;
	private Keybinds keybinds;
	private Wardrobe wardrobe;
	private final EmotePlayer emotes = new EmotePlayer();
	private final dev.buzclient.sync.SyncClient sync = new dev.buzclient.sync.SyncClient();
	private HudRenderer hud;
	private EffectsModule effects;
	private ScoreboardModule scoreboard;
	private BossbarModule bossbar;
	private SaturationModule saturation;
	private MediaService media;
	private LyricsService lyrics;
	private MusicHooks musicHooks;
	private NowPlayingModule nowPlaying;

	public static BuzClient get() {
		return instance;
	}

	public static String version() {
		return version;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	public EventBus events() {
		return events;
	}

	public ModuleManager modules() {
		return modules;
	}

	public GameStats stats() {
		return stats;
	}

	public ClientSettingsModule clientSettings() {
		return clientSettings;
	}

	public AccountManager accounts() {
		return accounts;
	}

	public ConfigManager config() {
		return config;
	}

	public Wardrobe wardrobe() {
		return wardrobe;
	}

	public dev.buzclient.sync.SyncClient sync() {
		return sync;
	}

	public EmotePlayer emotes() {
		return emotes;
	}

	/** Cosmetici e balletto del giocatore locale in questo istante; null se non c'è nulla da mostrare. */
	public Look currentLook() {
		return wardrobe == null ? null : emotes.look(wardrobe);
	}

	public MediaService media() {
		return media;
	}

	public MusicHooks musicHooks() {
		return musicHooks;
	}

	@Override
	public void onInitializeClient() {
		long start = System.nanoTime();
		instance = this;
		version = FabricLoader.getInstance().getModContainer(MOD_ID)
				.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");

		Path configDir = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);
		media = new MediaService(configDir.resolve("native"));
		lyrics = new LyricsService(configDir, version, () -> nowPlaying != null && nowPlaying.lyricsOnline());
		registerModules();

		config = new ConfigManager(configDir, modules);
		config.load(ConfigManager.DEFAULT_PROFILE);
		modules.setChangeListener(config::scheduleSave);

		accounts = new AccountManager(configDir, r -> Minecraft.getInstance().execute(r));
		accounts.load();

		wardrobe = new Wardrobe(configDir);
		wardrobe.load();

		keybinds = new Keybinds(modules);
		hud = new HudRenderer(modules);

		dev.buzclient.cosmetic.CosmeticText.italian = () -> Minecraft.getInstance().options.languageCode.startsWith("it");
		dev.buzclient.cosmetic.CosmeticText.translate = key -> net.minecraft.network.chat.Component.translatable(key).getString();
		wireFabricEvents();
		sync.start();
		dev.buzclient.cosmetic.Cosmetics.warmUp();

		LOG.info("[BuzClient] loaded {} modules ({} attivi) in {} ms — versione {}",
				modules.size(), modules.enabledCount(), (System.nanoTime() - start) / 1_000_000, version);
	}

	private void registerModules() {
		clientSettings = modules.register(new ClientSettingsModule());
		modules.register(new WatermarkModule());
		modules.register(new FpsModule());
		modules.register(new CpsModule());
		modules.register(new KeystrokesModule());
		modules.register(new PingModule());
		modules.register(new CoordinatesModule());
		modules.register(new CompassModule());
		modules.register(new ArmorModule());
		effects = modules.register(new EffectsModule());
		modules.register(new ItemCounterModule());
		modules.register(new dev.buzclient.module.hud.TotemPopsModule());
		modules.register(new dev.buzclient.module.pvp.CrystalPvpModule());
		modules.register(new dev.buzclient.module.visual.FreelookModule());
		modules.register(new dev.buzclient.module.visual.ZoomModule());
		modules.register(new dev.buzclient.module.visual.FullbrightModule());
		modules.register(new dev.buzclient.module.utility.FlightSpeedModule());
		modules.register(new dev.buzclient.module.utility.ToggleSprintModule());
		modules.register(new ClockModule());
		modules.register(new ServerModule());
		modules.register(new ComboModule());
		modules.register(new ReachModule());
		modules.register(new SpeedModule());
		modules.register(new MemoryModule());
		saturation = modules.register(new SaturationModule());
		scoreboard = modules.register(new ScoreboardModule());
		bossbar = modules.register(new BossbarModule());
		nowPlaying = modules.register(new NowPlayingModule(media, lyrics));
		LyricsKaraokeModule karaoke = modules.register(new LyricsKaraokeModule(nowPlaying, media, lyrics));
		musicHooks = new MusicHooks(nowPlaying, karaoke);
	}

	/** Traduce gli eventi di Fabric API in eventi del nostro bus e collega i sottosistemi. */
	private void wireFabricEvents() {
		ClientTickEvents.START_CLIENT_TICK.register(mc -> events.post(Events.TickPre.INSTANCE));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			// view bobbing: lo decide l'impostazione di BuzClient (spento di base)
			boolean bob = clientSettings().viewBobbing.get();
			if (mc.options.bobView().get() != bob) {
				mc.options.bobView().set(bob);
			}
			dev.buzclient.module.utility.ToggleSprintModule.get().tick(mc);
			keybinds.tick(mc);
			musicHooks.tick(mc);
			emotes.tick(mc);
			sync.tick(mc);
			DevScreens.tick(mc);
			events.post(Events.TickPost.INSTANCE);
		});

		HudElementRegistry.attachElementAfter(VanillaHudElements.SUBTITLES, id("hud"), (graphics, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			stats.onFrame();
			hud.render(graphics, mc);
			events.post(new Events.HudRender(graphics, delta));
		});

		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && player instanceof LocalPlayer local) {
				stats.onAttack(local, entity);
			}
			return InteractionResult.PASS;
		});

		// elementi originali sostituiti dai moduli quando sono attivi
		HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, original -> (g, delta) -> {
			if (!scoreboard.isEnabled()) {
				original.extractRenderState(g, delta);
			}
		});
		HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, original -> (g, delta) -> {
			if (!bossbar.isEnabled()) {
				original.extractRenderState(g, delta);
			}
		});
		HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, original -> (g, delta) -> {
			if (!effects.replacesVanilla()) {
				original.extractRenderState(g, delta);
			}
		});
		HudElementRegistry.attachElementAfter(VanillaHudElements.FOOD_BAR, id("saturation"),
				(g, delta) -> saturation.render(g, Minecraft.getInstance()));

		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
			dev.buzclient.core.stats.TotemPopTracker.clear();
			ServerData server = handler.getServerData();
			events.post(new Events.WorldJoin(server == null ? null : server.ip));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			dev.buzclient.core.stats.TotemPopTracker.clear();
			events.post(new Events.WorldLeave());
		});

		musicHooks.register();
		// nella 1.21 non c'è il registro di Fabric: Stage lo aggiunge GuiRendererMixin
		//? if >=26.1
		PictureInPictureRendererRegistry.register(ctx -> new Stage());
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
			if (renderer instanceof AvatarRenderer<?> avatar) {
				helper.register(new CosmeticLayer(avatar));
			}
		});
		dev.buzclient.gui.ScreenTransitions.register();
		dev.buzclient.gui.LoadingEggs.register();
		HudElementRegistry.addLast(id("closing_screen"), (graphics, delta) -> dev.buzclient.gui.ScreenTransitions.drawOnHud(graphics));

		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
			FirstRunDefaults.apply(mc, FabricLoader.getInstance().getConfigDir().resolve(MOD_ID));
			accounts.captureLauncherSession(mc.getUser());
			accounts.restoreActiveOnStartup();
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			events.post(Events.Shutdown.INSTANCE);
			media.stop();
			lyrics.shutdown();
			config.shutdown();
			LOG.info("[BuzClient] configurazione salvata, arrivederci");
		});
	}
}
