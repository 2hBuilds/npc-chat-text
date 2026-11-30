package com.npcchatter;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import net.runelite.client.ui.FontManager;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * T32, {@link CardPainter}: the card of "Fur trader" at the Medium width in the Classic colours, its paragraph cut at
 * five lines.
 */
public class CardPainterTest
{
	private static final NpcCard FUR_TRADER = new NpcCard("Fur trader", 0, "Fur trader: Hey! Get your hands off there!", -1);

	/** {@code count} words, "word0 word1 word2 ...". */
	private static String words(int count)
	{
		final StringBuilder text = new StringBuilder();
		for (int word = 0; word < count; word++)
		{
			text.append(word == 0 ? "" : " ").append("word").append(word);
		}
		return text.toString();
	}

	/** The body font's metrics at 16 px. */
	private static FontMetrics bodyMetrics()
	{
		final BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = image.createGraphics();
		final FontMetrics metrics = g.getFontMetrics(FontManager.getRunescapeFont().deriveFont(16f));
		g.dispose();
		return metrics;
	}

	/** The card at the top-left of a black image; the image and the size it reports. */
	private static Object[] painted(String description)
	{
		final BufferedImage image = new BufferedImage(520, 400, BufferedImage.TYPE_INT_RGB);
		final Graphics2D g = image.createGraphics();
		final Dimension size = CardPainter.paintSplit(g, FUR_TRADER, null, 0, 0, description);
		g.dispose();
		return new Object[] {image, size};
	}

	/** A paragraph that the card's width breaks into exactly {@code lines} lines. */
	private static String paragraphOf(int lines)
	{
		final int width = CardPainter.CAP - 2 * CardPainter.INSET;
		for (int count = 1; count < 1000; count++)
		{
			if (CardPainter.wrapToWidth(words(count), bodyMetrics(), width, 99).size() == lines)
			{
				return words(count);
			}
		}
		throw new AssertionError("no paragraph of " + lines + " lines");
	}

	@Test
	public void t32AThreeLineParagraphMakesACardNoWiderThan409WithTheClassicGround()
	{
		final String paragraph = paragraphOf(3);
		final Object[] result = painted(paragraph);
		final BufferedImage image = (BufferedImage) result[0];
		final Dimension size = (Dimension) result[1];
		assertTrue("at most 409 px wide: " + size.width, size.width <= 409);
		assertEquals("the paragraph fills the width", 409, size.width);
		assertEquals("the corner pixel inside the frame is the ground", new Color(70, 61, 50).getRGB(),
			image.getRGB(2, 2));
		assertEquals("the edge is black", Color.BLACK.getRGB(), image.getRGB(0, 0));
		assertEquals("the line inside the edge", new Color(118, 104, 82).getRGB(), image.getRGB(1, 1));
		assertEquals("nothing is painted past the card", Color.BLACK.getRGB(), image.getRGB(size.width, 0));
		final int bodyHeight = bodyMetrics().getAscent() + bodyMetrics().getDescent() + 2;
		final Dimension bare = (Dimension) painted("")[1];
		assertEquals("three lines and their rule make the card taller", 3 * bodyHeight + 1 + 2 + 2,
			size.height - bare.height);
	}

	@Test
	public void t32ATallerParagraphIsCutAtFiveLines()
	{
		final FontMetrics metrics = bodyMetrics();
		final int width = CardPainter.CAP - 2 * CardPainter.INSET;
		final List<String> lines = CardPainter.wrapToWidth(words(400), metrics, width, CardPainter.LINES);
		assertEquals(5, lines.size());
		assertTrue("the last line ends in the cut: " + lines.get(4), lines.get(4).endsWith("..."));

		final int bodyHeight = metrics.getAscent() + metrics.getDescent() + 2;
		final Dimension bare = (Dimension) painted("")[1];
		final Dimension cut = (Dimension) painted(words(400))[1];
		assertEquals("five lines and their rule", 5 * bodyHeight + 1 + 2 + 2, cut.height - bare.height);
		assertTrue("at most 409 px wide: " + cut.width, cut.width <= 409);
		assertEquals("a longer text is the same card", cut, painted(words(4000))[1]);
	}
}
