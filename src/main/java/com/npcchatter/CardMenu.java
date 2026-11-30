package com.npcchatter;

import java.util.function.Consumer;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;

/**
 * The one entry a right-click on an NPC line that holds a card adds to the game's menu: "Open wiki". It is the
 * client's own kind of entry ({@code MenuAction.RUNELITE}): nothing is sent to the game. What it does is handed in, so
 * the entry can be checked without a browser.
 */
final class CardMenu
{
	private static final String OPEN_WIKI = "Open wiki";
	/** The card's title in the menu's orange, the way the game shows a target. */
	private static final String TARGET_OPEN = "<col=ff9040>";
	private static final String TARGET_CLOSE = "</col>";

	private CardMenu()
	{
	}

	/**
	 * Adds "Open wiki" to the menu for {@code card}, or nothing when there is no card. The target is the card's title.
	 * The click hands the card's wiki address to {@code browse}.
	 */
	static void addEntry(Menu menu, NpcCard card, Consumer<String> browse)
	{
		if (card == null)
		{
			return;
		}
		menu.createMenuEntry(-1)
			.setOption(OPEN_WIKI)
			.setTarget(TARGET_OPEN + card.title() + TARGET_CLOSE)
			.setType(MenuAction.RUNELITE)
			.onClick(e -> browse.accept(card.wikiUrl()));
	}
}
