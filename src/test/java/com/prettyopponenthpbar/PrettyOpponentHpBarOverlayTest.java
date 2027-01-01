package com.prettyopponenthpbar;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import net.runelite.api.Actor;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class PrettyOpponentHpBarOverlayTest
{
	private static final int GREEN = 0xFF0CAE0C;
	private static final int YELLOW = 0xFFE6E600;
	private static final int RED = 0xFF641513;
	private static final int SKULL_WHITE = 0xFFFEFEFE;

	private final Opponent opponent = new Opponent(null, 1);
	private Opponent shownOpponent = opponent;
	private boolean gameHealthBar;
	private boolean impactEffects = true;
	private boolean stylizedFramerate = true;
	private long now = 10_000;

	private final PrettyOpponentHpBarOverlay overlay = new PrettyOpponentHpBarOverlay(null, new PrettyOpponentHpBarPlugin()
	{
		@Override
		Opponent getOpponent()
		{
			return shownOpponent;
		}
	}, new PrettyOpponentHpBarConfig()
	{
		@Override
		public boolean impactEffects()
		{
			return impactEffects;
		}

		@Override
		public boolean stylizedFramerate()
		{
			return stylizedFramerate;
		}
	})
	{
		@Override
		boolean hasGameHealthBar(Actor actor)
		{
			return gameHealthBar;
		}

		@Override
		long now()
		{
			return now;
		}
	};

	private final BufferedImage canvas = new BufferedImage(400, 40, BufferedImage.TYPE_INT_ARGB);

	@Test
	public void hiddenWithoutOpponentOrWithGameHealthBar()
	{
		opponent.update("Goblin", 30, 30, 5, 0);
		gameHealthBar = true;
		assertNull(render());

		gameHealthBar = false;
		shownOpponent = null;
		assertNull(render());
	}

	@Test
	public void layersHealthOverDamageOverEmpty()
	{
		hit(16, 10);

		assertEquals(new Dimension(139, 40), render());
		assertEquals(GREEN, barColor(0));
		assertEquals(GREEN, barColor(42));
		assertEquals(YELLOW, barColor(43));
		assertEquals(YELLOW, barColor(68));
		assertEquals(RED, barColor(69));
		assertEquals(RED, barColor(128));
	}

	@Test
	public void bigDamageFadesFromYellowToOrange()
	{
		hit(30, 10);

		render();
		assertEquals(GREEN, barColor(42));
		assertColorNear(YELLOW, barColor(43));
		assertColorNear(0xFFE6C200, barColor(85));
		assertColorNear(0xFFE69D00, barColor(128));
	}

	@Test
	public void bigDamageShakesOnlyWhatIsDrawn()
	{
		hit(30, 10);
		final long end = now;
		final long start = end - HealthBar.HOLD_TIME;

		Point previous = null;
		for (now = start; now < end; now += 10)
		{
			final Point shake = renderShake();
			assertTrue(Math.abs(shake.x) <= 3 && Math.abs(shake.y) <= 3);
			assertNotEquals(new Point(0, 0), shake);
			// 25 FPS, however often it's drawn
			final boolean newFrame = (now - start) % 40 == 0;
			assertEquals(newFrame, !shake.equals(previous));
			previous = shake;
		}

		now = end;
		assertEquals(new Point(0, 0), renderShake());
	}

	@Test
	public void shakesSmoothlyWithoutStylizedFramerate()
	{
		hit(30, 10);
		now -= HealthBar.HOLD_TIME;
		final Point stylized = renderShake();
		now += HealthBar.FRAME_TIME / 2;
		assertEquals(stylized, renderShake());

		stylizedFramerate = false;
		assertNotEquals(stylized, renderShake());
	}

	@Test
	public void impactEffectsCanBeTurnedOff()
	{
		impactEffects = false;
		hit(30, 10);

		render();
		assertEquals(YELLOW, barColor(43));
		assertEquals(YELLOW, barColor(128));

		now -= HealthBar.HOLD_TIME;
		assertEquals(new Point(0, 0), renderShake());
	}

	@Test
	public void smallDamageDoesNotShake()
	{
		hit(16, 10);
		now -= HealthBar.HOLD_TIME;
		assertEquals(new Point(0, 0), renderShake());
	}

	@Test
	public void showsSkullOnlyOnSlayerTargets()
	{
		opponent.update("Goblin", 30, 30, 5, 0);
		render();
		assertNotEquals(SKULL_WHITE, canvas.getRGB(69, 1));

		opponent.setSlayerTarget(true);
		// Sticking out above the frame doesn't change the size
		assertEquals(new Dimension(139, 40), render());
		assertEquals(SKULL_WHITE, canvas.getRGB(69, 1));
	}

	@Test
	public void fadesOutAsOneImage()
	{
		opponent.update("Goblin", 15, 30, 5, 0);
		opponent.setSlayerTarget(true);
		final BufferedImage shown = renderImage();
		opponent.fadeOut(now);

		now += Opponent.FADE_OUT_TIME / 2;
		final BufferedImage faded = renderImage();
		for (int y = 0; y < shown.getHeight(); y++)
		{
			for (int x = 0; x < shown.getWidth(); x++)
			{
				final Color before = new Color(shown.getRGB(x, y), true);
				final Color after = new Color(faded.getRGB(x, y), true);
				assertEquals(before.getAlpha() / 2.0, after.getAlpha(), 1);
				assertEquals(before.getRed(), after.getRed(), 2);
				assertEquals(before.getGreen(), after.getGreen(), 2);
				assertEquals(before.getBlue(), after.getBlue(), 2);
			}
		}

		now += Opponent.FADE_OUT_TIME / 2;
		assertNull(render());
	}

	@Test
	public void barIsOnlyEmptyWhenDead()
	{
		opponent.update("Boss", 1, 1_000, 5_000, 0);
		render();
		assertEquals(GREEN, barColor(0));

		opponent.update("Boss", 0, 1_000, 5_000, 0);
		render();
		assertEquals(RED, barColor(0));
	}

	@Test
	public void widensForLongNames()
	{
		opponent.update("An opponent with a really long name", 30, 30, 5, 0);
		final Dimension size = render();

		assertTrue(size.width > 139);
		assertEquals(40, size.height);
		final int barWidth = size.width - 139 + PrettyOpponentHpBarOverlay.BAR.width;
		assertEquals(GREEN, barColor(barWidth - 1));
		assertEquals(0xFF000001, barColor(barWidth));
	}

	@Test
	public void neverDrawnOutOfPlace()
	{
		for (String name : new String[]{"Goblin", "An opponent with a really long name", "Goblin"})
		{
			opponent.update(name, 30, 30, 5, 0);
			for (int frame = 0; frame < 3; frame++)
			{
				final BufferedImage screen = new BufferedImage(601, 40, BufferedImage.TYPE_INT_ARGB);
				final Graphics2D graphics = screen.createGraphics();
				// Centered using the size from the last frame, like RuneLite does
				graphics.translate((screen.getWidth() - overlay.getBounds().width) / 2, 0);
				renderFrame(graphics);
				graphics.dispose();

				final int left = firstColumn(screen);
				// The new size is allowed to take a frame to show up
				assertEquals(frame == 0, left == screen.getWidth());
				if (frame > 0)
				{
					assertEquals((screen.getWidth() - overlay.getBounds().width) / 2 + 1, left);
				}
			}
		}
	}

	private static int firstColumn(BufferedImage image)
	{
		int x = 0;
		while (x < image.getWidth() && image.getRGB(x, image.getHeight() / 2) == 0)
		{
			x++;
		}
		return x;
	}

	/**
	 * Hits the opponent just long enough ago that any shaking is over, but none of the damage has drained yet.
	 */
	private void hit(int fromRatio, int toRatio)
	{
		opponent.update("Goblin", fromRatio, 30, 5, 0);
		opponent.update("Goblin", toRatio, 30, 5, now - HealthBar.HOLD_TIME);
	}

	private static void assertColorNear(int expected, int actual)
	{
		for (int shift = 0; shift < 32; shift += 8)
		{
			assertEquals(expected >> shift & 0xFF, actual >> shift & 0xFF, 2);
		}
	}

	private Point renderShake()
	{
		return findFrame(renderImage());
	}

	private BufferedImage renderImage()
	{
		// Let it take a frame to get to the right size first
		render();

		// Draw away from the edges of the canvas, so that the frame stays inside it
		final BufferedImage image = new BufferedImage(159, 60, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D graphics = image.createGraphics();
		graphics.translate(10, 10);
		final AffineTransform transform = graphics.getTransform();

		// RuneLite uses this size to lay out the other overlays
		assertEquals(new Dimension(139, 40), renderFrame(graphics));
		assertEquals(transform, graphics.getTransform());
		graphics.dispose();
		return image;
	}

	/**
	 * How far the frame is from where it should be when drawn at 10, 10. The sprite has 1px of padding.
	 */
	private static Point findFrame(BufferedImage image)
	{
		int left = image.getWidth();
		int top = image.getHeight();
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				if (image.getRGB(x, y) != 0)
				{
					left = Math.min(left, x);
					top = Math.min(top, y);
				}
			}
		}
		return new Point(left - 11, top - 11);
	}

	private Dimension render()
	{
		final Graphics2D graphics = canvas.createGraphics();
		renderFrame(graphics);
		final Dimension size = renderFrame(graphics);
		graphics.dispose();
		return size;
	}

	/**
	 * Renders the overlay and keeps track of its size, like RuneLite does.
	 */
	private Dimension renderFrame(Graphics2D graphics)
	{
		final Dimension size = overlay.render(graphics);
		overlay.getBounds().setSize(size == null ? new Dimension() : size);
		return size;
	}

	private int barColor(int x)
	{
		// Just below the top of the bar, which is clear of the text and the frame's corners
		return canvas.getRGB(PrettyOpponentHpBarOverlay.BAR.x + x, PrettyOpponentHpBarOverlay.BAR.y + 1);
	}
}
