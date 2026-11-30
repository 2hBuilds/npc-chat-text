package com.npcchatter;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import net.runelite.client.ui.FontManager;

/**
 * Draws the NPC card: the split card of 2h Chat Hover Info in its Classic look, trimmed to what an NPC line needs. A
 * brown ground with a black edge and a lighter line inside it. From the top: a header (the wiki's picture in a 64 px
 * square box when there is one, the bold title and the facts of the first row at the right end of the same line, or,
 * when they do not fit, under the title); then a rule and the description in white in at most {@value #LINES} lines; then
 * a rule and the hint in small grey type. It is as wide as its header, its description or its hint need, and never wider
 * than {@value #CAP} px (the Medium width) at the 16 px text size. The painter wraps the description itself, by pixel
 * width in the real font. Pure drawing: a {@link NpcCard}, a picture and the description text in, pixels and the card's
 * size out.
 *
 * <p>Choice: with no picture the header has no box and the text starts at the card's left; the original keeps an empty
 * 36 x 32 box for an item's sprite, which an NPC has none of.
 */
final class CardPainter
{
	/** The card's ground, solid: nothing of the game shows through it. */
	static final Color GROUND = new Color(70, 61, 50);
	/** The line inside the black edge, and the rules across the text. */
	static final Color LINE = new Color(118, 104, 82);
	/** The labels. */
	static final Color LABEL = new Color(165, 165, 165);
	/** The hint's grey. */
	static final Color HINT = new Color(135, 135, 135);
	/** The title, the values and the description: white. */
	static final Color TEXT = Color.WHITE;

	/** The gap from the card's edge to its content: the black edge and the line inside it, then the padding, in px. */
	static final int INSET = 2 + 7;
	/** The card's greatest width, in px: the Medium width at 16 px. */
	static final int CAP = 409;
	/** The most lines the paragraph takes. */
	static final int LINES = 5;
	/** The text size, in px. */
	static final int FONT_SIZE = 16;
	/** The wiki picture's square box, in px; the picture is drawn centred in it. */
	static final int PICTURE_BOX = 64;

	/** The gap between the picture and the text, in px. */
	private static final int PICTURE_GAP = 8;
	/** The air above and below a rule, in px. */
	private static final int RULE_AIR = 2;
	/** A label and its value are set apart by this. */
	private static final String LABEL_GAP = " ";
	/** The least air between a title and the facts beside it, in px. */
	private static final int FACT_GAP = 16;
	/** What a cut line ends in. */
	private static final String MORE = "...";

	private CardPainter()
	{
	}

	/**
	 * Paints the card with its top-left corner at ({@code x}, {@code y}) and returns its size. The width is as much as
	 * the widest of the header, the whole description on one line and the hint ask for, never more than {@value #CAP} px;
	 * a short card is narrow. The title is in the client's bold game font, everything else in its plain game font, the
	 * hint in its small one, all at 16 px. A null picture leaves no box. The text is antialiased.
	 *
	 * <p>Choice: the measuring pass decides the width and the drawing pass lays out again at that width, so the one
	 * layout serves both.
	 *
	 * @param description the wiki's first paragraph, "" for none
	 */
	static Dimension paintSplit(Graphics2D g, NpcCard card, BufferedImage picture, int x, int y, String description)
	{
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		final Faces faces = new Faces(g);
		final Dimension content = content(g, false, faces, card, picture, 0, 0, description);
		final int width = content.width + 2 * INSET;
		final int height = 2 * INSET + content.height + RULE_AIR + 1 + RULE_AIR + faces.hintHeight;

		g.setColor(GROUND);
		g.fillRect(x, y, width, height);
		g.setColor(Color.BLACK);
		g.drawRect(x, y, width - 1, height - 1);
		g.setColor(LINE);
		g.drawRect(x + 1, y + 1, width - 3, height - 3);

		content(g, true, faces, card, picture, x, y, description);
		int lineTop = y + INSET + content.height + RULE_AIR;
		rule(g, x + INSET, lineTop, width - 2 * INSET);
		lineTop += 1 + RULE_AIR;
		string(g, card.hint(), faces.hint, HINT, x + INSET, lineTop + faces.hintMetrics.getAscent());
		return new Dimension(width, height);
	}

