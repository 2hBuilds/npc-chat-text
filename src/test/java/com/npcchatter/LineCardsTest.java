package com.npcchatter;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/** T24, {@link LineCards}: the NPC lines the plugin queued, found again by their exact plain text. */
public class LineCardsTest
{
	private static NpcCard card(int number)
	{
		return new NpcCard("Npc" + number, number, "Npc" + number + ": Hello.", -1);
	}

	@Test
	public void t24ARememberedLineIsFoundByItsExactTextWithNameAndCombat()
	{
		final LineCards cards = new LineCards();
		final NpcCard fur = new NpcCard("Fur trader", 21, "Fur trader: Hey! Get your hands off there!", -1);
		cards.put(fur);
		final NpcCard found = cards.find("Fur trader: Hey! Get your hands off there!");
		assertSame(fur, found);
		assertEquals("Fur trader", found.title());
		assertEquals(21, found.combat());
		assertNull("an unknown line", cards.find("Fur trader: Hey!"));
		assertNull("not exact", cards.find("Fur trader: Hey! Get your hands off there! "));
		assertNull("nothing", cards.find(null));
	}

	@Test
	public void t24TheTwoHundredAndFirstLineDropsTheFirst()
	{
		final LineCards cards = new LineCards();
		for (int i = 1; i <= LineCards.MAX; i++)
		{
			cards.put(card(i));
		}
		assertEquals("Npc1", cards.find("Npc1: Hello.").title());
		cards.put(card(LineCards.MAX + 1));
		assertNull("the first is dropped", cards.find("Npc1: Hello."));
		assertEquals("Npc2", cards.find("Npc2: Hello.").title());
		assertEquals("Npc201", cards.find("Npc201: Hello.").title());
	}

	/** T34, added 2026-11-30 for a real bug: the game's chat timestamps put "[13:34] " in front of every line. */
	@Test
	public void t34ALineWithTheGamesTimestampInFrontIsFoundWithTheNameMoved()
	{
		final LineCards cards = new LineCards();
		cards.put(new NpcCard("Fur trader", 21, "Fur trader: Hey!", -1));
		final NpcCard found = cards.find("[13:34] Fur trader: Hey!");
		assertEquals("Fur trader", found.title());
		assertEquals(8, found.start());
		assertEquals(18, found.end());
		assertNull("no space before the line", cards.find("[13:34]Fur trader: Hey!"));
		assertNull("too long a prefix", cards.find("Someone said earlier: Fur trader: Hey!"));
		assertEquals("an exact line keeps its name at 0", 0, cards.find("Fur trader: Hey!").start());
	}

	@Test
	public void t24ResetEmptiesIt()
	{
		final LineCards cards = new LineCards();
		cards.put(card(1));
		cards.reset();
		assertNull(cards.find("Npc1: Hello."));
	}
}
