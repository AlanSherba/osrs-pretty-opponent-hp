package com.prettyopponenthpbar;

import com.google.common.annotations.VisibleForTesting;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import static net.runelite.api.MenuAction.RUNELITE_OVERLAY_CONFIG;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import static net.runelite.client.ui.overlay.OverlayManager.OPTION_CONFIGURE;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.ImageUtil;

class PrettyOpponentHpBarOverlay extends Overlay
{
	private static final Color HEALTH_COLOR = new Color(0x0CAE0C);
	private static final Color DAMAGE_COLOR = new Color(0xE6E600);
	private static final Color BIG_DAMAGE_END_COLOR = new Color(0xE69D00);
	private static final Color EMPTY_COLOR = new Color(0x641513);

	// The transparent part of the frame sprite, which the bar shows through
	@VisibleForTesting
	static final Rectangle BAR = new Rectangle(5, 23, 129, 12);

	// The font draws its letters 2px above the baseline
	private static final int NAME_BASELINE = 17;
	private static final int HEALTH_BASELINE = 35;
	private static final int NAME_PADDING = 4;

	// How far the slayer skull sprite sticks out above the frame sprite
	private static final int SKULL_OVERHANG = 2;

	// How far big damage shakes the overlay, in pixels
	private static final int SHAKE_DISTANCE = 3;

	private final Client client;
	private final PrettyOpponentHpBarPlugin plugin;
	private final PrettyOpponentHpBarConfig config;
	private final BufferedImage frame = ImageUtil.loadImageResource(PrettyOpponentHpBarOverlay.class, "frame.png");
	private final BufferedImage slayerSkull = ImageUtil.loadImageResource(PrettyOpponentHpBarOverlay.class, "slayer_skull.png");

	@Inject
	PrettyOpponentHpBarOverlay(Client client, PrettyOpponentHpBarPlugin plugin, PrettyOpponentHpBarConfig config)
	{
		super(plugin);
		this.client = client;
		this.plugin = plugin;
		this.config = config;

		setPosition(OverlayPosition.TOP_LEFT);
		setPriority(PRIORITY_HIGH);
		addMenuEntry(RUNELITE_OVERLAY_CONFIG, OPTION_CONFIGURE, "Pretty Opponent HP Bar overlay");
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		final Opponent opponent = plugin.getOpponent();
		if (opponent == null || hasGameHealthBar(opponent.getActor()))
		{
			return null;
		}

		final long now = now();
		final float opacity = (float) opponent.opacityAt(now);
		if (opacity == 0)
		{
			return null;
		}

		// Widen the frame for names that are too long for it
		final int nameWidth = graphics.getFontMetrics(FontManager.getRunescapeSmallFont()).stringWidth(opponent.getName());
		final int extraWidth = Math.max(0, nameWidth + 2 * NAME_PADDING - BAR.width);

		// RuneLite positions an overlay using its size from the last frame, which is zero while it's hidden.
		// When the size changes, only tell it the new size for now, and draw next frame once the position is right.
		final Dimension size = new Dimension(frame.getWidth() + extraWidth, frame.getHeight());
		if (!size.equals(getBounds().getSize()))
		{
			return size;
		}

		if (opacity == 1)
		{
			draw(graphics, opponent, extraWidth, now);
		}
		else
		{
			drawFaded(graphics, opponent, extraWidth, now, opacity);
		}
		return size;
	}

	private void draw(Graphics2D graphics, Opponent opponent, int extraWidth, long now)
	{
		final HealthBar healthBar = opponent.getHealthBar();
		final boolean impact = healthBar.isBigDamage() && config.impactEffects();
		// Only move what's drawn and not the overlay itself, so that other overlays stay where they are
		final Point shake = impact ? getShake(healthBar.timeSinceDamage(now), config.stylizedFramerate()) : new Point();

		graphics.translate(shake.x, shake.y);
		drawBar(graphics, healthBar, BAR.width + extraWidth, now, impact);
		drawFrame(graphics, extraWidth);
		if (opponent.isSlayerTarget())
		{
			graphics.drawImage(slayerSkull, (frame.getWidth() + extraWidth - slayerSkull.getWidth()) / 2, -SKULL_OVERHANG, null);
		}
		graphics.setFont(FontManager.getRunescapeSmallFont());
		drawCenteredText(graphics, opponent.getName(), NAME_BASELINE, extraWidth);
		drawCenteredText(graphics, opponent.getHealthText(), HEALTH_BASELINE, extraWidth);
		graphics.translate(-shake.x, -shake.y);
	}

