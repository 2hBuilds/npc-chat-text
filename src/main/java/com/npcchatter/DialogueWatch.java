package com.npcchatter;

/**
 * Told once per game tick which dialogue box is open, it gives the line to log the first time a box is seen and
 * nothing while the same box stays open. Used on the client thread only.
 */
final class DialogueWatch
{
	/** The kind of box open: an NPC speaking, the player replying, a plain message, or none. */
	enum Kind
	{
		NPC,
		PLAYER,
		MESSAGE,
		NONE
	}

	private Kind lastKind;
	private String lastName;
	private String lastText;

	/**
	 * The line to log for the box open now, or null: null when no box is open (the last box is forgotten), when the
	 * box has no text yet, or when it is the same box as last time. A message box's line is its text alone.
	 */
	String seen(Kind kind, String name, String text)
	{
		if (kind == Kind.NONE)
		{
			reset();
			return null;
		}
		final String cleanName = kind == Kind.MESSAGE ? "" : Line.clean(name);
		final String cleanText = Line.clean(text);
		if (cleanText.isEmpty())
		{
			return null;
		}
		if (kind == lastKind && cleanName.equals(lastName) && cleanText.equals(lastText))
		{
			return null;
		}
		lastKind = kind;
		lastName = cleanName;
		lastText = cleanText;
		return kind == Kind.MESSAGE ? cleanText : Line.of(cleanName, cleanText);
	}

	void reset()
	{
		lastKind = null;
		lastName = null;
		lastText = null;
	}
}
