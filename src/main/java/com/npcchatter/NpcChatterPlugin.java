package com.npcchatter;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import javax.inject.Inject;
import net.runelite.api.Actor;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.KeyCode;
import net.runelite.api.MenuAction;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.OverheadTextChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.RuneLiteProperties;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.LinkBrowser;
import net.runelite.client.util.Text;
import okhttp3.OkHttpClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 2h NPC Chat Text: what NPCs say over their heads, and by switches what is said in dialogue boxes, goes into the chat
 * box as {@code Name: text}. Hovering the NPC's name in such a line shows a card ({@link CardOverlay}), and a right-click
 * adds "Open wiki". It never clicks, never sends chat and never changes what an NPC says.
 *
 * <p>The hand-off: every NPC line is also posted as a {@link PluginMessage} ("npc-chat-text", "line"), and start-up posts
 * ("npc-chat-text", "hello"). When 2h Chat Hover Info answers ("chat-hover-info", "here") it paints the cards and adds
 * the menu entry in the player's own theme, so this plugin paints and adds nothing until it says "gone".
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

	/** The namespace this plugin's plugin messages carry. */
	private static final String NAMESPACE = "npc-chat-text";
	/** The namespace of 2h Chat Hover Info's plugin messages. */
	private static final String HOVER_INFO = "chat-hover-info";

	@Inject
	private Client client;

	@Inject
	private ChatMessageManager chatMessageManager;

	@Inject
	private NpcChatterConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private CardOverlay overlay;

	@Inject
	private OkHttpClient okHttpClient;

	@Inject
	private Gson gson;

	@Inject
	private EventBus eventBus;

	/** What a click on "Open wiki" does with the address; a field so that a test can watch it without a browser. */
	Consumer<String> browser = LinkBrowser::browse;

	private final LineCards lineCards = new LineCards();
	private WikiSummaries summaries;
	private WikiPictures pictures;
	private WikiLookup lookup;
	/** Whether 2h Chat Hover Info has said it answers these lines. */
	private boolean handedOff;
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
		resetCards();
		summaries = new WikiSummaries(okHttpClient, gson, config);
		pictures = new WikiPictures(okHttpClient, gson, config);
		lookup = new WikiLookup(okHttpClient, config, title ->
		{
			summaries.fetch(title);
			pictures.fetch(title);
		});
		overlay.attach(lineCards, summaries, pictures, lookup);
		overlayManager.add(overlay);
		eventBus.post(new PluginMessage(NAMESPACE, "hello", Map.of("version", Version.CURRENT)));
		log.info("2h NPC Chat Text {} started on RuneLite {}", Version.CURRENT, RuneLiteProperties.getVersion());
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		gate.reset();
		watch.reset();
		resetCards();
	}

	/** Forgets the lines and the hand-off: 2h Chat Hover Info says "here" again when it still answers. */
	private void resetCards()
	{
		lineCards.reset();
		handedOff = false;
		overlay.handedOff(false);
	}

	/** 2h Chat Hover Info says "here" when it answers NPC lines, "gone" when it stops. */
	@Subscribe
	public void onPluginMessage(PluginMessage event)
	{
		if (!HOVER_INFO.equals(event.getNamespace()))
		{
			return;
		}
		if ("here".equals(event.getName()))
		{
			handedOff = true;
		}
		else if ("gone".equals(event.getName()))
		{
			handedOff = false;
		}
		else
		{
			return;
		}
		overlay.handedOff(handedOff);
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
			resetCards();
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
		else if (kind == DialogueWatch.Kind.PLAYER)
		{
			queueLine(name, text);
		}
		else if (!ignored.matches(name))
		{
			final NPC nearest = nearestNpc(name);
			npcLine(name, text, nearest == null ? 0 : nearest.getCombatLevel(), nearest == null ? -1 : nearest.getId());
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
			npcLine(name, text, ((NPC) actor).getCombatLevel(), ((NPC) actor).getId());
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

	/**
	 * A right-click on a chat line whose NPC name the mouse was on at the last frame: "Open wiki". Nothing while
	 * 2h Chat Hover Info answers, which adds its own, or with "Hover cards" off.
	 *
	 * <p>Choice: the menu's opening ({@code MenuOpened}), as Chat Hover Info does it, so the entry is added once however
	 * many entries the menu holds.
	 */
	@Subscribe
	public void onMenuOpened(MenuOpened event)
	{
		if (config.hoverCards() && !handedOff)
		{
			CardMenu.addEntry(client.getMenu(), overlay.hovered(), browser);
		}
	}

	private void buildLists()
	{
		ignored = new NameList(config.ignored());
		only = new NameList(config.only());
	}

	/**
	 * An NPC's line: it goes in the chat, is remembered for its card, is asked of the wiki (with "Hover cards" and "Wiki
	 * info" on) and is posted for 2h Chat Hover Info as ("npc-chat-text", "line") with exactly {line, name, start, end,
	 * combat}. A reply and a message box are never passed here.
	 */
	private void npcLine(String name, String text, int combat, int npcId)
	{
		queueLine(name, text);
		final String clean = Line.clean(name);
		if (clean.isEmpty())
		{
			return;
		}
		final NpcCard card = new NpcCard(clean, combat, Line.of(name, text), npcId);
		lineCards.put(card);
		if (config.hoverCards() && config.wikiInfo())
		{
			if (npcId > 0)
			{
				lookup.fetch(npcId, card.title());
			}
			else
			{
				summaries.fetch(card.wikiTitle());
				pictures.fetch(card.wikiTitle());
			}
		}
		final Map<String, Object> data = new HashMap<>();
		data.put("line", card.plainLine());
		data.put("name", card.title());
		data.put("start", card.start());
		data.put("end", card.end());
		data.put("combat", card.combat());
		data.put("npcId", card.npcId());
		eventBus.post(new PluginMessage(NAMESPACE, "line", data));
	}

	/**
	 * The NPC of this name nearest the player, null when none is on screen. A dialogue box does not say
	 * which NPC speaks, so the nearest of that name is taken.
	 */
	private NPC nearestNpc(String name)
	{
		final WorldView view = client.getTopLevelWorldView();
		final Player player = client.getLocalPlayer();
		if (view == null || player == null)
		{
			return null;
		}
		final String wanted = Line.clean(name);
		final WorldPoint from = player.getWorldLocation();
		NPC found = null;
		int nearest = Integer.MAX_VALUE;
		for (final NPC npc : view.npcs())
		{
			if (npc == null || !wanted.equalsIgnoreCase(Line.clean(npc.getName())))
			{
				continue;
			}
			final WorldPoint at = npc.getWorldLocation();
			final int distance = from == null || at == null ? Integer.MAX_VALUE - 1 : from.distanceTo(at);
			if (distance < nearest)
			{
				nearest = distance;
				found = npc;
			}
		}
		return found;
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