	private void drawFaded(Graphics2D graphics, Opponent opponent, int extraWidth, long now, float opacity)
	{
		// Fade the finished image, as fading each layer would let them show through each other
		final BufferedImage image = new BufferedImage(
			frame.getWidth() + extraWidth, frame.getHeight() + SKULL_OVERHANG, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D imageGraphics = image.createGraphics();
		imageGraphics.setRenderingHints(graphics.getRenderingHints());
		imageGraphics.translate(0, SKULL_OVERHANG);
		draw(imageGraphics, opponent, extraWidth, now);
		imageGraphics.dispose();

		final Composite originalComposite = graphics.getComposite();
		graphics.setComposite(AlphaComposite.SrcOver.derive(opacity));
		graphics.drawImage(image, 0, -SKULL_OVERHANG, null);
		graphics.setComposite(originalComposite);
	}

	/**
	 * How far to move the overlay, which gets smaller until the damage starts to drain.
	 */
	private static Point getShake(long timeSinceDamage, boolean stylized)
	{
		if (timeSinceDamage >= HealthBar.HOLD_TIME)
		{
			return new Point();
		}

		final double frame = HealthBar.frameAt(timeSinceDamage, stylized);
		final double distance = SHAKE_DISTANCE * (1 - frame * HealthBar.FRAME_TIME / HealthBar.HOLD_TIME);
		// Go from side to side on each frame, with a different rhythm vertically so that it looks less regular
		return new Point(
			(int) Math.round(distance * Math.cos(Math.PI * frame)),
			(int) Math.round(distance * Math.sin(2 * frame)));
	}

	private void drawBar(Graphics2D graphics, HealthBar healthBar, int width, long now, boolean impact)
	{
		// Rounded up, so that the bar is only empty when the opponent is dead
		final int healthEnd = BAR.x + (int) Math.ceil(healthBar.getHealth() * width);
		final int damageEnd = BAR.x + (int) Math.ceil(healthBar.damageEndAt(now, config.stylizedFramerate()) * width);

		graphics.setColor(EMPTY_COLOR);
		graphics.fillRect(BAR.x, BAR.y, width, BAR.height);
		graphics.setColor(HEALTH_COLOR);
		graphics.fillRect(BAR.x, BAR.y, healthEnd - BAR.x, BAR.height);
		graphics.setPaint(impact
			? new GradientPaint(healthEnd, 0, DAMAGE_COLOR, damageEnd, 0, BIG_DAMAGE_END_COLOR)
			: DAMAGE_COLOR);
		graphics.fillRect(healthEnd, BAR.y, damageEnd - healthEnd, BAR.height);
	}

	/**
	 * Draws the two halves of the frame, with its middle column of pixels repeated to fill any extra width.
	 */
	private void drawFrame(Graphics2D graphics, int extraWidth)
	{
		final int width = frame.getWidth();
		final int height = frame.getHeight();
		final int middle = width / 2;

		graphics.drawImage(frame, 0, 0, middle, height, 0, 0, middle, height, null);
		graphics.drawImage(frame, middle, 0, middle + extraWidth, height, middle, 0, middle + 1, height, null);
		graphics.drawImage(frame, middle + extraWidth, 0, width + extraWidth, height, middle, 0, width, height, null);
	}

	private static void drawCenteredText(Graphics2D graphics, String text, int baseline, int extraWidth)
	{
		final int x = BAR.x + (BAR.width + extraWidth - graphics.getFontMetrics().stringWidth(text)) / 2;
		graphics.setColor(Color.BLACK);
		graphics.drawString(text, x + 1, baseline + 1);
		graphics.setColor(Color.WHITE);
		graphics.drawString(text, x, baseline);
	}

	@VisibleForTesting
	long now()
	{
		return PrettyOpponentHpBarPlugin.now();
	}

	/**
	 * Whether the game is already showing its own health bar for this opponent, as it does for many bosses.
	 */
	@VisibleForTesting
	boolean hasGameHealthBar(Actor actor)
	{
		if (!(actor instanceof NPC) || client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED) != 0)
		{
			return false;
		}

		final int npcId = client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC);
		final NPCComposition composition = ((NPC) actor).getComposition();
		return npcId != -1 && composition != null && npcId == composition.getId();
	}
}
