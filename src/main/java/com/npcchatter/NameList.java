package com.npcchatter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.runelite.client.util.WildcardMatcher;

/**
 * A list of NPC names typed in a setting: separated by commas, case-blind, {@code *} standing for any letters.
 */
final class NameList
{
	private final List<String> entries;

	NameList(String setting)
	{
		final List<String> list = new ArrayList<>();
		if (setting != null)
		{
			for (String part : setting.split(","))
			{
				final String entry = Line.clean(part).toLowerCase(Locale.ROOT);
				if (!entry.isEmpty())
				{
					list.add(entry);
				}
			}
		}
		entries = Collections.unmodifiableList(list);
	}

	/** Whether any entry matches the name (tags stripped, case-blind). */
	boolean matches(String name)
	{
		final String clean = Line.clean(name).toLowerCase(Locale.ROOT);
		for (String entry : entries)
		{
			if (WildcardMatcher.matches(entry, clean))
			{
				return true;
			}
		}
		return false;
	}

	boolean isEmpty()
	{
		return entries.isEmpty();
	}

	/** Whether the setting lists this exact name (case-blind), not only a wildcard that matches it. */
	static boolean listsExactly(String setting, String name)
	{
		final String wanted = Line.clean(name).toLowerCase(Locale.ROOT);
		for (String part : setting == null ? new String[0] : setting.split(","))
		{
			if (Line.clean(part).toLowerCase(Locale.ROOT).equals(wanted))
			{
				return true;
			}
		}
		return false;
	}

	/** The setting with the name added at the end, or unchanged when it already lists that exact name. */
	static String add(String setting, String name)
	{
		final String clean = Line.clean(name);
		if (clean.isEmpty() || listsExactly(setting, clean))
		{
			return setting == null ? "" : setting;
		}
		final String kept = join(setting, null);
		return kept.isEmpty() ? clean : kept + ", " + clean;
	}

	/** The setting without that exact name (case-blind); wildcards and other names are kept. */
	static String remove(String setting, String name)
	{
		return join(setting, Line.clean(name).toLowerCase(Locale.ROOT));
	}

	/** The setting's non-empty entries, cleaned, joined by ", ", leaving out any equal to {@code drop}. */
	private static String join(String setting, String drop)
	{
		final List<String> kept = new ArrayList<>();
		for (String part : setting == null ? new String[0] : setting.split(","))
		{
			final String entry = Line.clean(part);
			if (!entry.isEmpty() && (drop == null || !entry.toLowerCase(Locale.ROOT).equals(drop)))
			{
				kept.add(entry);
			}
		}
		return String.join(", ", kept);
	}
}
