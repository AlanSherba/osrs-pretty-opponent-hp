package com.prettyopponenthpbar;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class PrettyOpponentHpBarPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(PrettyOpponentHpBarPlugin.class);
		RuneLite.main(args);
	}
}
