package com.npcchatter;

import net.runelite.client.util.Text;

/**
 * Text as the plugin compares and shows it: tags stripped, non-breaking spaces made plain, trimmed.
 */
final class Line
{
	private Line()
	{
	}

	/** The text without tags or outer spaces; "" for null. */
	static String clean(String s)
	{
		if (s == null)
		{
			return "";
		}
		return Text.removeTags(s).replace('\u00a0', ' ').trim();
	}

	/** {@code Name: text}, both parts cleaned. */
	static String of(String name, String text)
	{
		return clean(name) + ": " + clean(text);
	}
}
