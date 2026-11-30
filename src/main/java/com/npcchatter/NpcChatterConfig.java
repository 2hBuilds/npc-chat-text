package com.npcchatter;

import java.awt.Color;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

/**
 * The plugin's settings. Flat on purpose: every item is declared here and this interface extends {@link Config}
 * alone, because RuneLite stores defaults only for the methods declared on the interface it is given. The group and
 * the keys are frozen at first release; renaming one silently discards every player's setting.
 */
@ConfigGroup(NpcChatterConfig.GROUP)
public interface NpcChatterConfig extends Config
{
	String GROUP = "npc-chat-text";

	@Range(min = 0, max = 600)
	@Units(Units.SECONDS)
	@ConfigItem(
		keyName = "repeatGap",
		name = "Repeat gap",
		description = "The same NPC saying the same thing again within this time is not shown twice. 0 shows every time.",
		position = 1
	)
	default int repeatGap()
	{
		return 0;
	}

	@Range(min = 0, max = 50)
	@ConfigItem(
		keyName = "distance",
		name = "Distance",
		description = "Only NPCs within this many tiles are shown. 0 shows every NPC on screen.",
		position = 2
	)
	default int distance()
	{
		return 0;
	}

	@ConfigItem(
		keyName = "ignored",
		name = "Ignored NPCs",
		description = "Names that are never shown, separated by commas. * stands for any letters.",
		position = 3
	)
	default String ignored()
	{
		return "";
	}

	@ConfigItem(
		keyName = "only",
		name = "Only these NPCs",
		description = "When not empty, only these names are shown. Separated by commas; * stands for any letters.",
		position = 4
	)
	default String only()
	{
		return "";
	}

	@ConfigItem(
		keyName = "shiftMenu",
		name = "Shift right-click menu",
		description = "Hold Shift and right-click an NPC to ignore or unignore what it says.",
		position = 5
	)
	default boolean shiftMenu()
	{
		return true;
	}

	@ConfigItem(
		keyName = "dialogueNpc",
		name = "Dialogue: NPC lines",
		description = "What an NPC says to you in a dialogue box is also shown.",
		position = 6
	)
	default boolean dialogueNpc()
	{
		return true;
	}

	@ConfigItem(
		keyName = "dialoguePlayer",
		name = "Dialogue: your replies",
		description = "What you say back in a dialogue box is also shown.",
		position = 7
	)
	default boolean dialoguePlayer()
	{
		return true;
	}

	@ConfigItem(
		keyName = "dialogueMessages",
		name = "Dialogue: message boxes",
		description = "Plain message boxes with no speaker (such as \"You need a key\") are also shown.",
		position = 8
	)
	default boolean dialogueMessages()
	{
		return false;
	}

	@ConfigItem(
		keyName = "nameColour",
		name = "Name colour",
		description = "The colour of the NPC's name.",
		position = 9
	)
	default Color nameColour()
	{
		return new Color(0, 0, 128);
	}

	@ConfigItem(
		keyName = "textColour",
		name = "Text colour",
		description = "The colour of what it said.",
		position = 10
	)
	default Color textColour()
	{
		return new Color(0, 0, 0);
	}

	@ConfigItem(
		keyName = "hoverCards",
		name = "Hover cards",
		description = "Hover an NPC's name in its line for a card about it.",
		position = 11
	)
	default boolean hoverCards()
	{
		return true;
	}

	@ConfigItem(
		keyName = "wikiInfo",
		name = "Wiki info",
		description = "Cards show the wiki's first paragraph and picture. Sends only the NPC's name to oldschool.runescape.wiki.",
		position = 12
	)
	default boolean wikiInfo()
	{
		return true;
	}
}
