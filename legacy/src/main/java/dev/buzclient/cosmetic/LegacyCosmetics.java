package dev.buzclient.cosmetic;

import com.mojang.blaze3d.platform.GLX;
import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.FloatBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.model.ModelPart;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** Cosmetici della 1.8.9: stessi modelli delle altre versioni, disegnati con OpenGL classico. Solo quelli del giocatore. */
public final class LegacyCosmetics implements FeatureRenderer<AbstractClientPlayerEntity> {
	private static final float PX = 1 / 16f;
	private static final Map<Material, Identifier> TEXTURES = new EnumMap<>(Material.class);
	private static final FloatBuffer MATRIX = BufferUtils.createFloatBuffer(16);
	private static Wardrobe wardrobe;
	private static final PetMotion PET = new PetMotion();
	private static final Map<java.util.UUID, PetMotion> REMOTE_PETS = new java.util.concurrent.ConcurrentHashMap<>();
	private static final float BLEND_SECONDS = 0.25f;
	/** Solo per le prove: il giocatore locale viene disegnato come se fosse questo UUID visto da Sync. */
	public static final String DEBUG_AS = System.getenv("BUZ_DEBUG_SYNC_AS");

	private static String syncId(java.util.UUID id) {
		MinecraftClient mc = MinecraftClient.getInstance();
		if (DEBUG_AS != null && mc.player != null && mc.player.getUuid().equals(id)) {
			return DEBUG_AS;
		}
		return dev.buzclient.legacy.sync.LegacySync.hex(id);
	}

	/** Cosmetici di un altro giocatore BuzClient, come li dice Sync. */
	private static List<Cosmetic> remoteWorn(AbstractClientPlayerEntity player) {
		var r = dev.buzclient.legacy.sync.LegacySync.get().connected()
				? dev.buzclient.legacy.sync.LegacySync.get().state().get(syncId(player.getUuid())) : null;
		if (r == null) {
			REMOTE_PETS.remove(player.getUuid());
			return List.of();
		}
		List<Cosmetic> out = new ArrayList<>();
		for (String id : r.cosmetics()) {
			Cosmetic c = Cosmetics.get(id);
			if (c != null) {
				out.add(c);
			}
		}
		return out;
	}

	public record Dance(Pose pose, float weight) {
	}

	/** Come il mantello normale della 1.8.9: si alza in cammino, nel salto e da accovacciati. */
	private static void sway(AbstractClientPlayerEntity p, float h) {
		double d = p.prevCapeX + (p.capeX - p.prevCapeX) * h - (p.prevX + (p.x - p.prevX) * h);
		double e = p.prevCapeY + (p.capeY - p.prevCapeY) * h - (p.prevY + (p.y - p.prevY) * h);
		double z = p.prevCapeZ + (p.capeZ - p.prevCapeZ) * h - (p.prevZ + (p.z - p.prevZ) * h);
		float yaw = (float) Math.toRadians(p.prevBodyYaw + (p.bodyYaw - p.prevBodyYaw) * h);
		double o = Math.sin(yaw);
		double q = -Math.cos(yaw);
		float flap = Math.max(-6, Math.min(32, (float) e * 10));
		float lean = Math.min(150, Math.max(0, (float) (d * o + z * q) * 100));
		float side = Math.max(-20, Math.min(20, (float) (d * q - z * o) * 100));
		float stride = p.prevStrideDistance + (p.strideDistance - p.prevStrideDistance) * h;
		flap += (float) Math.sin((p.prevHorizontalSpeed + (p.horizontalSpeed - p.prevHorizontalSpeed) * h) * 6) * 32 * stride;
		CapeSway.set(lean, flap, side, p.isSneaking());
	}

