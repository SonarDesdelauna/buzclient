package dev.buzclient.music;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class MetadataNormalizerTest {
	static Stream<Arguments> cases() {
		return Stream.of(
				// titolo, artista, album, sorgente → titolo atteso, artista atteso, album atteso
				// YouTube / browser
				Arguments.of("Rick Astley - Never Gonna Give You Up (Official Music Video)", "Rick Astley", "", "chrome", "Never Gonna Give You Up", "Rick Astley", ""),
				Arguments.of("Dua Lipa - Levitating (Official Video) [4K]", "Dua Lipa", "", "msedge", "Levitating", "Dua Lipa", ""),
				Arguments.of("Adele - Hello", "AdeleVEVO", "", "chrome", "Hello", "Adele", ""),
				Arguments.of("Blinding Lights", "The Weeknd - Topic", "", "chrome", "Blinding Lights", "The Weeknd", ""),
				Arguments.of("Coldplay - Yellow (Official Video)", "", "", "firefox", "Yellow", "Coldplay", ""),
				Arguments.of("Eminem - Lose Yourself [HD]", "EminemMusic", "", "Brave", "Lose Yourself", "Eminem", ""),
				Arguments.of("Måneskin - ZITTI E BUONI (Testo)", "Måneskin", "", "chrome", "ZITTI E BUONI", "Måneskin", ""),
				Arguments.of("Bad Bunny - Tití Me Preguntó (Video Oficial)", "Bad Bunny", "", "chrome", "Tití Me Preguntó", "Bad Bunny", ""),
				Arguments.of("Daft Punk - Get Lucky (Audio) ft. Pharrell Williams", "Daft Punk", "", "chrome", "Get Lucky", "Daft Punk", ""),
				Arguments.of("Queen – Bohemian Rhapsody (Official Video Remastered)", "Queen Official", "", "chrome", "Bohemian Rhapsody", "Queen", ""),
				Arguments.of("Billie Eilish - bad guy (Lyrics)", "7clouds", "", "chrome", "bad guy", "Billie Eilish", ""),
				Arguments.of("Avicii - Wake Me Up | Lyrics", "Lyrics Channel", "", "chrome", "Wake Me Up", "Avicii", ""),
				Arguments.of("Imagine Dragons - Believer (Lyric Video)", "ImagineDragons", "", "chrome", "Believer", "Imagine Dragons", ""),
				Arguments.of("Ed Sheeran - Shape of You [Official Lyric Video]", "Ed Sheeran", "", "chrome", "Shape of You", "Ed Sheeran", ""),
				Arguments.of("Mahmood, BLANCO - Brividi (Visualizer)", "Mahmood", "", "chrome", "Brividi", "Mahmood, BLANCO", ""),
				Arguments.of("Calvin Harris - Summer (Official Audio) 【HD】", "CalvinHarrisVEVO", "", "chrome", "Summer", "Calvin Harris", ""),
				Arguments.of("\"Hurt\" - Johnny Cash", "", "", "chrome", "Johnny Cash", "\"Hurt\"", ""),
				Arguments.of("IL DECLINO di HUSSAIN, EX MEMBRO della TEK HOUSE !", "Teknoyd Live", "", "Brave", "IL DECLINO di HUSSAIN, EX MEMBRO della TEK HOUSE !", "Teknoyd Live", ""),
				Arguments.of("Lofi beats to study to", "Lofi Girl", "", "chrome", "Lofi beats to study to", "Lofi Girl", ""),
				// Spotify
				Arguments.of("Here Comes The Sun - Remastered 2009", "The Beatles", "Abbey Road", "Spotify.exe", "Here Comes The Sun", "The Beatles", "Abbey Road"),
				Arguments.of("Blinding Lights", "The Weeknd", "After Hours", "Spotify.exe", "Blinding Lights", "The Weeknd", "After Hours"),
				Arguments.of("Stay (with Justin Bieber)", "The Kid LAROI", "F*CK LOVE 3", "Spotify.exe", "Stay", "The Kid LAROI", "F*CK LOVE 3"),
				Arguments.of("Sunflower (feat. Swae Lee)", "Post Malone", "Hollywood's Bleeding", "Spotify.exe", "Sunflower", "Post Malone", "Hollywood's Bleeding"),
				Arguments.of("Anti-Hero", "Taylor Swift", "Midnights", "Spotify.exe", "Anti-Hero", "Taylor Swift", "Midnights"),
				Arguments.of("Hotel California - 2013 Remaster", "Eagles", "Hotel California", "Spotify.exe", "Hotel California", "Eagles", "Hotel California"),
				Arguments.of("Viva La Vida", "Coldplay", "Viva La Vida or Death and All His Friends", "Spotify.exe", "Viva La Vida", "Coldplay", "Viva La Vida or Death and All His Friends"),
				// Apple Music
				Arguments.of("Dior", "MK & CHRYSTAL — Dior - Single", "", "AppleInc.AppleMusicWin_nzyj5cx40ttqa!App", "Dior", "MK & CHRYSTAL", "Dior"),
				Arguments.of("Flowers", "Miley Cyrus — Endless Summer Vacation", "", "AppleInc.AppleMusicWin_x!App", "Flowers", "Miley Cyrus", "Endless Summer Vacation"),
				Arguments.of("As It Was", "Harry Styles — As It Was - EP", "", "AppleInc.AppleMusicWin_x!App", "As It Was", "Harry Styles", "As It Was"),
				Arguments.of("Cruel Summer", "Taylor Swift", "Lover", "AppleInc.AppleMusicWin_x!App", "Cruel Summer", "Taylor Swift", "Lover"),
				// spazi e casi limite
				Arguments.of("  Song   Title  ", "  Artist ", "", "Spotify.exe", "Song Title", "Artist", ""),
				Arguments.of("(Official Video)", "Someone", "", "chrome", "(Official Video)", "Someone", ""),
				Arguments.of("Track", null, null, null, "Track", "", ""));
	}

	@ParameterizedTest
	@MethodSource("cases")
	void normalizes(String title, String artist, String album, String source, String eTitle, String eArtist, String eAlbum) {
		MetadataNormalizer.Result r = MetadataNormalizer.normalize(title, artist, album, source);
		assertEquals(new MetadataNormalizer.Result(eTitle, eArtist, eAlbum), r, () -> "input: " + title + " / " + artist);
	}
}
