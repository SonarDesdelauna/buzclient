package dev.buzclient.core.hud;

/** I 9 punti di ancoraggio di un elemento HUD. (fx, fy) è la frazione dello schermo e dell'elemento. */
public enum HudAnchor {
	TOP_LEFT(0f, 0f), TOP_CENTER(0.5f, 0f), TOP_RIGHT(1f, 0f),
	MIDDLE_LEFT(0f, 0.5f), CENTER(0.5f, 0.5f), MIDDLE_RIGHT(1f, 0.5f),
	BOTTOM_LEFT(0f, 1f), BOTTOM_CENTER(0.5f, 1f), BOTTOM_RIGHT(1f, 1f);

	public final float fx;
	public final float fy;

	HudAnchor(float fx, float fy) {
		this.fx = fx;
		this.fy = fy;
	}

	/** L'ancora più vicina al centro di un elemento, usata quando lo si trascina nell'editor. */
	public static HudAnchor nearest(float centerX, float centerY, float screenW, float screenH) {
		int col = centerX < screenW / 3f ? 0 : centerX > screenW * 2f / 3f ? 2 : 1;
		int row = centerY < screenH / 3f ? 0 : centerY > screenH * 2f / 3f ? 2 : 1;
		return values()[row * 3 + col];
	}
}
