package com.npcchatter;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** T25, {@link NpcCard}: the words of the card of an NPC line. */
public class NpcCardTest
{
	@Test
	public void t25ANpcWithNoCombatLevelHasATitleAHintAnAddressAndNoRows()
	{
		final NpcCard card = new NpcCard("Fur trader", 0, "Fur trader: Hey!", -1);
		assertEquals("Fur trader", card.title());
		assertTrue(card.rows().isEmpty());
		assertEquals("Right-click: Open wiki", card.hint());
		assertEquals("https://oldschool.runescape.wiki/w/Special:Search?search=Fur+trader", card.wikiUrl());
		assertEquals("Fur trader", card.wikiTitle());
		assertEquals(0, card.start());
		assertEquals(10, card.end());
		assertEquals("Fur trader: Hey!", card.plainLine());
	}

	/** T36, added 2026-11-30 with the id lookup: a known id opens that very NPC's page. */
	@Test
	public void t36AKnownIdOpensTheWikisLookupOfThatNpc()
	{
		final NpcCard card = new NpcCard("Guard", 21, "Guard: Halt!", 1158);
		assertEquals(1158, card.npcId());
		assertEquals("https://oldschool.runescape.wiki/w/Special:Lookup?type=npc&id=1158", card.wikiUrl());
		assertEquals("the moved card keeps its id", 1158, card.at(8).npcId());
	}

	@Test
	public void t25ACombatLevelIsOneRow()
	{
		final NpcCard card = new NpcCard("Fur trader", 21, "Fur trader: Hey!", -1);
		assertEquals(1, card.rows().size());
		assertEquals("Combat", card.rows().get(0).label);
		assertEquals("21", card.rows().get(0).value);
	}
}
