package com.npcchatter;

import com.npcchatter.DialogueWatch.Kind;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/** T16 to T20: each dialogue box is logged once, the moment it appears. */
public class DialogueWatchTest
{
	private final DialogueWatch watch = new DialogueWatch();

	@Test
	public void t16ABoxOpenForThreeTicksIsLoggedOnce()
	{
		assertEquals("Hans: Hello.", watch.seen(Kind.NPC, "Hans", "Hello."));
		assertNull(watch.seen(Kind.NPC, "Hans", "Hello."));
		assertNull(watch.seen(Kind.NPC, "Hans", "Hello."));
	}

	@Test
	public void t17TheSameWordsFromAnotherNpcAreKept()
	{
		assertEquals("Hans: Hello.", watch.seen(Kind.NPC, "Hans", "Hello."));
		assertEquals("Bob: Hello.", watch.seen(Kind.NPC, "Bob", "Hello."));
	}

	@Test
	public void t18TalkingAgainLaterIsLoggedAgain()
	{
		assertEquals("Hans: Hello.", watch.seen(Kind.NPC, "Hans", "Hello."));
		assertNull(watch.seen(Kind.NONE, null, null));
		assertEquals("Hans: Hello.", watch.seen(Kind.NPC, "Hans", "Hello."));
	}

	@Test
	public void t19AnotherKindIsAnotherBox()
	{
		assertEquals("Hans: Hi.", watch.seen(Kind.NPC, "Hans", "Hi."));
		assertEquals("Zezima: Hi.", watch.seen(Kind.PLAYER, "Zezima", "Hi."));
		assertEquals("Hans: Hi.", watch.seen(Kind.NPC, "Hans", "Hi."));
	}

	@Test
	public void t20MessageBoxesEmptyTextAndTags()
	{
		assertEquals("You need a key.", watch.seen(Kind.MESSAGE, null, "You need a key."));
		assertNull(watch.seen(Kind.NPC, "Hans", ""));
		assertEquals("Hans: Line one line two", watch.seen(Kind.NPC, "<col=1>Hans</col>", "Line one line two"));
	}
}
