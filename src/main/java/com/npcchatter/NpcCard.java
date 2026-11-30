package com.npcchatter;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

/**
 * What the hover card of one NPC line shows: the NPC's name as the title, a "Combat" row when it has a level, the line
 * the card came from with the place of the name in it, and the wiki page its right-click opens. Pure model: it holds
 * words and numbers and asks the client nothing.
 *
 * <p>Choice: the card's words are the name alone, so the span is 0 to the name's length in the line "Name: text".
 */
final class NpcCard
{
	/** The card's last line: what a right-click does. */
	static final String HINT = "Right-click: Open wiki";
	/** The wiki's own search, to which the URL-encoded name is added. */
	private static final String SEARCH = "https://oldschool.runescape.wiki/w/Special:Search?search=";

	/** One label with its value, such as "Combat" and "21". */
	static final class Pair
	{
		final String label;
		final String value;

		Pair(String label, String value)
		{
			this.label = label;
			this.value = value;
		}
	}

	private final String name;
	private final int combat;
	private final String line;
	/** The NPC's id, which finds its own wiki page; 0 or less when it is not known. */
	private final int npcId;
	/** How far into the chat widget's text the line starts: 0, or the length of a prefix such as the game's timestamp. */
	private final int offset;

	/**
	 * @param name the NPC's name, tags stripped
	 * @param combat its combat level; 0 or less for none
	 * @param line the chat line as the chat shows it, tags stripped ("Fur trader: Hey!")
	 * @param npcId the NPC's id; 0 or less when it is not known
	 */
	NpcCard(String name, int combat, String line, int npcId)
	{
		this(name, combat, line, npcId, 0);
	}

	private NpcCard(String name, int combat, String line, int npcId, int offset)
	{
		this.name = name;
		this.combat = combat;
		this.line = line;
		this.npcId = npcId;
		this.offset = offset;
	}

	/** The same card, its name {@code offset} characters further into the widget's text (after a timestamp). */
	NpcCard at(int offset)
	{
		return offset == this.offset ? this : new NpcCard(name, combat, line, npcId, offset);
	}

	/** The NPC's id, 0 or less when it is not known. */
	int npcId()
	{
		return npcId;
	}

	/** The card's title, in bold at the top: the NPC's name. */
	String title()
	{
		return name;
	}

	/** The combat level, 0 or less when none is known. */
	int combat()
	{
		return combat;
	}

	/** The chat line as plain text. */
	String plainLine()
	{
		return line;
	}

	/** Where the name starts in the chat widget's text: 0, or after a prefix such as the game's timestamp. */
	int start()
	{
		return offset;
	}

	/** Just past the name in the chat widget's text. */
	int end()
	{
		return offset + name.length();
	}

	/** The card's rows under the title: "Combat" with the level when it is above 0, else none. */
	List<Pair> rows()
	{
		return combat > 0 ? Collections.singletonList(new Pair("Combat", String.valueOf(combat))) : Collections.<Pair>emptyList();
	}

	/** The card's last line. */
	String hint()
	{
		return HINT;
	}

	/**
	 * The title of the wiki page asked for when the NPC's id is not known: the name. With an id, {@link WikiLookup} finds
	 * the NPC's own page instead.
	 */
	String wikiTitle()
	{
		return name;
	}

	/**
	 * What "Open wiki" opens: the wiki's lookup of the NPC's id, which lands on that very NPC's page, or the wiki's search
	 * for the name when the id is not known.
	 */
	String wikiUrl()
	{
		return npcId > 0 ? WikiLookup.lookupUrl(npcId) : SEARCH + URLEncoder.encode(name, StandardCharsets.UTF_8);
	}
}
