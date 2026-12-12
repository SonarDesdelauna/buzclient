package dev.buzclient.mixin;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.UnbakedGlyph;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Caricamento dei font molto più veloce con le pack dei server. Il gioco, per ogni lettera di tutti i font della pack,
 * interroga uno dopo l'altro tutti i fornitori di caratteri: con pack che hanno tanti font personalizzati sono decine di
 * milioni di controlli sul thread che disegna, e il gioco si blocca per secondi all'entrata nel server. Qui ogni fornitore
 * guarda solo le lettere che ha davvero, nello stesso ordine: per ogni lettera vince sempre il primo fornitore che la
 * ha, quindi il risultato è lo stesso.
 */
@Mixin(FontSet.class)
public abstract class FontSetMixin {
	@Shadow
	@Final
	private Int2ObjectMap<IntList> glyphsByWidth;

	/** Fornitori scelti per cui l'elenco delle lettere per larghezza non è ancora stato calcolato. */
	@org.spongepowered.asm.mixin.Unique
	private List<GlyphProvider> buzclient$pending;

	/**
	 * Scelta dei fornitori senza scorrere tutte le lettere: si tengono tutti quelli attivi, nello stesso ordine. Per
	 * ogni lettera vince comunque il primo fornitore che la ha, quindi il testo è identico; un fornitore coperto del
	 * tutto dai precedenti resta nell'elenco ma non viene mai scelto. L'elenco delle lettere per larghezza (serve solo
	 * al testo "offuscato") si calcola la prima volta che serve: con Unifont sono decine di migliaia di lettere per
	 * ogni font, e il gioco lo rifaceva per ogni font a ogni caricamento delle risorse.
	 */
	@Inject(method = "selectProviders", at = @At("HEAD"), cancellable = true)
	private void buzclient$fastSelect(List<GlyphProvider.Conditional> providers, Set<FontOption> options, CallbackInfoReturnable<List<GlyphProvider>> cir) {
		List<GlyphProvider> selected = new ArrayList<>();
		for (GlyphProvider.Conditional conditional : providers) {
			if (conditional.filter().apply(options)) {
				selected.add(conditional.provider());
			}
		}
		buzclient$pending = selected;
		if (CHECK) {
			buzclient$widths();
		}
		cir.setReturnValue(selected);
	}

	@Inject(method = "getRandomGlyph", at = @At("HEAD"))
	private void buzclient$lazyWidths(net.minecraft.util.RandomSource random, int width, CallbackInfoReturnable<?> cir) {
		buzclient$widths();
	}

	@org.spongepowered.asm.mixin.Unique
	private void buzclient$widths() {
		List<GlyphProvider> selected = buzclient$pending;
		if (selected == null) {
			return;
		}
		buzclient$pending = null;
		glyphsByWidth.clear();
		IntSet taken = new IntOpenHashSet();
		for (GlyphProvider provider : selected) {
			provider.getSupportedGlyphs().forEach(codepoint -> {
				if (!taken.add(codepoint)) {
					return;
				}
				UnbakedGlyph glyph = provider.getGlyph(codepoint);
				if (glyph == null) {
					taken.remove(codepoint);
					return;
				}
				if (glyph.info() != SpecialGlyphs.MISSING) {
					glyphsByWidth.computeIfAbsent(Mth.ceil(glyph.info().getAdvance(false)), w -> new IntArrayList()).add(codepoint);
				}
			});
		}
		if (CHECK) {
			check(selected);
		}
	}

	/** Solo prove (BUZ_DEBUG_FONTCHECK): rifà il conto come il gioco e segnala ogni differenza. */
	private static final boolean CHECK = System.getenv("BUZ_DEBUG_FONTCHECK") != null;

	private void check(List<GlyphProvider> selected) {
		IntSet all = new IntOpenHashSet();
		selected.forEach(p -> all.addAll(p.getSupportedGlyphs()));
		Set<GlyphProvider> used = new HashSet<>();
		java.util.Map<Integer, java.util.TreeSet<Integer>> widths = new java.util.HashMap<>();
		all.forEach(codepoint -> {
			for (GlyphProvider p : selected) {
				UnbakedGlyph glyph = p.getGlyph(codepoint);
				if (glyph != null) {
					used.add(p);
					if (glyph.info() != SpecialGlyphs.MISSING) {
						widths.computeIfAbsent(Mth.ceil(glyph.info().getAdvance(false)), w -> new java.util.TreeSet<>()).add(codepoint);
					}
					break;
				}
			}
		});
		java.util.Map<Integer, java.util.TreeSet<Integer>> mine = new java.util.HashMap<>();
		glyphsByWidth.forEach((w, list) -> mine.put(w, new java.util.TreeSet<>(list)));
		boolean same = widths.equals(mine);
		dev.buzclient.BuzClient.LOG.info("[FONTCHECK] {} fornitori, {} lettere: {}", selected.size(), all.size(), same ? "uguale" : "DIVERSO");
	}
}
