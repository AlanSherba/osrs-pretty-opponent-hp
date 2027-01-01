package com.prettyopponenthpbar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class HealthBarTest
{
	private static final double DELTA = 1e-9;
	private static final long START = 10_000;
	private static final long END = START + HealthBar.HOLD_TIME + HealthBar.DRAIN_TIME;

	private final HealthBar bar = new HealthBar(1);

	@Test
	public void startsWithoutDamage()
	{
		assertEquals(1, bar.getHealth(), DELTA);
		assertEquals(1, bar.damageEndAt(START, false), DELTA);
	}

	@Test
	public void damageHoldsStillThenDrainsSteadily()
	{
		bar.setHealth(0.6, START);

		for (boolean stylized : new boolean[]{true, false})
		{
			assertEquals(0.6, bar.getHealth(), DELTA);
			assertEquals(1, bar.damageEndAt(START, stylized), DELTA);
			assertEquals(1, bar.damageEndAt(START + HealthBar.HOLD_TIME, stylized), DELTA);
			assertTrue(bar.damageEndAt(END - 1, stylized) > 0.6);
			assertEquals(0.6, bar.damageEndAt(END, stylized), DELTA);
			assertEquals(0.6, bar.damageEndAt(END + 60_000, stylized), DELTA);
		}
		assertEquals(0.8, bar.damageEndAt(START + HealthBar.HOLD_TIME + HealthBar.DRAIN_TIME / 2, false), DELTA);
	}

	@Test
	public void stylizedDamageDrainsAt25Fps()
	{
		bar.setHealth(0.6, START);

		// Drains by the same amount every 40ms, and doesn't move in between
		final long drainStart = START + HealthBar.HOLD_TIME;
		assertEquals(1, bar.damageEndAt(drainStart + 39, true), DELTA);
		assertEquals(1 - 0.4 * 40 / 150, bar.damageEndAt(drainStart + 40, true), DELTA);
		assertEquals(1 - 0.4 * 40 / 150, bar.damageEndAt(drainStart + 79, true), DELTA);
		assertEquals(1 - 0.4 * 80 / 150, bar.damageEndAt(drainStart + 80, true), DELTA);
		assertEquals(1 - 0.4 * 120 / 150, bar.damageEndAt(END - 1, true), DELTA);
	}

	@Test
	public void unchangedHealthDoesNotRestartDrain()
	{
		bar.setHealth(0.6, START);
		bar.setHealth(0.6, START + HealthBar.HOLD_TIME);

		assertEquals(0.6, bar.damageEndAt(END, false), DELTA);
	}

	@Test
	public void newDamageCarriesOnFromDrainingDamage()
	{
		bar.setHealth(0.6, START);
		final long secondHit = START + HealthBar.HOLD_TIME + HealthBar.DRAIN_TIME / 2;
		bar.setHealth(0.4, secondHit);

		assertEquals(0.8, bar.damageEndAt(secondHit, false), DELTA);
		assertEquals(0.4, bar.damageEndAt(secondHit + HealthBar.HOLD_TIME + HealthBar.DRAIN_TIME, false), DELTA);
	}

	@Test
	public void onlyHitsOverHalfAreBig()
	{
		bar.setHealth(0.5, START);
		assertFalse(bar.isBigDamage());

		final HealthBar otherBar = new HealthBar(1);
		otherBar.setHealth(0.45, START);
		assertTrue(otherBar.isBigDamage());
		otherBar.setHealth(0.4, END);
		assertFalse(otherBar.isBigDamage());
	}

	@Test
	public void maxHitIsAlwaysBig()
	{
		bar.setHealth(0.9, START);
		bar.showMaxHit(START);
		assertTrue(bar.isBigDamage());
		assertEquals(1, bar.damageEndAt(START + HealthBar.HOLD_TIME, false), DELTA);
		assertEquals(0.9, bar.damageEndAt(END, false), DELTA);

		bar.setHealth(0.8, END);
		assertFalse(bar.isBigDamage());

		// Too small to change the health bar
		final long nextHit = END + 600;
		bar.showMaxHit(nextHit);
		assertTrue(bar.isBigDamage());
		assertEquals(0, bar.timeSinceDamage(nextHit));
		assertEquals(0.8, bar.damageEndAt(nextHit, false), DELTA);
	}

	@Test
	public void healingShowsNoDamage()
	{
		bar.setHealth(0.2, START);
		bar.setHealth(0.5, END);

		for (long now = END; now <= END + HealthBar.HOLD_TIME + HealthBar.DRAIN_TIME; now += 20)
		{
			assertEquals(0.5, bar.damageEndAt(now, false), DELTA);
		}
	}
}