	/**
	 * Lays out the content from ({@code ox}, {@code oy}), the card's top-left corner, drawing it when {@code draw};
	 * returns the width and the height of the content inside the card's inset, the height ending at the description's
	 * last line, which the hint's rule follows. In order: the header row and, when there is a description, a rule and the
	 * description.
	 */
	private static Dimension content(Graphics2D g, boolean draw, Faces faces, NpcCard card, BufferedImage picture, int ox,
		int oy, String description)
	{
		final FontMetrics body = faces.bodyMetrics;
		final int innerMax = CAP - 2 * INSET;
		final int left = ox + INSET;
		final int top = oy + INSET;

		final int paragraphNeed = Math.min(innerMax, body.stringWidth(description.trim().replaceAll("\\s+", LABEL_GAP)));
		final int hintNeed = faces.hintMetrics.stringWidth(card.hint());
		final int need = Math.max(Math.max(headerNeed(faces, card, picture, innerMax), paragraphNeed), hintNeed);
		final int inner = Math.min(innerMax, need);

		int y = top + headerRow(g, draw, faces, card, picture, left, top, inner);
		final List<String> lines = wrapToWidth(description, body, inner, LINES);
		if (!lines.isEmpty())
		{
			y += RULE_AIR;
			if (draw)
			{
				rule(g, left, y, inner);
			}
			y += 1 + RULE_AIR;
			for (final String line : lines)
			{
				if (draw)
				{
					string(g, line, faces.body, TEXT, left, y + body.getAscent());
				}
				y += faces.bodyHeight;
			}
		}
		return new Dimension(inner, y - top);
	}

	/**
	 * Lays out the first row from ({@code left}, {@code top}) across {@code innerWidth} px, drawing it when
	 * {@code draw}; returns the row's height. The picture at the left, then the bold title, cut with "..." where it would
	 * pass the right edge; the facts at the right end of the line, or, when they would not fit beside the title, under
	 * the title at the text's left, which makes the row taller by a body line.
	 */
	private static int headerRow(Graphics2D g, boolean draw, Faces faces, NpcCard card, BufferedImage picture, int left,
		int top, int innerWidth)
	{
		final FontMetrics body = faces.bodyMetrics;
		final int right = left + innerWidth;
		final int boxSize = picture == null ? 0 : PICTURE_BOX;
		final int textLeft = left + (picture == null ? 0 : PICTURE_BOX + PICTURE_GAP);
		final String name = fit(card.title(), faces.titleMetrics, Math.max(1, right - textLeft));
		final int nameWidth = faces.titleMetrics.stringWidth(name);
		final int factsWidth = rowWidth(card.rows(), body);
		final boolean under = !card.rows().isEmpty() && textLeft + nameWidth + FACT_GAP + factsWidth > right;
		final int rowHeight = Math.max(boxSize, under ? faces.titleHeight + faces.bodyHeight : faces.titleHeight);
		if (draw)
		{
			if (picture != null)
			{
				pictureInBox(g, picture, left, top);
			}
			final int titleTop = under ? top : top + (rowHeight - faces.titleHeight) / 2;
			string(g, name, faces.title, TEXT, textLeft, titleTop + faces.titleMetrics.getAscent());
			if (under)
			{
				drawRow(g, faces, card.rows(), textLeft, top + faces.titleHeight + body.getAscent());
			}
			else if (!card.rows().isEmpty())
			{
				drawRow(g, faces, card.rows(), right - factsWidth,
					top + (rowHeight - faces.bodyHeight) / 2 + body.getAscent());
			}
		}
		return rowHeight;
	}

