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
		for (Cosmetic c : look.worn) {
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
		for (Mesh.Part part : mesh.parts()) {
			pose.pushPose();
			if (part.motion != null) {
				Matrix4f m = new Matrix4f();
				part.motion.apply(m, seconds);
				pose.mulPose(m);
			}
			for (Material material : part.used) {
				collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture(material)), (p, buffer) -> write(part, material, p, buffer, light, gui));
			}
			pose.popPose();
		}
	}

	private static void write(Mesh.Part part, Material material, PoseStack.Pose pose, VertexConsumer buffer, int light, boolean gui) {
		Vector3f n = new Vector3f();
		Vector3f v = new Vector3f();
		for (int q = 0; q < part.quads; q++) {
			if (part.materials[q] != material) {
				continue;
			}
			for (int i = q * 4; i < q * 4 + 4; i++) {
				int color = part.colors[i];
				boolean glow = Mesh.glows(color);
				float nx = part.normals[i * 3];
				float ny = part.normals[i * 3 + 1];
				float nz = part.normals[i * 3 + 2];
				if (!glow && material.shine > 0.1f) {
					pose.transformNormal(nx, ny, nz, n);
					pose.pose().transformPosition(part.vertices[i * 3], part.vertices[i * 3 + 1], part.vertices[i * 3 + 2], v);
					color = shine(color, material, n, v, gui);
				}
				buffer.addVertex(pose, part.vertices[i * 3], part.vertices[i * 3 + 1], part.vertices[i * 3 + 2]).setColor(color | 0xFF000000)
						.setUv(part.uvs[i * 2], part.uvs[i * 2 + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(glow ? FULL_BRIGHT : light)
						.setNormal(pose, glow ? 0 : nx, glow ? 1 : ny, glow ? 0 : nz);
			}
		}
	}

	/** Riflesso della luce verso chi guarda: si sposta quando il giocatore o la telecamera girano. */
	private static int shine(int color, Material material, Vector3f n, Vector3f v, boolean gui) {
		if (gui) {
			v.set(0, 0, 1);
		} else {
			v.negate().normalize();
		}
		float up = gui ? -1 : 1;
		// a metà tra la direzione della luce e quella dello sguardo
		v.add(0.25f, 0.85f * up, gui ? 0.3f : 0.2f).normalize();
		float s = (float) Math.pow(Math.max(0, n.dot(v)), material.sharpness) * material.shine;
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
