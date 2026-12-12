package dev.buzclient.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class EventBusTest {
	record Ping(int n) implements Event {
	}

	record Other() implements Event {
	}

	@Test
	void deliversOnlyToMatchingType() {
		EventBus bus = new EventBus();
		List<Integer> got = new ArrayList<>();
		bus.subscribe(Ping.class, e -> got.add(e.n()));
		bus.post(new Ping(1));
		bus.post(new Other());
		bus.post(new Ping(2));
		assertEquals(List.of(1, 2), got);
	}

	@Test
	void higherPriorityRunsFirstAndOrderIsStable() {
		EventBus bus = new EventBus();
		List<String> order = new ArrayList<>();
		bus.subscribe(Ping.class, 0, e -> order.add("a0"));
		bus.subscribe(Ping.class, 10, e -> order.add("b10"));
		bus.subscribe(Ping.class, 0, e -> order.add("c0"));
		bus.subscribe(Ping.class, 5, e -> order.add("d5"));
		bus.post(new Ping(0));
		assertEquals(List.of("b10", "d5", "a0", "c0"), order);
	}

	@Test
	void unsubscribeStopsDelivery() {
		EventBus bus = new EventBus();
		List<Integer> got = new ArrayList<>();
		EventBus.Subscription sub = bus.subscribe(Ping.class, e -> got.add(e.n()));
		bus.post(new Ping(1));
		sub.unsubscribe();
		bus.post(new Ping(2));
		assertEquals(List.of(1), got);
		assertEquals(0, bus.listenerCount(Ping.class));
	}

	@Test
	void failingHandlerDoesNotBreakOthers() {
		EventBus bus = new EventBus();
		List<Integer> got = new ArrayList<>();
		bus.subscribe(Ping.class, 1, e -> {
			throw new IllegalStateException("boom");
		});
		bus.subscribe(Ping.class, 0, e -> got.add(e.n()));
		bus.post(new Ping(7));
		assertEquals(List.of(7), got);
	}
}
