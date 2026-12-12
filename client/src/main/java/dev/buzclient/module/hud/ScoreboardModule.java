package dev.buzclient.module.hud;

import dev.buzclient.core.hud.HudAnchor;
import dev.buzclient.core.hud.HudModule;
import dev.buzclient.core.hud.HudPosition;
import dev.buzclient.core.setting.BoolSetting;
import dev.buzclient.core.setting.ColorSetting;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
//? if >=26.1
import net.minecraft.world.scores.TeamColor;

/**
 * Sostituisce la scoreboard laterale di Minecraft quando è attivo: posizione e scala libere,
 * numeri rossi nascondibili, colori di sfondo personalizzati. Disattivato = scoreboard originale.
 */
public final class ScoreboardModule extends HudModule {
	private static final Comparator<PlayerScoreEntry> ORDER = Comparator.comparing(PlayerScoreEntry::value)
			.reversed()
			.thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);
	private static final int LINE = 9;
	private static final int TITLE_GAP = 2;

	private record Line(Component name, Component score) {
	}

	private final BoolSetting hideNumbers;
	private final ColorSetting titleBackground;
	private final List<Line> lines = new ArrayList<>();
	private Component title = Component.empty();
	private int width;
	private long lastRefresh;
	private boolean stale = true;
	private boolean lastEditing;

	public ScoreboardModule() {
		super("scoreboard", false, new HudPosition(HudAnchor.MIDDLE_RIGHT, -0.003f, 0f));
		this.hideNumbers = add(new BoolSetting("hide_numbers", "buzclient.setting.hide_numbers", false));
		this.titleBackground = add(new ColorSetting("title_background", "buzclient.setting.title_background", 0x66000000));
		this.backgroundColor.changeDefault(0x4C000000);
		this.shadow.changeDefault(false);
	}

	/** La scoreboard da mostrare: quella del colore della squadra del giocatore o quella laterale. */
	private static Objective objective(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return null;
		}
		Scoreboard sb = mc.level.getScoreboard();
		PlayerTeam team = sb.getPlayersTeam(mc.player.getScoreboardName());
		if (team != null) {
			//? if >=26.1 {
			Optional<TeamColor> color = team.getColor();
			if (color.isPresent()) {
				Objective o = sb.getDisplayObjective(color.get().displaySlot());
			//?} else {
			/*DisplaySlot slot = DisplaySlot.teamColorToSlot(team.getColor());
			if (slot != null) {
				Objective o = sb.getDisplayObjective(slot);
			*///?}
				if (o != null) {
					return o;
				}
			}
		}
		return sb.getDisplayObjective(DisplaySlot.SIDEBAR);
	}

	private void refresh(Minecraft mc) {
		long now = net.minecraft.util.Util.getMillis();
		boolean ed = editing();
		if (!stale && now - lastRefresh < 100 && ed == lastEditing) {
			return;
		}
		stale = false;
		lastEditing = ed;
		lastRefresh = now;
		lines.clear();
		Objective objective = objective(mc);
		if (objective == null) {
			if (editing()) {
				title = Component.literal("BuzClient");
				for (int i = 0; i < 5; i++) {
					lines.add(new Line(Component.literal(i == 0 ? "play.example.net" : "Line " + (5 - i)),
							Component.literal(String.valueOf(i)).withStyle(net.minecraft.ChatFormatting.RED)));
				}
			} else {
				title = Component.empty();
			}
		} else {
			Scoreboard sb = objective.getScoreboard();
			NumberFormat format = objective.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
			title = objective.getDisplayName();
			sb.listPlayerScores(objective).stream()
					.filter(e -> !e.isHidden())
					.sorted(ORDER)
					.limit(15)
					.forEach(e -> lines.add(new Line(
							PlayerTeam.formatNameForTeam(sb.getPlayersTeam(e.owner()), e.ownerName()),
							e.formatValue(format))));
		}
		int w = font().width(title);
		int spacer = font().width(": ");
		for (Line l : lines) {
			int sw = hideNumbers.get() ? 0 : font().width(l.score());
			w = Math.max(w, font().width(l.name()) + (sw > 0 ? spacer + sw : 0));
		}
		width = w;
	}

	@Override
	public boolean shouldRender(Minecraft mc) {
		refresh(mc);
		return !lines.isEmpty() || !title.getString().isEmpty();
	}

	@Override
	public int contentWidth(Minecraft mc) {
		refresh(mc);
		return width;
	}

	@Override
	public int contentHeight(Minecraft mc) {
		refresh(mc);
		return LINE + TITLE_GAP + lines.size() * LINE - 1;
	}

	@Override
	protected void renderContent(GuiGraphicsExtractor g, Minecraft mc, boolean preview) {
		refresh(mc);
		int w = width;
		// banda del titolo che copre anche il padding superiore e laterale
		g.fill(-PADDING, -PADDING, w + PADDING, LINE + 1, titleBackground.argb());
		int tw = font().width(title);
		g.text(font(), title, (w - tw) / 2, 0, textColor.argb(), shadow.get());
		int y = LINE + TITLE_GAP;
		for (Line l : lines) {
			g.text(font(), l.name(), 0, y, textColor.argb(), shadow.get());
			if (!hideNumbers.get()) {
				g.text(font(), l.score(), w - font().width(l.score()), y, textColor.argb(), shadow.get());
			}
			y += LINE;
		}
	}
}