	/** Posa del balletto di un altro giocatore e quanto prevale (da 0 a 1), oppure null. Braccia e gambe restano dritte. */
	public static Dance dance(java.util.UUID id) {
		var sync = dev.buzclient.legacy.sync.LegacySync.get();
		var r = sync.connected() ? sync.state().get(syncId(id)) : null;
		long now = System.currentTimeMillis();
		if (r == null || r.emote() == null || !r.dancing(now)) {
			return null;
		}
		Emote emote = Emotes.get(r.emote());
		if (emote == null) {
			return null;
		}
		float seconds = (now - r.emoteStart()) / 1000f;
		float in = seconds / BLEND_SECONDS;
		float out = (dev.buzclient.sync.SyncState.EMOTE_MS / 1000f - seconds) / BLEND_SECONDS;
		float w = Math.max(0, Math.min(1, Math.min(in, out)));
		w = w * w * (3 - 2 * w);
		return w <= 0 ? null : new Dance(new Pose().solve(emote, seconds, true, true), w);
	}

	private final PlayerEntityRenderer renderer;

	public LegacyCosmetics(PlayerEntityRenderer renderer) {
		this.renderer = renderer;
	}

	/** All'avvio: testi e guardaroba (tutto è gratis). */
	public static void init() {
		CosmeticText.italian = () -> {
			MinecraftClient mc = MinecraftClient.getInstance();
			return mc != null && mc.options != null && mc.options.language.toLowerCase(Locale.ROOT).startsWith("it");
		};
		CosmeticText.translate = key -> dev.buzclient.legacy.Lang.get(key);
		Path dir = FabricLoader.getInstance().getConfigDir().resolve("buzclient");
		wardrobe = new Wardrobe(dir);
		wardrobe.load();
	}

	public static Wardrobe wardrobe() {
		return wardrobe;
	}

	/** A ogni tick: il pet segue i movimenti del giocatore. */
	public static void tick(MinecraftClient mc) {
		if (mc.player != null) {
			var p = mc.player;
			PET.update(new PetMotion.Body(p.x, p.prevX, p.y, p.prevY, p.z, p.prevZ, p.onGround, p.bodyYaw));
		}
	}

	@Override
	public void render(AbstractClientPlayerEntity player, float swing, float swingAmount, float tickDelta, float age, float headYaw, float headPitch,
			float scale) {
		if (wardrobe == null || player.isInvisible()) {
			return;
		}
		boolean me = player == MinecraftClient.getInstance().player && DEBUG_AS == null;
		List<Cosmetic> worn = me ? wardrobe.worn() : remoteWorn(player);
		if (worn.isEmpty()) {
			return;
		}
		PetMotion pet = me ? PET : REMOTE_PETS.computeIfAbsent(player.getUuid(), k -> new PetMotion());
		if (!me) {
			pet.update(new PetMotion.Body(player.x, player.prevX, player.y, player.prevY, player.z, player.prevZ, player.onGround, player.bodyYaw));
		}
		PlayerEntityModel model = renderer.getModel();
		float seconds = clock();
		for (Cosmetic c : worn) {
			Matrix4f m = new Matrix4f();
			if (c.slot() == Cosmetic.Slot.SHOULDER) {
				if (PetMotion.airborne(c.id())) {
					m.translate(0, 24 * PX, 0).scale(PX, -PX, -PX).mul(pet.place(c.id(), seconds, headYaw, player.isSneaking() ? 3.5f : 0, 0));
				} else {
					m = perch(model, player, c).mul(pet.perch(c, seconds, headYaw));
				}
				PetMotion.now = pet;
				draw(m, c.mesh(), seconds, player, tickDelta);
				PetMotion.now = null;
			} else if (place(m, model, player, c.slot())) {
				if (c.slot() == Cosmetic.Slot.BACK) {
					sway(player, tickDelta);
				}
				draw(m, c.mesh(), seconds, player, tickDelta);
				CapeSway.clear();
			}
		}
	}

	@Override
	public boolean combineTextures() {
		return false;
	}

