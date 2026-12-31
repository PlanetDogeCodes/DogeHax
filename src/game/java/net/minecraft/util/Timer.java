package net.minecraft.util;

import net.minecraft.client.Minecraft;

public class Timer {
	/**
	 * How many full ticks have turned over since the last call to updateTimer(),
	 * capped at 10.
	 */
	public int elapsedTicks;
	public float field_194147_b;
	public float field_194148_c;

	// DogeHax: Timer feature multiplier, 1.0 = normal speed
	public float timerSpeed = 1.0F;

	/**
	 * The time reported by the system clock at the last sync, in milliseconds
	 */
	private long lastSyncSysClock;
	private float field_194149_e;

	public Timer(float tps) {
		this.field_194149_e = 1000.0F / tps;
		this.lastSyncSysClock = Minecraft.getSystemTime();
	}

	/**
	 * Updates all fields of the Timer using the current time
	 */
	public void updateTimer() {
		long i = Minecraft.getSystemTime();
		this.field_194148_c = (float) (i - this.lastSyncSysClock) / this.field_194149_e * this.timerSpeed;
		this.lastSyncSysClock = i;
		this.field_194147_b += this.field_194148_c;
		// DogeHax: cap the catch-up burst at 10 ticks
		if (this.field_194147_b > 10.0F) {
			this.field_194147_b = 10.0F;
		}
		this.elapsedTicks = (int) this.field_194147_b;
		this.field_194147_b -= (float) this.elapsedTicks;
	}
}