	/**
	 * The width the header row asks for, in px: the picture, its gap, the whole title and, when there are facts, the gap
	 * and the facts, on one line. When that passes {@code innerMax} the facts go under the title, as {@link #headerRow}
	 * puts them, and the row asks for the picture, its gap and the wider of the title (cut to {@code innerMax}) and the
	 * facts.
	 */
	private static int headerNeed(Faces faces, NpcCard card, BufferedImage picture, int innerMax)
	{
		final int textLeft = picture == null ? 0 : PICTURE_BOX + PICTURE_GAP;
		final int titleWidth = faces.titleMetrics.stringWidth(card.title());
		final List<NpcCard.Pair> facts = card.rows();
		final int factsWidth = rowWidth(facts, faces.bodyMetrics);
		final int beside = textLeft + titleWidth + (facts.isEmpty() ? 0 : FACT_GAP + factsWidth);
		if (facts.isEmpty() || beside <= innerMax)
		{
			return beside;
		}
		final String fitted = fit(card.title(), faces.titleMetrics, Math.max(1, innerMax - textLeft));
		return textLeft + Math.max(faces.titleMetrics.stringWidth(fitted), factsWidth);
	}

	/**
	 * The text broken into lines of whole words no wider than {@code width} px in {@code metrics}, at most
	 * {@code maxLines}; a word wider than the width is broken. When words are left over the last line ends in "..." and
	 * still fits: whole words are dropped from its end until it does. An empty text, or a count under one, gives no
	 * lines. The wrapping stops as soon as it has one line more than it keeps, so a long paragraph costs no more than
	 * the lines shown.
	 */
	static List<String> wrapToWidth(String text, FontMetrics metrics, int width, int maxLines)
	{
		final List<String> lines = new ArrayList<>();
		final String trimmed = text.trim();
		if (trimmed.isEmpty() || maxLines < 1)
		{
			return lines;
		}
		String current = "";
		for (String word : trimmed.split("\\s+"))
		{
			final String joined = current.isEmpty() ? word : current + " " + word;
			if (metrics.stringWidth(joined) <= width)
			{
				current = joined;
				continue;
			}
			if (!current.isEmpty())
			{
				lines.add(current);
				current = "";
			}
			while (lines.size() <= maxLines && metrics.stringWidth(word) > width && word.length() > 1)
			{
				int cut = word.length() - 1;
				while (cut > 1 && metrics.stringWidth(word.substring(0, cut)) > width)
				{
					cut--;
				}
				lines.add(word.substring(0, cut));
				word = word.substring(cut);
			}
			if (lines.size() > maxLines)
			{
				break;
			}
			current = word;
		}
		if (lines.size() <= maxLines && !current.isEmpty())
		{
			lines.add(current);
		}
		if (lines.size() <= maxLines)
		{
			return lines;
		}
		final List<String> kept = new ArrayList<>(lines.subList(0, maxLines));
		kept.set(maxLines - 1, withMore(kept.get(maxLines - 1), metrics, width));
		return kept;
	}

	/** The line with "..." after it: whole words are dropped from its end until it fits {@code width} px, else it is cut. */
	private static String withMore(String line, FontMetrics metrics, int width)
	{
		String kept = line;
		while (metrics.stringWidth(kept + MORE) > width && kept.indexOf(' ') >= 0)
		{
			kept = kept.substring(0, kept.lastIndexOf(' '));
		}
		return fit(kept + MORE, metrics, width);
	}

	/** The text as it is when it fits in {@code width} px, else cut from its end and ending in "...". */
	static String fit(String text, FontMetrics metrics, int width)
	{
		if (metrics.stringWidth(text) <= width)
		{
			return text;
		}
		String cut = text;
		while (cut.length() > 1 && metrics.stringWidth(cut + MORE) > width)
		{
			cut = cut.substring(0, cut.length() - 1);
		}
		return cut.trim() + MORE;
	}

