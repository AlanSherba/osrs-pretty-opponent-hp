package com.prettyopponenthpbar;

import lombok.Getter;
import net.runelite.api.Constants;

/**
 * How full an opponent's health bar is, and the damage that is still draining from it.
 * All amounts are from 0 to 1, and all times are in milliseconds.
 */
class HealthBar
{
	// Damage holds still so that the full hit can be seen, and then drains
	static final int HOLD_TIME = Constants.GAME_TICK_LENGTH / 4;
	static final int DRAIN_TIME = Constants.GAME_TICK_LENGTH / 4;

	// Stylized animations are limited to 25 FPS to better blend in with the game's own low FPS animations
	static final int FRAME_TIME = 1000 / 25;

	// Hits for more than this much of the opponent's max health count as big damage, as do max hits
	private static final double BIG_DAMAGE = 0.5;

	@Getter
	private double health;
	@Getter
	private boolean bigDamage;

	// Where the recent damage ended on the bar when it was taken, and when that was
	private double damageEnd;
	private long damageTime;

	HealthBar(double health)
	{
		this.health = health;
		this.damageEnd = health;
	}

	void setHealth(double newHealth, long now)
	{
		if (newHealth == health)
		{
			return;
		}

		// If earlier damage is still draining, carry on from where it has got to
		damageEnd = Math.max(damageEndAt(now, false), newHealth);
		damageTime = now;
		bigDamage = health - newHealth > BIG_DAMAGE;
		health = newHealth;
	}

	/**
	 * Shows the latest hit as big damage, even if it was too small to change the health bar.
	 */
	void showMaxHit(long now)
	{
		damageEnd = damageEndAt(now, false);
		damageTime = now;
		bigDamage = true;
	}

	/**
	 * Where the recent damage ends on the bar. It starts at the current health, so there is none if they're equal.
	 */
	double damageEndAt(long now, boolean stylized)
	{
		final long drainTime = Math.max(0, timeSinceDamage(now) - HOLD_TIME);
		if (drainTime >= DRAIN_TIME)
		{
			return health;
		}

		return damageEnd - (damageEnd - health) * frameAt(drainTime, stylized) * FRAME_TIME / DRAIN_TIME;
	}

	/**
	 * Which frame an animation is on. Stylized animations stay on each frame until it's time for the next one,
	 * while others move smoothly between them.
	 */
	static double frameAt(long time, boolean stylized)
	{
		final double frame = (double) time / FRAME_TIME;
		return stylized ? Math.floor(frame) : frame;
	}

	long timeSinceDamage(long now)
	{
		return now - damageTime;
	}
}
