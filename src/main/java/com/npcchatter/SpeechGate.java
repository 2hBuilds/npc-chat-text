package com.npcchatter;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Decides whether one overhead line of an NPC is shown in chat. Used on the client thread only.
 */
final class SpeechGate
{
	/** Past this many remembered lines, the ones older than {@link #FORGET_MS} are dropped. */
	private static final int PRUNE_ABOVE = 500;
	private static final long FORGET_MS = 600_000L;

	/** {@code name + "\n" + text}, cleaned and lower-cased, to the last time that line was shown. */
	private final Map<String, Long> shown = new HashMap<>();

	/**
	 * Whether to show the line, in this order: an empty name or text, the ignore list, the "only" list, the distance,
	 * the copy of the open dialogue box, the repeat gap. A refusal remembers nothing; a line shown is remembered.
	 */
	boolean allow(String name, String text, int distanceTiles, long nowMs, int repeatGapSeconds, int maxDistance,
		NameList ignored, NameList only, String dialogueText)
	{
		final String cleanName = Line.clean(name);
		final String cleanText = Line.clean(text);
		if (cleanName.isEmpty() || cleanText.isEmpty())
		{
			return false;
		}
		if (ignored.matches(cleanName))
		{
			return false;
		}
		if (!only.isEmpty() && !only.matches(cleanName))
		{
			return false;
		}
		if (maxDistance > 0 && distanceTiles > maxDistance)
		{
			return false;
		}
		if (dialogueText != null && Line.clean(dialogueText).equalsIgnoreCase(cleanText))
		{
			return false;
		}
		final String key = (cleanName + "\n" + cleanText).toLowerCase(Locale.ROOT);
		final Long last = shown.get(key);
		if (repeatGapSeconds > 0 && last != null && nowMs - last < repeatGapSeconds * 1000L)
		{
			return false;
		}
		shown.put(key, nowMs);
		if (shown.size() > PRUNE_ABOVE)
		{
			shown.values().removeIf(time -> nowMs - time > FORGET_MS);
		}
		return true;
	}

	/** How many lines are remembered. */
	int size()
	{
		return shown.size();
	}

	void reset()
	{
		shown.clear();
	}
}
