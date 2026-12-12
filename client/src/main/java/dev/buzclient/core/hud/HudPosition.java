package dev.buzclient.core.hud;

import com.google.gson.JsonObject;

/**
 * Posizione di un elemento HUD indipendente dalla risoluzione: un'ancora più uno scostamento
 * espresso in frazione della dimensione dello schermo. Così un elemento in basso a destra resta
 * in basso a destra anche cambiando finestra, fullscreen o GUI scale.
 */
public final class HudPosition {
	private HudAnchor anchor;
	private float offsetX;
	private float offsetY;

	public HudPosition(HudAnchor anchor, float offsetX, float offsetY) {
		this.anchor = anchor;
		this.offsetX = offsetX;
		this.offsetY = offsetY;
	}

	public HudAnchor anchor() {
		return anchor;
	}

	public float offsetX() {
		return offsetX;
	}

	public float offsetY() {
		return offsetY;
	}

	/** Imposta direttamente ancora e scostamenti (usato da annulla/ripristina nell'editor HUD). */
	public void set(HudAnchor anchor, float offsetX, float offsetY) {
		this.anchor = anchor;
		this.offsetX = offsetX;
		this.offsetY = offsetY;
	}

	/** Coordinata X in pixel (GUI scaled) del bordo sinistro dell'elemento, già limitata allo schermo. */
	public int resolveX(int screenW, int elementW) {
		float x = anchor.fx * screenW + offsetX * screenW - anchor.fx * elementW;
		return clamp(Math.round(x), 0, Math.max(0, screenW - elementW));
	}

	/** Coordinata Y in pixel (GUI scaled) del bordo superiore dell'elemento, già limitata allo schermo. */
	public int resolveY(int screenH, int elementH) {
		float y = anchor.fy * screenH + offsetY * screenH - anchor.fy * elementH;
		return clamp(Math.round(y), 0, Math.max(0, screenH - elementH));
	}

	/** Imposta la posizione da coordinate assolute (es. dopo un drag), scegliendo l'ancora più vicina. */
	public void setFromAbsolute(int x, int y, int elementW, int elementH, int screenW, int screenH) {
		anchor = HudAnchor.nearest(x + elementW / 2f, y + elementH / 2f, screenW, screenH);
		offsetX = (x + anchor.fx * elementW - anchor.fx * screenW) / screenW;
		offsetY = (y + anchor.fy * elementH - anchor.fy * screenH) / screenH;
	}

	public JsonObject toJson() {
		JsonObject o = new JsonObject();
		o.addProperty("anchor", anchor.name());
		o.addProperty("x", offsetX);
		o.addProperty("y", offsetY);
		return o;
	}

	public void fromJson(JsonObject o) {
		try {
			HudAnchor a = HudAnchor.valueOf(o.get("anchor").getAsString());
			float x = o.get("x").getAsFloat();
			float y = o.get("y").getAsFloat();
			if (Float.isFinite(x) && Float.isFinite(y)) {
				anchor = a;
				offsetX = x;
				offsetY = y;
			}
		} catch (RuntimeException ignored) {
			// config danneggiata: si mantiene la posizione corrente
		}
	}

	private static int clamp(int v, int min, int max) {
		return Math.max(min, Math.min(max, v));
	}
}
