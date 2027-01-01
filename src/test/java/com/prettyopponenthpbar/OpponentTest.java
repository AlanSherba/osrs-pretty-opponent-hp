package com.prettyopponenthpbar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class OpponentTest
{
	@Test
	public void estimatesExactHitpointsWhenMaxIsBelowScale()
	{
		for (int max = 1; max < 30; max++)
		{
			for (int hitpoints = 0; hitpoints <= max; hitpoints++)
			{
				assertEquals(hitpoints, Opponent.estimateHitpoints(serverRatio(hitpoints, 30, max), 30, max));
			}
		}
	}

	@Test
	public void estimatesCloseToHitpointsWhenMaxIsAboveScale()
	{
		for (int scale : new int[]{30, 60, 100, 160})
		{
			for (int max : new int[]{52, 255, 750, 2_000})
			{
				for (int hitpoints = 0; hitpoints <= max; hitpoints++)
				{
					final int estimate = Opponent.estimateHitpoints(serverRatio(hitpoints, scale, max), scale, max);
					assertTrue(Math.abs(estimate - hitpoints) <= max / (scale - 1) + 1);
					assertEquals(hitpoints == 0, estimate == 0);
				}
			}
		}
	}

	@Test
	public void showsHitpointsOnlyWhenMaxIsKnown()
	{
		final Opponent opponent = new Opponent(null, 1);

		opponent.update("Zezima", 15, 30, null, 0);
		assertEquals("50%", opponent.getHealthText());
		opponent.update("Zezima", 30, 30, 99, 0);
		assertEquals("99/99", opponent.getHealthText());
	}

	@Test
	public void fadesOutUntilUpdated()
	{
		final Opponent opponent = new Opponent(null, 1);
		opponent.update("Goblin", 30, 30, 5, 0);
		assertEquals(1, opponent.opacityAt(60_000), 0);

		opponent.fadeOut(1_000);
		// Already fading, so this does nothing
		opponent.fadeOut(1_200);
		assertEquals(1, opponent.opacityAt(1_000), 0);
		assertEquals(0.5, opponent.opacityAt(1_000 + Opponent.FADE_OUT_TIME / 2), 1e-9);
		assertEquals(0, opponent.opacityAt(1_000 + Opponent.FADE_OUT_TIME), 0);
		assertEquals(0, opponent.opacityAt(60_000), 0);

		opponent.update("Goblin", 30, 30, 5, 1_300);
		assertEquals(1, opponent.opacityAt(1_300), 0);
	}

	private static int serverRatio(int hitpoints, int scale, int max)
	{
		return hitpoints == 0 ? 0 : 1 + (scale - 1) * hitpoints / max;
	}
}
