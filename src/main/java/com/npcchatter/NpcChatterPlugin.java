package com.npcchatter;

import com.google.inject.Provides;
import javax.inject.Inject;
import net.runelite.api.Actor;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.KeyCode;
import net.runelite.api.MenuAction;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.OverheadTextChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.RuneLiteProperties;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 2h NPC Chat Text: what NPCs say over their heads, and by switches what is said in dialogue boxes, goes into the chat
 * box as {@code Name: text}. It never clicks, never sends chat and never changes what an NPC says.
 */
@PluginDescriptor(
	name = "2h NPC Chat Text",
	internalName = "npc-chat-text",
	description = "Shows what NPCs say in your chat box, so you can read it later. (v" + Version.CURRENT + ")",
	tags = {"npc", "chat", "overhead", "dialogue", "dialog", "speech", "talk", "conversation", "text", "log", "history", "transcript", "subtitles", "accessibility", "lore", "quest"}
)
public class NpcChatterPlugin extends Plugin
{
	private static final Logger log = LoggerFactory.getLogger(NpcChatterPlugin.class);

	@Inject
	private Client client;

	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	private NpcChatterConfig config;

	@Inject
	private ConfigManager configManager;

	private final SpeechGate gate = new SpeechGate();
	private final DialogueWatch watch = new DialogueWatch();
	private NameList ignored = new NameList("");
	private NameList only = new NameList("");

	@Provides
	NpcChatterConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(NpcChatterConfig.class);
	}

	@Override
	protected void startUp()
	{
		buildLists();
		gate.reset();
		watch.reset();
		log.info("2h NPC Chat Text {} started on RuneLite {}", Version.CURRENT, RuneLiteProperties.getVersion());
	}

	@Override
	protected void shutDown()
	{
		gate.reset();
		watch.reset();
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (NpcChatterConfig.GROUP.equals(event.getGroup()))
		{
			buildLists();
		}
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		final GameState state = event.getGameState();
		if (state == GameState.LOGIN_SCREEN || state == GameState.HOPPING)
		{
			gate.reset();
			watch.reset();
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		DialogueWatch.Kind kind = DialogueWatch.Kind.NONE;
		String name = null;
		String text = null;
		if (showing(InterfaceID.ChatLeft.UNIVERSE))
		{
			if (config.dialogueNpc())
			{
				kind = DialogueWatch.Kind.NPC;
				name = widgetText(InterfaceID.ChatLeft.NAME);
				text = boxText(InterfaceID.ChatLeft.TEXT);
			}
		}
		else if (showing(InterfaceID.ChatRight.UNIVERSE))
		{
			if (config.dialoguePlayer())
			{
				kind = DialogueWatch.Kind.PLAYER;
				name = widgetText(InterfaceID.ChatRight.NAME);
				text = boxText(InterfaceID.ChatRight.TEXT);
			}
		}
		else if (showing(InterfaceID.Messagebox.UNIVERSE))
		{
			if (config.dialogueMessages())
			{
				kind = DialogueWatch.Kind.MESSAGE;
				text = boxText(InterfaceID.Messagebox.TEXT);
			}
		}

		final String line = watch.seen(kind, name, text);
		if (line == null)
		{
			return;
		}
		if (kind == DialogueWatch.Kind.MESSAGE)
		{
			queue(new ChatMessageBuilder().append(config.textColour(), line).build());
		}
		else if (kind == DialogueWatch.Kind.PLAYER || !ignored.matches(name))
		{
			queueLine(name, text);
		}
	}

	@Subscribe
	public void onOverheadTextChanged(OverheadTextChanged event)
	{
		final Actor actor = event.getActor();
		if (!(actor instanceof NPC))
		{
			return;
		}
		final Player player = client.getLocalPlayer();
		if (player == null)
		{
			return;
		}
		final WorldPoint from = player.getWorldLocation();
		final WorldPoint to = actor.getWorldLocation();
		// distanceTo is Integer.MAX_VALUE across planes, so another plane is too far whenever a distance is set.
		final int distance = from == null || to == null ? Integer.MAX_VALUE : from.distanceTo(to);
		final String dialogueText = showing(InterfaceID.ChatLeft.TEXT) ? boxText(InterfaceID.ChatLeft.TEXT) : null;
		final String name = actor.getName();
		final String text = event.getOverheadText();
		if (gate.allow(name, text, distance, System.currentTimeMillis(), config.repeatGap(), config.distance(),
			ignored, only, dialogueText))
		{
			queueLine(name, text);
			log.debug("shown {} ({} lines remembered)", Line.of(name, text), gate.size());
		}
	}

	/**
	 * Shift + right-click on an NPC: "Ignore chatter", or "Unignore chatter" when "Ignored NPCs" lists its exact name.
	 * Nothing for an NPC ignored only by a wildcard: the settings box is the one place that can change that. The entry
	 * sits just above Examine, never as the left-click action, and only edits this plugin's own setting.
	 */
	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded event)
	{
		if (!config.shiftMenu() || event.getType() != MenuAction.EXAMINE_NPC.getId()
			|| !client.isKeyPressed(KeyCode.KC_SHIFT))
		{
			return;
		}
		final NPC npc = event.getMenuEntry().getNpc();
		final String name = npc == null ? "" : Line.clean(npc.getName());
		if (name.isEmpty())
		{
			return;
		}
		final boolean listed = NameList.listsExactly(config.ignored(), name);
		if (!listed && ignored.matches(name))
		{
			return;
		}
		client.getMenu().createMenuEntry(-1)
			.setOption(listed ? "Unignore chatter" : "Ignore chatter")
			.setTarget(event.getTarget())
			.setType(MenuAction.RUNELITE)
			.setDeprioritized(true)
			.onClick(entry -> configManager.setConfiguration(NpcChatterConfig.GROUP, "ignored",
				listed ? NameList.remove(config.ignored(), name) : NameList.add(config.ignored(), name)));
	}

	private void buildLists()
	{
		ignored = new NameList(config.ignored());
		only = new NameList(config.only());
	}

	/** {@code Name: } in the name colour, the text in the text colour. */
	private void queueLine(String name, String text)
	{
		queue(new ChatMessageBuilder()
			.append(config.nameColour(), Line.clean(name) + ": ")
			.append(config.textColour(), Line.clean(text))
			.build());
	}

	private void queue(String message)
	{
		chatMessageManager.queue(QueuedMessage.builder()
			.type(ChatMessageType.CONSOLE)
			.runeLiteFormattedMessage(message)
			.build());
	}

	private boolean showing(int widgetId)
	{
		final Widget widget = client.getWidget(widgetId);
		return widget != null && !widget.isHidden();
	}

	private String widgetText(int widgetId)
	{
		final Widget widget = client.getWidget(widgetId);
		return widget == null ? null : widget.getText();
	}

	/** A dialogue box's text with its line breaks made spaces and its tags stripped. */
	private String boxText(int widgetId)
	{
		final String text = widgetText(widgetId);
		return text == null ? null : Text.sanitizeMultilineText(text);
	}
}
