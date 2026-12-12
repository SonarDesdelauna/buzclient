package dev.buzclient.sync;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class FriendsTest {
	private static JsonObject json(String s) {
		return JsonParser.parseString(s).getAsJsonObject();
	}

	private static final String LIST = """
			{"t":"friends","friends":[
			 {"uuid":"b","name":"Bob","status":"friend","online":true,"mc":"1.21.11","where":"server","server":"play.example.net"},
			 {"uuid":"c","name":"carl","status":"outgoing"},
			 {"uuid":"d","name":"Dana","status":"friend","online":false},
			 {"uuid":"e","name":"Eve","status":"incoming"}]}""";

	@Test
	void theListPutsRequestsFirstThenOnlineFriends() {
		Friends f = new Friends();
		assertNull(f.apply(json(LIST), 0));
		assertEquals(java.util.List.of("e", "b", "d", "c"), f.list().stream().map(Friends.Friend::uuid).toList());
		assertTrue(f.get("b").canJoin());
		assertFalse(f.get("d").canJoin());
		assertEquals(1, f.badge());
	}

	@Test
	void newRequestsAcceptedRequestsAndFriendsComingOnlineAreAnnounced() {
		Friends f = new Friends();
		f.apply(json(LIST), 0);
		var e = f.apply(json("{\"t\":\"friends\",\"friends\":[{\"uuid\":\"c\",\"name\":\"carl\",\"status\":\"friend\",\"online\":true}]}"), 0);
		assertEquals("accepted", e.kind());
		e = f.apply(json("{\"t\":\"friends\",\"friends\":[{\"uuid\":\"c\",\"name\":\"carl\",\"status\":\"friend\"},{\"uuid\":\"z\",\"name\":\"Zed\",\"status\":\"incoming\"}]}"), 0);
		assertEquals("request", e.kind());
		assertEquals("Zed", e.name());
		e = f.apply(json("{\"t\":\"friend\",\"uuid\":\"c\",\"name\":\"carl\",\"status\":\"friend\",\"online\":true,\"where\":\"menu\"}"), 0);
		assertEquals("online", e.kind());
	}

	@Test
	void messagesAndInvitesOnlyFromFriends() {
		Friends f = new Friends();
		f.apply(json(LIST), 0);
		assertEquals("dm", f.apply(json("{\"t\":\"dm\",\"from\":\"b\",\"name\":\"Bob\",\"text\":\"ciao\"}"), 5).kind());
		assertNull(f.apply(json("{\"t\":\"dm\",\"from\":\"x\",\"name\":\"X\",\"text\":\"spam\"}"), 5));
		f.apply(json("{\"t\":\"dm_sent\",\"to\":\"b\",\"text\":\"ehi\",\"ok\":false}"), 6);
		assertEquals(2, f.chat("b").size());
		assertFalse(f.chat("b").get(1).delivered());
		assertEquals(2, f.badge());
		f.read("b");
		assertEquals("invite", f.apply(json("{\"t\":\"invite\",\"uuid\":\"b\",\"server\":\"mc.example.org\"}"), 7).kind());
		assertEquals("mc.example.org", f.invite("b").server());
		f.dropInvite("b");
		assertNull(f.invite("b"));
	}

	@Test
	void messagesAreCleaned() {
		assertEquals("ciao cBob", Friends.cleanMessage("  ciao \u00a7cBob\u0007 "));
		assertEquals(256, Friends.cleanMessage("x".repeat(300)).length());
	}
}
