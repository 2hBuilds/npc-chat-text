package com.npcchatter;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The NPC lines this plugin put in the chat, each with its card, found again by the line's plain text exactly as the
 * chat shows it ("Fur trader: Hey! Get your hands off there!"). At most {@value #MAX} are kept, the oldest dropped.
 * Pure: it reads no client state.
 *
 * <p>Choice: a line remembered again takes the place of the old one and counts as the newest.
 */
final class LineCards
{
	/** How many lines are kept. */
	static final int MAX = 200;
	/** The longest prefix the game puts in front of a line, its timestamp and a space included. */
	private static final int MAX_PREFIX = 16;

	private final Map<String, NpcCard> cards = new LinkedHashMap<>();

	/** Remembers the card under its own plain line; the 201st line drops the first. */
	void put(NpcCard card)
	{
		cards.remove(card.plainLine());
		cards.put(card.plainLine(), card);
		if (cards.size() > MAX)
		{
			final String eldest = cards.keySet().iterator().next();
			cards.remove(eldest);
		}
	}

	/**
	 * The card of the line whose plain text is {@code plain}, or null when this plugin did not queue it. A line may carry a
	 * short prefix the game adds in front, such as its timestamp ("[13:34] Fur trader: Hey!"): a remembered line that
	 * ends {@code plain} after at most {@value #MAX_PREFIX} characters and a space is found too, its card moved past the
	 * prefix; the newest such line wins.
	 */
	NpcCard find(String plain)
	{
		if (plain == null)
		{
			return null;
		}
		final NpcCard exact = cards.get(plain);
		if (exact != null)
		{
			return exact;
		}
		NpcCard found = null;
		for (final Map.Entry<String, NpcCard> entry : cards.entrySet())
		{
			final String line = entry.getKey();
			final int prefix = plain.length() - line.length();
			if (prefix > 0 && prefix <= MAX_PREFIX && plain.charAt(prefix - 1) == ' ' && plain.endsWith(line))
			{
				found = entry.getValue().at(prefix);
			}
		}
		return found;
	}

	/** Forgets every line. */
	void reset()
	{
		cards.clear();
	}
}
