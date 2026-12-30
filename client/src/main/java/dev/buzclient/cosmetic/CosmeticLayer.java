package dev.buzclient.cosmetic;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.buzclient.BuzClient;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Disegna i cosmetici sul modello del giocatore. */
public final class CosmeticLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	public static final int FULL_BRIGHT = 15728880;
	private static final float PX = 1 / 16f;
	private static final Map<Material, Identifier> TEXTURES = new EnumMap<>(Material.class);
	/** Vero mentre {@link Stage} prepara un riquadro dell'interfaccia. */
	static boolean inGui;
	/** Oltre questa distanza (in blocchi) niente riflessi, e oltre la seconda niente cosmetici. */
	private static final double SHINE_DISTANCE = 24;
	private static final double HIDE_DISTANCE = 80;
	private static boolean far;

	public CosmeticLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	/** Secondi usati dalle parti in movimento dei modelli. */
	public static float clock() {
		return System.currentTimeMillis() % 1_000_000L / 1000f;
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
		Look look = state.getData(Look.KEY);
		if (look == null || state.isInvisible || state.isSpectator) {
			return;
		}
		PlayerModel model = getParentModel();
		// lontano un cosmetico è grande pochi pixel: prima si toglie il riflesso, poi il cosmetico
		boolean gone = !inGui && state.distanceToCameraSq > HIDE_DISTANCE * HIDE_DISTANCE;
		far = !inGui && state.distanceToCameraSq > SHINE_DISTANCE * SHINE_DISTANCE;
		for (Cosmetic c : gone ? java.util.List.<Cosmetic>of() : look.worn) {
			pose.pushPose();
			if (c.slot() == Cosmetic.Slot.SHOULDER) {
				// segue il giocatore per conto suo, non i balletti
				PetMotion motion = look.pet;
				float seconds = clock();
				if (PetMotion.airborne(c.id())) {
					pose.translate(0, 24 * PX, 0);
					pose.scale(PX, -PX, -PX);
					pose.mulPose(motion.place(c.id(), seconds, yRot, state.isCrouching ? 3.5f : 0, look.weight()));
				} else {
					pose.mulPose(perch(model, state, look, c));
					pose.mulPose(motion.perch(c, seconds, yRot));
				}
				PetMotion.now = motion;
				submitMesh(pose, collector, c.mesh(), seconds, light);
				PetMotion.now = null;
			} else if (place(pose, model, state, c.slot())) {
				if (c.slot() == Cosmetic.Slot.BACK) {
					CapeSway.set(state.capeLean, state.capeFlap, state.capeLean2, state.isCrouching);
				}
				submitMesh(pose, collector, c.mesh(), clock(), light);
				CapeSway.clear();
			}
			pose.popPose();
		}
		if (look.emote != null) {
			submitLimbs(pose, collector, model, state, look, light);
		}
		if (look.emote != null && look.emote.prop() != null) {
			Emote.Prop prop = look.emote.prop();
			pose.pushPose();
			model.root().translateAndRotate(pose);
			(prop.onHead() ? model.head : model.rightArm).translateAndRotate(pose);
			pose.scale(PX, PX, PX);
			pose.mulPose(MeshRaster.propTransform(new Matrix4f(), prop, look.bend(Pose.RIGHT_ARM)));
			submitMesh(pose, collector, prop.mesh(), clock(), light);
			pose.popPose();
		}
		far = false;
	}

	/** Punto d'appoggio: la spalla sinistra, o la cima della testa mentre si balla perché le braccia alzate lo attraverserebbero. */
	private static Matrix4f perch(PlayerModel model, AvatarRenderState state, Look look, Cosmetic pet) {
		// la manica si alza un po' quando il braccio oscilla
		float sleeve = 2 / Math.max(0.8f, (float) Math.cos(model.leftArm.xRot)) - 2;
		Matrix4f shoulder = on(model, model.body).translate(PetMotion.shoulder(pet.id()), (state.chestEquipment.isEmpty() ? 0 : 1) + sleeve * (1 - look.weight()), 0);
		float k = look.weight();
		if (k <= 0) {
			return shoulder;
		}
		float top = state.headEquipment.isEmpty() ? 8 : 9;
		for (Cosmetic hat : look.worn) {
			if (hat.slot() == Cosmetic.Slot.HAT) {
				top = Math.max(top, hatTop(hat.mesh()));
			}
		}
		Matrix4f head = on(model, model.head).translate(0, top, 0);
		Vector3f at = shoulder.getTranslation(new Vector3f()).lerp(head.getTranslation(new Vector3f()), k);
		at.y -= 5 * PX * (float) Math.sin(k * Math.PI);
		Quaternionf turn = shoulder.getUnnormalizedRotation(new Quaternionf()).slerp(head.getUnnormalizedRotation(new Quaternionf()), k);
		return new Matrix4f().translation(at).rotate(turn).scale(PX);
	}

	private static Matrix4f on(PlayerModel model, ModelPart part) {
		PoseStack p = new PoseStack();
		model.root().translateAndRotate(p);
		part.translateAndRotate(p);
		p.scale(PX, -PX, -PX);
		return new Matrix4f(p.last().pose());
	}

	/** Altezza del cappello sopra il centro della testa. */
	private static float hatTop(Mesh mesh) {
		float top = 8;
		for (Mesh.Part part : mesh.parts()) {
			for (int i = 0; part.motion == null && i < part.quads * 4; i++) {
				if (Math.abs(part.vertices[i * 3]) < 1.6f && Math.abs(part.vertices[i * 3 + 2]) < 1.6f) {
					top = Math.max(top, part.vertices[i * 3 + 1]);
				}
			}
		}
		return top;
	}

	private static boolean place(PoseStack pose, PlayerModel model, AvatarRenderState state, Cosmetic.Slot slot) {
		boolean chest = !state.chestEquipment.isEmpty();
		if (slot == Cosmetic.Slot.AURA) {
			pose.translate(0, 24 * PX, 0);
			pose.scale(PX, -PX, -PX);
			return true;
		}
		model.root().translateAndRotate(pose);
		ModelPart part = slot == Cosmetic.Slot.HAT || slot == Cosmetic.Slot.FACE ? model.head : model.body;
		part.translateAndRotate(pose);
		pose.scale(PX, -PX, -PX);
		switch (slot) {
			// sopra l'elmo il cappello è appena più grande, così non si compenetrano
			case HAT, FACE -> {
				float s = state.headEquipment.isEmpty() ? 1.04f : 1.2f;
				pose.translate(0, 4, 0);
				pose.scale(s, s, s);
				pose.translate(0, -4, 0);
			}
			case BACK -> {
				if (chest && state.chestEquipment.has(DataComponents.GLIDER)) {
					return false;
				}
				// sopra la corazza (1 pixel più spessa)
				pose.translate(0, 0, chest ? -1 : 0);
			}
			default -> {
			}
		}
		return true;
	}

	private static Identifier texture(Material material) {
		Identifier id = TEXTURES.get(material);
		if (id == null) {
			NativeImage image = new NativeImage(Material.SIZE, Material.SIZE, false);
			int[] px = material.pixels();
			for (int i = 0; i < px.length; i++) {
				image.setPixel(i % Material.SIZE, i / Material.SIZE, px[i]);
			}
			id = BuzClient.id("cosmetic/" + material.name().toLowerCase(Locale.ROOT));
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "BuzClient " + material, image));
			TEXTURES.put(material, id);
		}
		return id;
	}

	/** Modello nello spazio corrente di {@code pose} (y in alto). */
	public static void submitMesh(PoseStack pose, SubmitNodeCollector collector, Mesh mesh, float seconds, int light) {
		boolean gui = inGui;
		boolean noShine = far;
		for (Mesh.Part part : mesh.parts()) {
			pose.pushPose();
			if (part.motion != null) {
				Matrix4f m = new Matrix4f();
				part.motion.apply(m, seconds);
				pose.mulPose(m);
			}
			for (int i = 0; i < part.used.length; i++) {
				Material material = part.used[i];
				int[] quads = part.byMaterial[i];
				collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture(material)), (p, buffer) -> write(part, quads, material, p, buffer, light, gui, noShine));
			}
			pose.popPose();
		}
	}

	/**
	 * Scrive i quad di un materiale. È il pezzo più pesante dei cosmetici (migliaia di vertici a fotogramma per ogni
	 * giocatore): i conti con le matrici sono fatti qui a mano, senza creare oggetti per ogni vertice.
	 */
	private static void write(Mesh.Part part, int[] quads, Material material, PoseStack.Pose pose, VertexConsumer buffer, int light, boolean gui, boolean far) {
		Matrix4f m = pose.pose();
		float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12();
		float m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
		Matrix3f k = pose.normal();
		float n00 = k.m00(), n01 = k.m01(), n02 = k.m02(), n10 = k.m10(), n11 = k.m11(), n12 = k.m12(), n20 = k.m20(), n21 = k.m21(), n22 = k.m22();
		float[] vertices = part.vertices;
		float[] normals = part.normals;
		float[] uvs = part.uvs;
		int[] colors = part.colors;
		float[] planes = part.planes;
		boolean shiny = material.shine > 0.1f && !far;
		// posizione della telecamera vista dal modello: i solidi sono chiusi, le facce girate dall'altra parte non si vedono.
		// Nell'interfaccia (anteprime, inventario) la proiezione è diversa e lì si disegna tutto.
		Vector3f eye = m.invertAffine(new Matrix4f()).getTranslation(new Vector3f());
		float side = Math.signum(m.determinant3x3());
		boolean cull = !gui && eye.isFinite() && side != 0
				&& com.mojang.blaze3d.systems.RenderSystem.getProjectionType() == com.mojang.blaze3d.ProjectionType.PERSPECTIVE;
		for (int q : quads) {
			if (cull && (planes[q * 4] * eye.x + planes[q * 4 + 1] * eye.y + planes[q * 4 + 2] * eye.z - planes[q * 4 + 3]) * side < 0) {
				continue;
			}
			for (int i = q * 4, end = i + 4; i < end; i++) {
				int color = colors[i];
				boolean glow = Mesh.glows(color);
				float x = vertices[i * 3], y = vertices[i * 3 + 1], z = vertices[i * 3 + 2];
				float vx = m00 * x + m10 * y + m20 * z + m30;
				float vy = m01 * x + m11 * y + m21 * z + m31;
				float vz = m02 * x + m12 * y + m22 * z + m32;
				float a = glow ? 0 : normals[i * 3], b = glow ? 1 : normals[i * 3 + 1], c = glow ? 0 : normals[i * 3 + 2];
				float nx = n00 * a + n10 * b + n20 * c;
				float ny = n01 * a + n11 * b + n21 * c;
				float nz = n02 * a + n12 * b + n22 * c;
				float len = nx * nx + ny * ny + nz * nz;
				if (len > 0 && Math.abs(len - 1) > 1e-4f) {
					len = 1 / (float) Math.sqrt(len);
					nx *= len;
					ny *= len;
					nz *= len;
				}
				if (shiny && !glow) {
					color = shine(color, material, nx, ny, nz, vx, vy, vz, gui);
				}
				buffer.addVertex(vx, vy, vz, color | 0xFF000000, uvs[i * 2], uvs[i * 2 + 1], OverlayTexture.NO_OVERLAY, glow ? FULL_BRIGHT : light, nx, ny, nz);
			}
		}
	}

	/** Riflesso della luce verso chi guarda: si sposta quando il giocatore o la telecamera girano. */
	private static int shine(int color, Material material, float nx, float ny, float nz, float vx, float vy, float vz, boolean gui) {
		// a metà tra la direzione della luce e quella dello sguardo
		float hx, hy, hz;
		if (gui) {
			hx = 0.25f;
			hy = -0.85f;
			hz = 1.3f;
		} else {
			float inv = -1 / (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
			hx = vx * inv + 0.25f;
			hy = vy * inv + 0.85f;
			hz = vz * inv + 0.2f;
		}
		float dot = nx * hx + ny * hy + nz * hz;
		if (dot <= 0) {
			return color;
		}
		dot /= (float) Math.sqrt(hx * hx + hy * hy + hz * hz);
		// quasi tutti i vertici si fermano qui: la potenza serve solo dove il riflesso si vede
		if (!(dot > material.shineCut)) {
			return color;
		}
		float s = (float) Math.pow(dot, material.sharpness) * material.shine;
		int out = 0xFF000000;
		for (int k = 0; k < 24; k += 8) {
			int c = color >> k & 255;
			out |= Math.round(c + (255 - c) * s) << k;
		}
		return out;
	}

	/** Braccia e gambe piegate, con la skin del giocatore e il suo secondo strato. */
	private static void submitLimbs(PoseStack pose, SubmitNodeCollector collector, PlayerModel model, AvatarRenderState state, Look look, int light) {
		boolean slim = state.skin.model() == PlayerModelType.SLIM;
		ModelPart[] parts = {model.rightArm, model.leftArm, model.rightLeg, model.leftLeg};
		boolean[] outer = {state.showRightSleeve, state.showLeftSleeve, state.showRightPants, state.showLeftPants};
		int[][] uv = {{40, 16, 40, 32}, {32, 48, 48, 48}, {0, 16, 0, 32}, {16, 48, 0, 48}};
		for (int i = 0; i < 4; i++) {
			float bend = look.bend(Pose.RIGHT_ARM + i);
			if (bend == 0) {
				continue;
			}
			float[] box = Pose.BOXES[Pose.RIGHT_ARM + i].clone();
			if (slim && i == 0) {
				box[0] = -2;
			} else if (slim && i == 1) {
				box[3] = 2;
			}
			int[] t = uv[i];
			boolean second = outer[i];
			pose.pushPose();
			model.root().translateAndRotate(pose);
			parts[i].translateAndRotate(pose);
			pose.scale(PX, PX, PX);
			collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(state.skin.body().texturePath()), (p, buffer) -> {
				BentLimb.Out out = (v, n, c) -> {
					for (int k = 0; k < 4; k++) {
						buffer.addVertex(p, v[k].x, v[k].y, v[k].z).setColor(-1).setUv(c[k * 2] / 64, c[k * 2 + 1] / 64)
								.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, n[k].x, n[k].y, n[k].z);
					}
				};
				BentLimb.build(box, bend, 0, t[0], t[1], out);
				if (second) {
					BentLimb.build(box, bend, 0.25f, t[2], t[3], out);
				}
			});
			pose.popPose();
		}
	}
}