	/** A row's width: each pair's label and value, with {@link #FACT_GAP} px between pairs. */
	private static int rowWidth(List<NpcCard.Pair> row, FontMetrics metrics)
	{
		int width = 0;
		for (int i = 0; i < row.size(); i++)
		{
			final NpcCard.Pair pair = row.get(i);
			width += metrics.stringWidth(pair.label + LABEL_GAP) + metrics.stringWidth(pair.value);
			if (i < row.size() - 1)
			{
				width += FACT_GAP;
			}
		}
		return width;
	}

	/** Draws a row on {@code baseline}: each label in grey, its value in white, {@link #FACT_GAP} px between pairs. */
	private static void drawRow(Graphics2D g, Faces faces, List<NpcCard.Pair> row, int left, int baseline)
	{
		int x = left;
		for (final NpcCard.Pair pair : row)
		{
			final String head = pair.label + LABEL_GAP;
			string(g, head, faces.body, LABEL, x, baseline);
			x += faces.bodyMetrics.stringWidth(head);
			string(g, pair.value, faces.body, TEXT, x, baseline);
			x += faces.bodyMetrics.stringWidth(pair.value) + FACT_GAP;
		}
	}

	private static void string(Graphics2D g, String text, Font font, Color colour, int x, int baseline)
	{
		g.setFont(font);
		g.setColor(colour);
		g.drawString(text, x, baseline);
	}

	private static void rule(Graphics2D g, int x, int y, int width)
	{
		g.setColor(LINE);
		g.fillRect(x, y, width, 1);
	}

	/**
	 * Draws the picture centred, both ways, in the square box of {@link #PICTURE_BOX} px whose top-left corner is
	 * ({@code x}, {@code y}); a picture wider or taller than the box is drawn scaled down to fit it, its ratio kept (a
	 * guard: the wiki pictures are kept already fitted).
	 */
	private static void pictureInBox(Graphics2D g, BufferedImage image, int x, int y)
	{
		final int width = image.getWidth();
		final int height = image.getHeight();
		if (width <= PICTURE_BOX && height <= PICTURE_BOX)
		{
			g.drawImage(image, x + (PICTURE_BOX - width) / 2, y + (PICTURE_BOX - height) / 2, null);
			return;
		}
		final double scale = Math.min(PICTURE_BOX / (double) width, PICTURE_BOX / (double) height);
		final int fittedWidth = Math.max(1, (int) Math.round(width * scale));
		final int fittedHeight = Math.max(1, (int) Math.round(height * scale));
		g.drawImage(image, x + (PICTURE_BOX - fittedWidth) / 2, y + (PICTURE_BOX - fittedHeight) / 2, fittedWidth,
			fittedHeight, null);
	}

	/** The three fonts at 16 px, with their metrics and their line heights: ascent and descent, and 2. */
	private static final class Faces
	{
		final Font title;
		final Font body;
		final Font hint;
		final FontMetrics titleMetrics;
		final FontMetrics bodyMetrics;
		final FontMetrics hintMetrics;
		final int titleHeight;
		final int bodyHeight;
		final int hintHeight;

		Faces(Graphics2D g)
		{
			title = FontManager.getRunescapeBoldFont().deriveFont((float) FONT_SIZE);
			body = FontManager.getRunescapeFont().deriveFont((float) FONT_SIZE);
			hint = FontManager.getRunescapeSmallFont().deriveFont((float) FONT_SIZE);
			titleMetrics = g.getFontMetrics(title);
			bodyMetrics = g.getFontMetrics(body);
			hintMetrics = g.getFontMetrics(hint);
			titleHeight = lineHeight(titleMetrics);
			bodyHeight = lineHeight(bodyMetrics);
			hintHeight = lineHeight(hintMetrics);
		}

		private static int lineHeight(FontMetrics metrics)
		{
			return metrics.getAscent() + metrics.getDescent() + 2;
		}
	}
}