	/** Secondi usati dalle parti in movimento dei modelli. */
	private static float clock() {
		return System.currentTimeMillis() % 1_000_000L / 1000f;
	}

	/** Spostamento e rotazioni di una parte del modello, come {@link ModelPart#preRender}. */
	private static Matrix4f part(ModelPart p) {
		return new Matrix4f().translate(p.pivotX * PX, p.pivotY * PX, p.pivotZ * PX).rotateZ(p.posZ).rotateY(p.posY).rotateX(p.posX);
	}

	/** Spazio di una parte, in pixel con y in alto e z in avanti. */
	private static Matrix4f on(AbstractClientPlayerEntity player, ModelPart p) {
		Matrix4f m = new Matrix4f();
		if (player.isSneaking()) {
			// il modello accucciato è abbassato così
			m.translate(0, 0.2f, 0);
		}
		return m.mul(part(p)).scale(PX, -PX, -PX);
	}

	private static Matrix4f perch(PlayerEntityModel model, AbstractClientPlayerEntity player, Cosmetic pet) {
		// la manica si alza un po' quando il braccio oscilla
		float sleeve = 2 / Math.max(0.8f, (float) Math.cos(model.leftArm.posX)) - 2;
		float armor = player.getArmorSlot(2) == null ? 0 : 1;
		return on(player, model.body).translate(PetMotion.shoulder(pet.id()), armor + sleeve, 0);
	}

	private static boolean place(Matrix4f m, PlayerEntityModel model, AbstractClientPlayerEntity player, Cosmetic.Slot slot) {
		if (slot == Cosmetic.Slot.AURA) {
			m.translate(0, 24 * PX, 0).scale(PX, -PX, -PX);
			return true;
		}
		boolean head = slot == Cosmetic.Slot.HAT || slot == Cosmetic.Slot.FACE;
		m.set(on(player, head ? model.head : model.body));
		if (head) {
			// sopra l'elmo il cappello è appena più grande, così non si compenetrano
			float s = player.getArmorSlot(3) == null ? 1.04f : 1.2f;
			m.translate(0, 4, 0).scale(s).translate(0, -4, 0);
		} else if (slot == Cosmetic.Slot.BACK) {
			// attaccato alla schiena; sopra la corazza (1 pixel più spessa)
			m.translate(0, 0, player.getArmorSlot(2) == null ? 0 : -1);
		}
		return true;
	}

	private static Identifier texture(Material material) {
		Identifier id = TEXTURES.get(material);
		if (id == null) {
			NativeImageBackedTexture texture = new NativeImageBackedTexture(Material.SIZE, Material.SIZE);
			System.arraycopy(material.pixels(), 0, texture.getPixels(), 0, Material.SIZE * Material.SIZE);
			texture.upload();
			id = new Identifier("buzclient", "cosmetic/" + material.name().toLowerCase(Locale.ROOT));
			MinecraftClient.getInstance().getTextureManager().loadTexture(id, texture);
			TEXTURES.put(material, id);
		}
		return id;
	}

