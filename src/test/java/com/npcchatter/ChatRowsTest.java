package com.npcchatter;

import java.awt.Rectangle;
import java.util.function.ToIntFunction;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** {@link ChatRows}: where the game breaks a wrapped line, the row a word is on, and a card's name row by row. */
public class ChatRowsTest
{
	/** Ten pixels a character. */
	private static final ToIntFunction<String> TEN = s -> s.length() * 10;

	/** A card whose name is {@code name}, standing at the start of its line. */
	private static NpcCard named(String name)
	{
		return new NpcCard(name, 1, name + ": a line", -1);
	}

	@Test
	public void breaksAtSpacesLikeTheGame()
	{
		final ChatRows two = ChatRows.of("aaaa bbbb cccc dddd", TEN, new Rectangle(0, 400, 100, 28));
		assertEquals(2, two.rows());
		assertEquals(0, two.start(0));
		assertEquals(9, two.end(0));
		assertEquals(10, two.start(1));
		assertEquals(19, two.end(1));
		assertEquals(0, two.rowOf(0));
		assertEquals("the break space is on the row before", 0, two.rowOf(9));
		assertEquals(1, two.rowOf(10));
		assertEquals(1, two.rowOf(18));
		assertEquals("an index past the text is on the last row", 1, two.rowOf(19));
		assertEquals(50, two.x(5));
		assertEquals(0, two.x(10));
		assertEquals(50, two.x(15));
		assertEquals(0, two.rowAt(405));
		assertEquals(1, two.rowAt(420));
		assertEquals("above the widget is the first row", 0, two.rowAt(399));
		assertEquals("below it is the last", 1, two.rowAt(500));

		final ChatRows one = ChatRows.of("aaaa", TEN, new Rectangle(0, 400, 100, 14));
		assertEquals(1, one.rows());
		assertEquals(0, one.rowAt(407));
		assertEquals(40, one.x(4));

		final ChatRows empty = ChatRows.of("", TEN, new Rectangle(0, 400, 100, 14));
		assertEquals(1, empty.rows());
		assertEquals(0, empty.start(0));
		assertEquals(0, empty.end(0));

		final ChatRows wide = ChatRows.of("aaaaaaaaaaaa bb", TEN, new Rectangle(0, 400, 100, 28));
		assertEquals("a word wider than the row stands alone, uncut", 2, wide.rows());
		assertEquals(12, wide.end(0));
		assertEquals(13, wide.start(1));
		assertEquals(15, wide.end(1));
	}

	@Test
	public void theMouseHitsTheNameOnItsOwnRowOnly()
	{
		final ChatRows two = ChatRows.of("aaaa bbbb cccc dddd", TEN, new Rectangle(0, 400, 100, 28));
		final NpcCard first = named("aaaa");
		assertTrue("on the name", two.hits(first, 20, 405));
		assertFalse("right of the name on the first row", two.hits(first, 45, 405));
		assertFalse("under the name, on the second row", two.hits(first, 20, 420));

		final NpcCard across = named("aaaa bbbb cccc");
		assertTrue("the first row's piece", two.hits(across, 60, 405));
		assertTrue("the second row's piece", two.hits(across, 20, 420));
		assertFalse("under the first row's piece, on the second row", two.hits(across, 60, 420));
		assertFalse("right of the words on the second row", two.hits(across, 45, 420));
	}
}
