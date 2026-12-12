package dev.buzclient.core.setting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class SettingsTest {
	@Test
	void numberClampsAndSnapsToStep() {
		NumberSetting s = new NumberSetting("scale", "k", 1.0, 0.5, 3.0, 0.05);
		s.set(10.0);
		assertEquals(3.0, s.get());
		s.set(0.1);
		assertEquals(0.5, s.get());
		s.set(1.234);
		assertEquals(1.25, s.get());
		s.set(Double.NaN);
		assertEquals(1.0, s.get());
	}

	@Test
	void numberIgnoresInvalidJson() {
		NumberSetting s = new NumberSetting("scale", "k", 1.0, 0.5, 3.0, 0.05);
		s.fromJson(new JsonPrimitive("abc"));
		assertEquals(1.0, s.get());
		s.fromJson(new JsonPrimitive(2.0));
		assertEquals(2.0, s.get());
	}

	@Test
	void colorHexRoundTrip() {
		assertEquals("#80FF00AA", ColorSetting.toHex(0x80FF00AA));
		assertEquals(0xFF112233, ColorSetting.parseHex("#112233"));
		assertEquals(0x80FF00AA, ColorSetting.parseHex("80FF00AA"));
		assertNull(ColorSetting.parseHex("#12"));
		assertNull(ColorSetting.parseHex("#GGGGGG"));
		ColorSetting c = new ColorSetting("c", "k", 0xFFFFFFFF);
		c.fromJson(c.toJson());
		assertEquals(0xFFFFFFFF, c.argb());
	}

	@Test
	void modeRejectsUnknownValues() {
		ModeSetting m = new ModeSetting("layout", "k", "card", List.of("compact", "card", "lyrics"));
		m.fromJson(new JsonPrimitive("nope"));
		assertEquals("card", m.get());
		m.cycle();
		assertEquals("lyrics", m.get());
		m.cycle();
		assertEquals("compact", m.get());
	}

	@Test
	void listenersFireOnlyOnRealChange() {
		BoolSetting b = new BoolSetting("b", "k", false);
		AtomicInteger calls = new AtomicInteger();
		b.onChange(v -> calls.incrementAndGet());
		b.set(false);
		b.set(true);
		b.set(true);
		b.toggle();
		assertEquals(2, calls.get());
	}
}
