package com.npcchatter;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * T3 to T13: the overhead gate. Unless a test says otherwise: gap 30, max distance 0, both lists empty, no dialogue
 * text, distance 3.
 */
public class SpeechGateTest
{
	private static final NameList NONE = new NameList("");

	private final SpeechGate gate = new SpeechGate();

	private boolean allow(String name, String text, long nowMs)
	{
		return gate.allow(name, text, 3, nowMs, 30, 0, NONE, NONE, null);
	}

	@Test
	public void t3TheRepeatGapHoldsBackTheSameLine()
	{
		assertTrue(allow("Guard", "Halt!", 0));
		assertFalse(allow("Guard", "Halt!", 10_000));
		assertTrue(allow("Guard", "Halt!", 31_000));
	}

	@Test
	public void t4GapZeroShowsEveryRepeat()
	{
		assertTrue(gate.allow("Guard", "Halt!", 3, 0, 0, 0, NONE, NONE, null));
		assertTrue(gate.allow("Guard", "Halt!", 3, 100, 0, 0, NONE, NONE, null));
	}

	@Test
	public void t5AnotherTextOrAnotherNameIsAnotherLine()
	{
		assertTrue(allow("Guard", "Halt!", 0));
		assertTrue(allow("Guard", "Move along.", 100));
		assertTrue(allow("Man", "Halt!", 200));
	}

	@Test
	public void t6CaseAndTagsDoNotMakeANewLine()
	{
		assertTrue(allow("Guard", "Halt!", 0));
		assertFalse(allow("<col=1>GUARD</col>", "halt!", 100));
	}

	@Test
	public void t7TheIgnoreListWithWildcards()
	{
		final NameList ignored = new NameList("guard, town*");
		assertFalse(gate.allow("Guard", "Halt!", 3, 0, 30, 0, ignored, NONE, null));
		assertFalse(gate.allow("Town crier", "Oyez!", 3, 0, 30, 0, ignored, NONE, null));
		assertTrue(gate.allow("Man", "Hello.", 3, 0, 30, 0, ignored, NONE, null));
	}

	@Test
	public void t8TheOnlyListAndTheIgnoreListWins()
	{
		final NameList only = new NameList("*crier");
		assertTrue(gate.allow("Town crier", "Oyez!", 3, 0, 30, 0, NONE, only, null));
		assertFalse(gate.allow("Guard", "Halt!", 3, 0, 30, 0, NONE, only, null));
		final SpeechGate other = new SpeechGate();
		assertFalse(other.allow("Town crier", "Oyez!", 3, 0, 30, 0, new NameList("town crier"), only, null));
	}

	@Test
	public void t9TheDistance()
	{
		assertTrue(gate.allow("Guard", "Halt!", 5, 0, 30, 5, NONE, NONE, null));
		assertFalse(gate.allow("Man", "Hello.", 6, 0, 30, 5, NONE, NONE, null));
		assertTrue(gate.allow("Woman", "Hi.", 40, 0, 30, 0, NONE, NONE, null));
	}

	@Test
	public void t10TheCopyOfTheOpenDialogueBoxIsNotShown()
	{
		final String box = "Hello there, adventurer.";
		assertFalse(gate.allow("Hans", "hello there, adventurer.", 3, 0, 30, 0, NONE, NONE, box));
		assertTrue(gate.allow("Hans", "Halt!", 3, 0, 30, 0, NONE, NONE, box));
	}

	@Test
	public void t11ARefusalRemembersNothing()
	{
		assertFalse(gate.allow("Guard", "Halt!", 3, 0, 30, 0, new NameList("guard"), NONE, null));
		assertTrue(gate.allow("Guard", "Halt!", 3, 100, 30, 0, NONE, NONE, null));
	}

	@Test
	public void t12AnEmptyNameOrTextIsNeverShown()
	{
		assertFalse(allow("", "Halt!", 0));
		assertFalse(allow("Guard", "", 0));
		assertFalse(allow("Guard", null, 0));
	}

	@Test
	public void t13OldLinesAreDroppedPastFiveHundred()
	{
		for (int i = 0; i < 600; i++)
		{
			assertTrue(allow("Guard", "Line " + i, 0));
		}
		assertEquals(600, gate.size());
		assertTrue(allow("Man", "Hello.", 700_000));
		assertTrue("at most 500 plus the new one, was " + gate.size(), gate.size() <= 501);
		assertTrue(allow("Guard", "Line 0", 700_000));
		assertTrue("at most 500 plus the new ones, was " + gate.size(), gate.size() <= 502);
	}
}
