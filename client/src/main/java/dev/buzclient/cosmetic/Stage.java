package dev.buzclient.cosmetic;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
//? if >=26.1 {
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.EntityTypes;
//?} else {
/*import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.entity.EntityType;
*///?}
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Riquadro 3D nell'interfaccia: il giocatore con i suoi cosmetici, oppure modelli sciolti come il pacco regalo. */
public final class Stage extends PictureInPictureRenderer<Stage.State> {
	/** Modello con la sua posizione, in pixel di Minecraft con y in alto. */
	public record Placed(Mesh mesh, Matrix4f transform) {
	}

	/**
	 * L'origine sta a {@code feet} (0 = in alto, 1 = in basso) dell'altezza del riquadro; {@code scale} è la dimensione
	 * in pixel GUI di un blocco; gli angoli sono in gradi.
	 */
	public record State(AvatarRenderState player, List<Placed> meshes, float yaw, float pitch, float feet, int x0, int y0, int x1, int y1,
			//? if >=26.1 {
			float scale, Matrix3x2fc pose, ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {
			//?} else
			/*float scale, Matrix3x2f pose, ScreenRectangle scissorArea, ScreenRectangle bounds) implements PictureInPictureRenderState {*/
	}

	private static void add(GuiGraphicsExtractor g, AvatarRenderState player, List<Placed> meshes, float yaw, float pitch, float feet,
			int x0, int y0, int x1, int y1, float scale) {
		if (x1 <= x0 || y1 <= y0) {
			return;
		}
		Matrix3x2f pose = new Matrix3x2f(g.pose());
		ScreenRectangle scissor = g.scissorStack.peek();
		//? if >=26.1 {
		ScreenRectangle bounds = PictureInPictureRenderState.getBounds(x0, y0, x1, y1, pose, scissor);
		if (bounds != null) {
			g.guiRenderState.addPicturesInPictureState(new State(player, meshes, yaw, pitch, feet, x0, y0, x1, y1, scale, pose, scissor, bounds));
		}
		//?} else {
		/*// nella 1.21 il riquadro non segue le trasformazioni: si spostano gli angoli a mano
		var a = pose.transformPosition(new org.joml.Vector2f(x0, y0));
		var b = pose.transformPosition(new org.joml.Vector2f(x1, y1));
		x0 = Math.round(a.x); y0 = Math.round(a.y); x1 = Math.round(b.x); y1 = Math.round(b.y);
		ScreenRectangle bounds = PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissor);
		if (bounds != null) {
			g.guiRenderState.submitPicturesInPictureState(new State(player, meshes, yaw, pitch, feet, x0, y0, x1, y1, scale, new Matrix3x2f(), scissor, bounds));
		}
		*///?}
	}

	/** Giocatore con la skin e il look dati; {@code yaw} 0 = di fronte. */
	public static void player(GuiGraphicsExtractor g, PlayerSkin skin, Look look, float yaw, float pitch, int x0, int y0, int x1, int y1, float scale) {
		AvatarRenderState s = new AvatarRenderState();
		//? if >=26.1 {
		s.entityType = EntityTypes.PLAYER;
		//?} else
		/*s.entityType = EntityType.PLAYER;*/
		s.skin = skin;
		s.boundingBoxWidth = 0.6f;
		s.boundingBoxHeight = 1.8f;
		s.eyeHeight = 1.62f;
		s.lightCoords = CosmeticLayer.FULL_BRIGHT;
		s.ageInTicks = CosmeticLayer.clock() * 20;
		s.showCape = !look.wears(Cosmetic.Slot.BACK);
		s.setData(Look.KEY, look);
		add(g, s, List.of(), yaw, pitch, 0.9f, x0, y0, x1, y1, scale);
	}

	/** Modelli sciolti, con l'origine al centro del riquadro. */
	public static void meshes(GuiGraphicsExtractor g, List<Placed> meshes, float yaw, float pitch, int x0, int y0, int x1, int y1, float scale) {
		add(g, null, meshes, yaw, pitch, 0.5f, x0, y0, x1, y1, scale);
	}

	//? if <26.1 {
	/*public Stage() {
		super(Minecraft.getInstance().renderBuffers().bufferSource());
	}

	@Override
	protected void renderToTexture(State s, PoseStack pose) {
		var features = Minecraft.getInstance().gameRenderer.getFeatureRenderDispatcher();
		renderToTexture(s, pose, features.getSubmitNodeStorage());
		features.renderAllFeatures();
	}
	*///?}

	@Override
	public Class<State> getRenderStateClass() {
		return State.class;
	}

	//? if >=26.1
	@Override
	protected void renderToTexture(State s, PoseStack pose, SubmitNodeCollector collector) {
		CosmeticLayer.inGui = true;
		Minecraft mc = Minecraft.getInstance();
		mc.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
		float height = s.y1 - s.y0;
		pose.translate(0, (s.feet - 1) * height / s.scale, 0);
		// lo spazio del riquadro ha y verso il basso: mezzo giro attorno a z riporta il mondo in piedi
		pose.rotate(new Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-s.pitch)).rotateY((float) Math.toRadians(s.yaw)));
		if (s.player != null) {
			s.player.bodyRot = 180;
			mc.getEntityRenderDispatcher().submit(s.player, new CameraRenderState(), 0, 0, 0, pose, collector);
		}
		for (Placed p : s.meshes) {
			pose.pushPose();
			pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
			pose.mulPose(p.transform);
			CosmeticLayer.submitMesh(pose, collector, p.mesh, CosmeticLayer.clock(), CosmeticLayer.FULL_BRIGHT);
			pose.popPose();
		}
		CosmeticLayer.inGui = false;
	}

	@Override
	protected String getTextureLabel() {
		return "buzclient stage";
	}
}