	/** Modello nello spazio {@code m} (y in alto), relativo a quello del giocatore. */
	private void draw(Matrix4f m, Mesh mesh, float seconds, AbstractClientPlayerEntity player, float tickDelta) {
		GlStateManager.pushMatrix();
		MATRIX.clear();
		m.get(MATRIX);
		GL11.glMultMatrix(MATRIX);
		MATRIX.clear();
		GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MATRIX);
		Matrix4f view = new Matrix4f().set(MATRIX);
		GlStateManager.color(1, 1, 1, 1);
		for (Mesh.Part part : mesh.parts()) {
			Matrix4f local = new Matrix4f();
			if (part.motion != null) {
				part.motion.apply(local, seconds);
			}
			Matrix4f toView = new Matrix4f(view).mul(local);
			Matrix3f normals = new Matrix3f(local).invert().transpose();
			Matrix3f viewNormals = new Matrix3f(toView).invert().transpose();
			for (Material material : part.used) {
				MinecraftClient.getInstance().getTextureManager().bindTexture(texture(material));
				GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
				GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
				quads(part, material, false, local, normals, toView, viewNormals);
				// le parti luminose ignorano la luce del mondo
				GlStateManager.disableLighting();
				GLX.gl13MultiTexCoord2f(GLX.lightmapTextureUnit, 240, 240);
				quads(part, material, true, local, normals, toView, viewNormals);
				int light = player.getLightmapCoordinates(tickDelta);
				GLX.gl13MultiTexCoord2f(GLX.lightmapTextureUnit, light % 65536, light / 65536);
				GlStateManager.enableLighting();
			}
		}
		GlStateManager.popMatrix();
	}

	private static void quads(Mesh.Part part, Material material, boolean glowing, Matrix4f local, Matrix3f normals, Matrix4f toView,
			Matrix3f viewNormals) {
		Tessellator tessellator = Tessellator.getInstance();
		BufferBuilder buffer = tessellator.getBuffer();
		buffer.begin(GL11.GL_QUADS, VertexFormats.POSITION_TEXTURE_COLOR_NORMAL);
		Vector3f v = new Vector3f();
		Vector3f n = new Vector3f();
		Vector3f vv = new Vector3f();
		Vector3f vn = new Vector3f();
		boolean any = false;
		for (int q = 0; q < part.quads; q++) {
			if (part.materials[q] != material || Mesh.glows(part.colors[q * 4]) != glowing) {
				continue;
			}
			any = true;
			for (int i = q * 4; i < q * 4 + 4; i++) {
				float x = part.vertices[i * 3];
				float y = part.vertices[i * 3 + 1];
				float z = part.vertices[i * 3 + 2];
				n.set(part.normals[i * 3], part.normals[i * 3 + 1], part.normals[i * 3 + 2]);
				int color = part.colors[i];
				if (!glowing && material.shine > 0.1f) {
					toView.transformPosition(vv.set(x, y, z));
					viewNormals.transform(vn.set(n)).normalize();
					color = shine(color, material, vn, vv);
				}
				local.transformPosition(v.set(x, y, z));
				normals.transform(n).normalize();
				if (glowing) {
					n.set(0, 1, 0);
				}
				buffer.vertex(v.x, v.y, v.z).texture(part.uvs[i * 2], part.uvs[i * 2 + 1])
						.color(color >> 16 & 255, color >> 8 & 255, color & 255, 255).normal(n.x, n.y, n.z).next();
			}
		}
		if (any) {
			tessellator.draw();
		} else {
			buffer.end();
			buffer.reset();
		}
	}

	/** Riflesso della luce verso chi guarda, come nelle altre versioni. */
	private static int shine(int color, Material material, Vector3f n, Vector3f v) {
		v.negate().normalize();
		v.add(0.25f, 0.85f, 0.2f).normalize();
		float s = (float) Math.pow(Math.max(0, n.dot(v)), material.sharpness) * material.shine;
		int out = 0xFF000000;
		for (int k = 0; k < 24; k += 8) {
			int c = color >> k & 255;
			out |= Math.round(c + (255 - c) * s) << k;
		}
		return out;
	}

	/** Elenco per il guardaroba: per ogni tipo, i cosmetici sbloccati. */
	public static Map<Cosmetic.Slot, List<Cosmetic>> unlockedBySlot() {
		Map<Cosmetic.Slot, List<Cosmetic>> out = new EnumMap<>(Cosmetic.Slot.class);
		for (Cosmetic.Slot s : Cosmetic.Slot.values()) {
			out.put(s, new ArrayList<>());
		}
		for (Cosmetic c : Cosmetics.all()) {
			if (wardrobe.isUnlocked(c)) {
				out.get(c.slot()).add(c);
			}
		}
		return out;
	}
}
