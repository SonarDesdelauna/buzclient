package dev.buzclient.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TitleThemeTest {
	private static TitleTheme on(int month, int day) {
		return TitleTheme.forDate(LocalDate.of(2026, month, day));
	}

	@Test
	void seguePeriodoDellAnno() {
		assertEquals(TitleTheme.AUTUMN, on(11, 30));
		assertEquals(TitleTheme.CHRISTMAS, on(12, 1));
		assertEquals(TitleTheme.CHRISTMAS, on(1, 6));
		assertEquals(TitleTheme.WINTER, on(1, 7));
		assertEquals(TitleTheme.SPRING, on(3, 1));
		assertEquals(TitleTheme.SUMMER, on(8, 31));
		assertEquals(TitleTheme.AUTUMN, on(10, 14));
		assertEquals(TitleTheme.HALLOWEEN, on(10, 31));
		assertEquals(TitleTheme.AUTUMN, on(11, 3));
	}
}
