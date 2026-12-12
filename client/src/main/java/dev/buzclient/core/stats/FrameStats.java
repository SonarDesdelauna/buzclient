package dev.buzclient.core.stats;

import java.util.Arrays;

/**
 * Tempi degli ultimi fotogrammi (finestra mobile) da cui ricavare FPS minimi, medi e "1% low".
 * L'1% low è la media degli FPS calcolata sull'1% dei fotogrammi più lenti.
 */
public final class FrameStats {
	public record Result(int min, int avg, int low1) {
		public static final Result EMPTY = new Result(0, 0, 0);
	}

	private final long windowNs;
	private final long[] frames;
	private int start;
	private int size;
	private long total;

	public FrameStats(long windowNs, int capacity) {
		this.windowNs = windowNs;
		this.frames = new long[capacity];
	}

	/** Aggiunge la durata di un fotogramma in nanosecondi. */
	public void add(long frameNs) {
		if (frameNs <= 0) {
			return;
		}
		if (size == frames.length) {
			total -= frames[start];
			start = (start + 1) % frames.length;
			size--;
		}
		frames[(start + size) % frames.length] = frameNs;
		size++;
		total += frameNs;
		while (size > 1 && total - frames[start] >= windowNs) {
			total -= frames[start];
			start = (start + 1) % frames.length;
			size--;
		}
	}

	public int size() {
		return size;
	}

	public Result compute() {
		if (size == 0) {
			return Result.EMPTY;
		}
		long[] copy = new long[size];
		for (int i = 0; i < size; i++) {
			copy[i] = frames[(start + i) % frames.length];
		}
		Arrays.sort(copy);
		long slowest = copy[size - 1];
		int worstCount = Math.max(1, (int) Math.ceil(size * 0.01));
		long worstSum = 0;
		for (int i = size - worstCount; i < size; i++) {
			worstSum += copy[i];
		}
		int min = (int) Math.round(1e9 / slowest);
		int avg = (int) Math.round(size * 1e9 / total);
		int low = (int) Math.round(worstCount * 1e9 / worstSum);
		return new Result(min, avg, low);
	}
}
