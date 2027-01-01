package com.prettyopponenthpbar;

import com.google.common.base.Strings;
import com.google.inject.Provides;
import java.util.concurrent.TimeUnit;
import javax.annotation.Nullable;
import javax.inject.Inject;
import lombok.AccessLevel;
import lombok.Getter;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.HitsplatID;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ParamID;
import net.runelite.api.Player;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.HitsplatApplied;
import net.runelite.api.events.InteractingChanged;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.NPCManager;
import net.runelite.client.hiscore.HiscoreEndpoint;
import net.runelite.client.hiscore.HiscoreManager;
import net.runelite.client.hiscore.HiscoreResult;
import net.runelite.client.hiscore.HiscoreSkill;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDependency;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.plugins.slayer.SlayerPlugin;
import net.runelite.client.plugins.slayer.SlayerPluginService;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Text;

@PluginDescriptor(
	name = "Pretty Opponent HP Bar",
	description = "Sprite-based HP bar for your current opponent",
	tags = {"opponent", "hp", "health", "hitpoints", "bar", "overlay"},
	conflicts = "Opponent Information"
)
@PluginDependency(SlayerPlugin.class)
public class PrettyOpponentHpBarPlugin extends Plugin
{
	// How long to keep showing an opponent after the player stops interacting with it
	private static final long DISPLAY_TIME = TimeUnit.SECONDS.toMillis(5);

	@Inject
	private Client client;

	@Inject
	private NPCManager npcManager;

	@Inject
	private HiscoreManager hiscoreManager;

	@Inject
	private SlayerPluginService slayerPluginService;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private PrettyOpponentHpBarOverlay overlay;

	// Who the player last interacted with, who might not be someone that can be fought
	private Actor target;
	// Whether the target already had a health bar above it when the player first interacted with it
	private boolean targetAlreadyHurt;
	private boolean targetTookMaxHit;
	private long lastInteractionTime;

	// The last target whose health was known
	@Getter(AccessLevel.PACKAGE)
	private Opponent opponent;

	@Provides
	PrettyOpponentHpBarConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PrettyOpponentHpBarConfig.class);
	}

	@Override
	protected void startUp()
	{
		overlayManager.add(overlay);
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		reset();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGING_IN || event.getGameState() == GameState.HOPPING)
		{
			reset();
		}
	}

	@Subscribe
	public void onInteractingChanged(InteractingChanged event)
	{
		final Actor newTarget = event.getTarget();
		if (event.getSource() != client.getLocalPlayer() || newTarget == null || newTarget == target)
		{
			return;
		}

		target = newTarget;
		targetAlreadyHurt = hasKnownHealth(newTarget);
		targetTookMaxHit = false;
	}

	@Subscribe
	public void onHitsplatApplied(HitsplatApplied event)
	{
		if (target != null && event.getActor() == target && isMaxHit(event.getHitsplat().getHitsplatType()))
		{
			// Shown on the next client tick, once the opponent's health has been updated as well
			targetTookMaxHit = true;
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		final long now = now();
		if (client.getLocalPlayer().getInteracting() != null)
		{
			lastInteractionTime = now;
		}
		else if (opponent != null && opponent.opacityAt(now) == 0)
		{
			reset();
		}
		else if (now - lastInteractionTime > DISPLAY_TIME)
		{
			target = null;
			if (opponent != null)
			{
				opponent.fadeOut(now);
			}
		}
	}

	@Subscribe
	public void onClientTick(ClientTick event)
	{
		if (target == null || target.getName() == null || !hasKnownHealth(target))
		{
			return;
		}

		final int healthRatio = target.getHealthRatio();
		final int healthScale = target.getHealthScale();
		if (opponent == null || opponent.getActor() != target)
		{
			// Health isn't known until the first hit, so assume it was full before that
			opponent = new Opponent(target, targetAlreadyHurt ? (double) healthRatio / healthScale : 1);
		}

		final long now = now();
		opponent.update(getName(target), healthRatio, healthScale, getMaxHitpoints(target), now);
		// Once it's known to be a target it stays one, as it's taken off the list when it dies
		if (slayerPluginService.getTargets().contains(target))
		{
			opponent.setSlayerTarget(true);
		}
		if (targetTookMaxHit)
		{
			opponent.getHealthBar().showMaxHit(now);
			targetTookMaxHit = false;
		}
	}

	private void reset()
	{
		target = null;
		targetTookMaxHit = false;
		opponent = null;
	}

	/**
	 * Health is only known for actors that have a health bar above them.
	 */
	private static boolean hasKnownHealth(Actor actor)
	{
		return actor.getHealthRatio() >= 0 && actor.getHealthScale() > 0;
	}

	/**
	 * The game has separate hitsplats for the player's own max hits, which can be turned off in its settings.
	 */
	private static boolean isMaxHit(int hitsplatType)
	{
		switch (hitsplatType)
		{
			case HitsplatID.DAMAGE_MAX_ME:
			case HitsplatID.DAMAGE_MAX_ME_CYAN:
			case HitsplatID.DAMAGE_MAX_ME_ORANGE:
			case HitsplatID.DAMAGE_MAX_ME_YELLOW:
			case HitsplatID.DAMAGE_MAX_ME_WHITE:
			case HitsplatID.DAMAGE_MAX_ME_POISE:
				return true;
			default:
				return false;
		}
	}

	/**
	 * Uses the same name as the game's own health bar, if it has one for this opponent.
	 */
	private static String getName(Actor actor)
	{
		if (actor instanceof NPC)
		{
			final NPCComposition composition = ((NPC) actor).getTransformedComposition();
			final String healthBarName = composition == null ? null : composition.getStringValue(ParamID.NPC_HP_NAME);
			if (!Strings.isNullOrEmpty(healthBarName))
			{
				return healthBarName;
			}
		}
		return Text.removeTags(actor.getName());
	}

	@Nullable
	private Integer getMaxHitpoints(Actor actor)
	{
		if (actor instanceof NPC)
		{
			return npcManager.getHealth(((NPC) actor).getId());
		}

		if (actor instanceof Player)
		{
			// This has no result until the lookup finishes, and is cached after that
			final HiscoreEndpoint endpoint = HiscoreEndpoint.fromWorldTypes(client.getWorldType());
			final HiscoreResult result = hiscoreManager.lookupAsync(Text.removeTags(actor.getName()), endpoint);
			if (result != null)
			{
				final int level = result.getSkill(HiscoreSkill.HITPOINTS).getLevel();
				return level > 0 ? level : null;
			}
		}
		return null;
	}

	static long now()
	{
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
	}
}
