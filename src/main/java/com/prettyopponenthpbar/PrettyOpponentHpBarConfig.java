package com.prettyopponenthpbar;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup("pretty-opponent-hp-bar")
public interface PrettyOpponentHpBarConfig extends Config
{
	@ConfigItem(
		keyName = "impactEffects",
		name = "Impact effects",
		description = "Shake the HP bar and change the damage color on max hits, and on hits for over half of the opponent's max HP.",
		position = 0
	)
	default boolean impactEffects()
	{
		return true;
	}

	@ConfigItem(
		keyName = "stylizedFramerate",
		name = "Stylized framerate",
		description = "Limits the framerate of animations to better match the oldschool vibe.",
		position = 1
	)
	default boolean stylizedFramerate()
	{
		return true;
	}
}
