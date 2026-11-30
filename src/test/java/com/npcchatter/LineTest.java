package com.npcchatter;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** T1, T2 and T14: how a line and a list of names are cleaned. */
public class LineTest
{
	@Test
	public void t1TheLineIsNameColonText()
	{
		assertEquals("Guard: Halt!", Line.of("<col=ff0000>Guard</col>", " Halt!\u00a0"));
	}

	@Test
	public void t2NullAndBlankCleanToEmpty()
	{
		assertEquals("", Line.clean(null));
		assertEquals("", Line.clean("  "));
	}

	@Test
	public void t14TheNameListSplitsCleansAndMatchesWildcards()
	{
		final NameList list = new NameList(" Guard ,, MAN ,*crier");
		assertTrue(list.matches("guard"));
		assertTrue(list.matches("Man"));
		assertTrue(list.matches("Town Crier"));
		assertFalse(list.matches("Goblin"));
		assertFalse(list.isEmpty());
		assertTrue(new NameList("").isEmpty());
	}

	@Test
	public void t21AddingANamePutsItAtTheEndOnce()
	{
		assertEquals("Guard", NameList.add("", "Guard"));
		assertEquals("Guard", NameList.add(null, "<col=ffff00>Guard</col>"));
		assertEquals("man, Guard", NameList.add(" man ,, ", "Guard"));
		assertEquals("guard, man", NameList.add("guard, man", "GUARD"));
	}

	@Test
	public void t22RemovingANameKeepsWildcardsAndOtherNames()
	{
		assertEquals("man, town*", NameList.remove("Guard, man, town*", "guard"));
		assertEquals("", NameList.remove("Guard", "Guard"));
		assertEquals("town*", NameList.remove("town*", "Town crier"));
	}

	@Test
	public void t23OnlyAnExactNameCountsAsListed()
	{
		assertTrue(NameList.listsExactly("man, GUARD", "Guard"));
		assertFalse(NameList.listsExactly("town*", "Town crier"));
		assertFalse(NameList.listsExactly(null, "Guard"));
	}
}
