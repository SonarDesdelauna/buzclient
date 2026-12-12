package dev.buzclient.render;

/**
 * Da Minecraft 26.x l'input passa da SDL: sinistro = 1, centrale = 2, destro = 3 (con GLFW erano 0, 2, 1).
 * Tutta la GUI di BuzClient usa la numerazione classica (0 sinistro, 1 destro, 2 centrale): questa funzione
 * converte una volta sola, dove arriva l'evento.
 */
public final class MouseButtons {
	public static final int LEFT = 0;
	public static final int RIGHT = 1;
	public static final int MIDDLE = 2;
	/** Il tasto sinistro come lo numera il gioco (SDL da 26.x, GLFW sulla 1.21). */
	//? if >=26.1 {
	public static final int INPUT_LEFT = 1;
	//?} else
	/*public static final int INPUT_LEFT = 0;*/

	private MouseButtons() {
	}

	public static int fromInput(int sdlButton) {
		//? if >=26.1 {
		return switch (sdlButton) {
			case 1 -> LEFT;
			case 2 -> MIDDLE;
			case 3 -> RIGHT;
			default -> sdlButton + 10; // pulsanti laterali: mai scambiati per sinistro/destro
		};
		//?} else {
		/*// la 1.21 usa ancora GLFW: 0 sinistro, 1 destro, 2 centrale, cioè già la numerazione classica
		return sdlButton <= 2 ? sdlButton : sdlButton + 10;
		*///?}
	}
}
