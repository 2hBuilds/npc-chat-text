package com.npcchatter;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;

/**
 * Where the card goes on the game's canvas, worked out apart from any window so that it can be tested: nothing here
 * touches the screen itself, the caller hands over the room it has.
 *
 * <p>Choice: Chat Hover Info keeps this in its painter and has a second place here for windows; only the card's place is
 * kept, so the class holds that one.
 */
final class ScreenPlace
{
	/** The card opens this far above the cursor; when it opens below instead, its top is this far under it. */
	private static final int OPEN_ABOVE = 6;
	private static final int OPEN_BELOW = 18;

	private ScreenPlace()
	{
	}

	/**
	 * Where a card of {@code card} size opens for a cursor on a canvas of {@code canvas} size: centred on the cursor, its
	 * bottom edge 6 px above it. Its left edge is held between the canvas's left edge and the place where its right edge
	 * meets the canvas's right edge. If its top would pass the top of the canvas it opens below the cursor instead, its
	 * top 18 px under it, held so that its bottom does not pass the canvas's bottom.
	 */
	static Rectangle placeCentred(Point cursor, Dimension card, Dimension canvas)
	{
		final int x = Math.max(0, Math.min(cursor.x - card.width / 2, canvas.width - card.width));
		int y = cursor.y - OPEN_ABOVE - card.height;
		if (y < 0)
		{
			y = Math.min(cursor.y + OPEN_BELOW, canvas.height - card.height);
		}
		return new Rectangle(x, y, card.width, card.height);
	}
}
