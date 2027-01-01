package com.prettyopponenthpbar;

import javax.annotation.Nullable;
import lombok.Getter;
import lombok.Setter;
import net.runelite.api.Actor;

/**
 * The opponent being shown, as of when its health was last known.
 */
class Opponent
{
	static final int FADE_OUT_TIME = 600;

	@Getter
	private final Actor actor;
	@Getter
	private final HealthBar healthBar;
	@Getter
	private String name;
	@Getter
	private String healthText;
	@Getter
	@Setter
	private boolean slayerTarget;

	private boolean fadingOut;
	private long fadeOutTime;

	Opponent(Actor actor, double initialHealth)
	{
		this.actor = actor;
		this.healthBar = new HealthBar(initialHealth);
	}

	/**
	 * Updates the opponent's health, and shows it fully again if it had started to fade out.
	 *
	 * @param healthRatio the opponent's health, out of {@code healthScale}
	 * @param maxHitpoints the opponent's hitpoints at full health, if known
	 */
	void update(String name, int healthRatio, int healthScale, @Nullable Integer maxHitpoints, long now)
	{
		final double health = (double) healthRatio / healthScale;
		this.name = name;
		healthText = maxHitpoints == null
			? Math.round(health * 100) + "%"
			: estimateHitpoints(healthRatio, healthScale, maxHitpoints) + "/" + maxHitpoints;
		healthBar.setHealth(health, now);
		fadingOut = false;
	}

	/**
	 * Starts fading out, unless it already has.
	 */
	void fadeOut(long now)
	{
		if (!fadingOut)
		{
			fadingOut = true;
			fadeOutTime = now;
		}
	}

	/**
	 * From 1 when fully shown, to 0 once it has faded out.
	 */
	double opacityAt(long now)
	{
		return fadingOut ? Math.max(0, 1 - (double) (now - fadeOutTime) / FADE_OUT_TIME) : 1;
	}

	/**
	 * Estimates an opponent's hitpoints, in the same way as RuneLite's Opponent Information plugin.
	 * <p>
	 * The server only sends {@code ratio = 1 + (scale - 1) * hitpoints / max}, rounded down, or 0 when dead.
	 * This is the middle of the range of hitpoints that give that ratio, which is exact if max is less than scale.
	 */
	static int estimateHitpoints(int ratio, int scale, int max)
	{
		if (ratio == 0)
		{
			return 0;
		}

		int lowest = 1;
		int highest = max;
		if (scale > 1)
		{
			final int steps = scale - 1;
			lowest = Math.max(lowest, (max * (ratio - 1) + steps - 1) / steps);
			highest = Math.min(highest, (max * ratio - 1) / steps);
		}
		return (lowest + highest + 1) / 2;
	}
}
