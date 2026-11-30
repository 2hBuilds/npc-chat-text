package com.npcchatter;

import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Draws the card of an NPC line while the mouse is on the NPC's name in that line. It finds the line by walking the
 * chatbox's line widgets for the one under the mouse whose plain text is a line this plugin queued ({@link LineCards}),
 * and the card shows only while the mouse is on the name's own words, not elsewhere on the row. A line the game wrapped
 * into rows is one widget, so it is read row by row ({@link ChatRows}). Only while the mouse is inside the chat's
 * scroll area: a line scrolled out of the chat is not hidden, its rectangle sits over the game world. It draws nothing
 * when "Hover cards" is off, or while 2h Chat Hover Info has said it answers these lines ({@link #handedOff}). The card
 * is at the cursor, the Medium width, in the Classic look ({@link CardPainter}); it never changes the chat text.
 * Everything here runs on the client thread, in the draw call.
 *
 * <p>Choice: the card keeps the spot where it first showed for as long as the same card shows (Chat Hover Info's pick,
 * 2026-10-30: a stretched client re-blends a moving card's letters at every step); the next card opens where the mouse
 * is then.
 */
class CardOverlay extends Overlay
{
	private final Client client;
	private final NpcChatterConfig config;
	/** A scrap of canvas the card is painted on to learn its size before it is placed. */
	private final BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);

	/** The NPC lines the plugin queued; an empty store of its own until the plugin hands over its own. */
	private LineCards lines = new LineCards();
	/** The wiki's first paragraphs and pictures, handed over by the plugin at start-up; null means none. */
	private volatile WikiSummaries summaries;
	private volatile WikiPictures pictures;
	private volatile WikiLookup lookup;
	/**
	 * Whether 2h Chat Hover Info answers these lines.
	 *
	 * <p>Choice: volatile, because a plugin message may arrive on a thread other than the client thread that reads it.
	 */
	private volatile boolean handedOff;
	/** The card under the mouse, for the menu; null when the mouse is off a card's words. */
	private volatile NpcCard hovered;
	/** The card whose spot is kept, and that spot: the mouse when the card first showed. */
	private NpcCard anchored;
	private int anchorX;
	private int anchorY;
	/** Whether the last frame painted the card. */
	private boolean anchorPainted;

	@Inject
	CardOverlay(Client client, NpcChatterConfig config)
	{
		this.client = client;
		this.config = config;
		setLayer(OverlayLayer.ABOVE_WIDGETS);
		setPosition(OverlayPosition.DYNAMIC);
		setPriority(Overlay.PRIORITY_HIGH);
	}

	/** Hands the overlay the plugin's lines and the wiki's answers: called when the plugin starts. */
	void attach(LineCards lines, WikiSummaries summaries, WikiPictures pictures, WikiLookup lookup)
	{
		this.lines = lines;
		this.summaries = summaries;
		this.pictures = pictures;
		this.lookup = lookup;
		hovered = null;
	}

	/** Tells the overlay whether 2h Chat Hover Info answers these lines, so that it paints no card. */
	void handedOff(boolean handedOff)
	{
		this.handedOff = handedOff;
		if (handedOff)
		{
			hovered = null;
		}
	}

	/** The card under the mouse as of the last frame, or null; what the menu reads. */
	NpcCard hovered()
	{
		return hovered;
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		// The kept spot lives only while every frame paints the card; any frame that does not ends it.
		final boolean anchorLive = anchorPainted;
		anchorPainted = false;
		hovered = null;
		if (!config.hoverCards() || handedOff)
		{
			return null;
		}
		final Widget area = client.getWidget(InterfaceID.Chatbox.SCROLLAREA);
		final Rectangle areaBounds = area == null || area.isHidden() ? null : area.getBounds();
		final net.runelite.api.Point mouse = client.getMouseCanvasPosition();
		// Choice: nothing outside the chat's scroll area. The lines scrolled out of the chat are still its children, with
		// rectangles over the game world.
		if (areaBounds == null || mouse == null || !areaBounds.contains(mouse.getX(), mouse.getY()))
		{
			return null;
		}
		// The chat font's metrics: the card is picked with the same ones the game draws the line in.
		final FontMetrics metrics = g.getFontMetrics(FontManager.getRunescapeFont());
		NpcCard shown = find(area.getDynamicChildren(), mouse.getX(), mouse.getY(), metrics);
		if (shown == null)
		{
			shown = find(area.getStaticChildren(), mouse.getX(), mouse.getY(), metrics);
		}
		hovered = shown;
		if (shown == null)
		{
			return null;
		}
		if (anchored != shown || !anchorLive)
		{
			anchored = shown;
			anchorX = mouse.getX();
			anchorY = mouse.getY();
		}

		final BufferedImage picture = pictureOf(shown);
		final String description = descriptionOf(shown);
		final Graphics2D measure = scratch.createGraphics();
		measure.setRenderingHints(g.getRenderingHints());
		final Dimension size;
		try
		{
			size = CardPainter.paintSplit(measure, shown, picture, 0, 0, description);
		}
		finally
		{
			measure.dispose();
		}
		anchorPainted = true;
		final Rectangle at = ScreenPlace.placeCentred(new Point(anchorX, anchorY), size,
			new Dimension(client.getCanvasWidth(), client.getCanvasHeight()));
		CardPainter.paintSplit(g, shown, picture, at.x, at.y, description);
		return null;
	}

	/**
	 * The card of the first shown widget of the group that has the mouse inside its bounds, says a line the plugin queued
	 * and has the mouse on the NPC's name; null when there is none. The name is looked for where the game draws it, row by
	 * row ({@link ChatRows}).
	 */
	private NpcCard find(Widget[] widgets, int mouseX, int mouseY, FontMetrics metrics)
	{
		if (widgets == null)
		{
			return null;
		}
		for (final Widget widget : widgets)
		{
			if (widget == null || widget.isHidden())
			{
				continue;
			}
			final Rectangle bounds = widget.getBounds();
			if (bounds == null || !bounds.contains(mouseX, mouseY))
			{
				continue;
			}
			final String plain = widget.getText() == null ? null : Line.clean(widget.getText());
			final NpcCard card = lines.find(plain);
			if (card != null && ChatRows.of(plain, metrics::stringWidth, bounds).hits(card, mouseX, mouseY))
			{
				return card;
			}
		}
		return null;
	}

	/**
	 * The text of the card's description: the first paragraph of the NPC's wiki page while "Wiki info" is on, else "".
	 * "" too when no summaries were handed over and when it has not come yet, in which case it is asked for again, which
	 * does nothing while the first call is still waiting.
	 */
	private String descriptionOf(NpcCard card)
	{
		final WikiSummaries asked = summaries;
		if (asked == null || !config.wikiInfo())
		{
			return "";
		}
		final String title = titleOf(card);
		if (title == null)
		{
			return "";
		}
		final String paragraph = asked.summaryOf(title);
		if (paragraph == null)
		{
			asked.fetch(title);
			return "";
		}
		return paragraph;
	}

	/**
	 * The card's picture: while "Wiki info" is on, the one kept for the NPC's page, and when none is kept the page is
	 * asked for again, which does nothing while the first call is waiting or the page is known to have none; else none.
	 */
	private BufferedImage pictureOf(NpcCard card)
	{
		final WikiPictures asked = pictures;
		if (asked == null || !config.wikiInfo())
		{
			return null;
		}
		final String title = titleOf(card);
		if (title == null)
		{
			return null;
		}
		final BufferedImage wiki = asked.pictureOf(title);
		if (wiki == null)
		{
			asked.fetch(title);
		}
		return wiki;
	}

	/**
	 * The wiki title the card's paragraph and picture are kept under: the NPC's own page found by its id, or its name
	 * when the id is not known or the wiki has no page for it; null while the id's lookup has not answered (it is asked
	 * again, which does nothing while the first call is waiting).
	 */
	private String titleOf(NpcCard card)
	{
		final WikiLookup asked = lookup;
		if (asked == null || card.npcId() <= 0)
		{
			return card.wikiTitle();
		}
		final String title = asked.titleFor(card.npcId());
		if (title == null)
		{
			asked.fetch(card.npcId(), card.title());
		}
		return title;
	}

}
