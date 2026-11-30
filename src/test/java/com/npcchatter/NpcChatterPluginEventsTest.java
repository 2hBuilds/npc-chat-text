package com.npcchatter;

import com.google.gson.Gson;
import com.google.inject.Guice;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.KeyCode;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.OverheadTextChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.Text;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The plugin's event handlers driven through a mocked client: what reaches the chat box for overhead lines and
 * dialogue boxes, with the settings changed between events. Unless a test says otherwise the settings are the
 * defaults except a repeat gap of 30 s, the player stands at (3200, 3200, 0) and the NPC "Guard" three tiles east.
 */
public class NpcChatterPluginEventsTest
{
	private static final WorldPoint HERE = new WorldPoint(3200, 3200, 0);

	/** The settings, each one changeable by a test. */
	private static final class Settings implements NpcChatterConfig
	{
		int gap = 30;
		int distance = 0;
		String ignored = "";
		String only = "";
		boolean shiftMenu = true;
		boolean npcLines = true;
		boolean replies = true;
		boolean messages = false;
		Color name = new Color(0, 0, 128);
		Color text = new Color(0, 0, 0);
		boolean hoverCards = true;
		boolean wikiInfo = true;

		@Override
		public boolean hoverCards()
		{
			return hoverCards;
		}

		@Override
		public boolean wikiInfo()
		{
			return wikiInfo;
		}

		@Override
		public int repeatGap()
		{
			return gap;
		}

		@Override
		public int distance()
		{
			return distance;
		}

		@Override
		public String ignored()
		{
			return ignored;
		}

		@Override
		public String only()
		{
			return only;
		}

		@Override
		public boolean shiftMenu()
		{
			return shiftMenu;
		}

		@Override
		public boolean dialogueNpc()
		{
			return npcLines;
		}

		@Override
		public boolean dialoguePlayer()
		{
			return replies;
		}

		@Override
		public boolean dialogueMessages()
		{
			return messages;
		}

		@Override
		public Color nameColour()
		{
			return name;
		}

		@Override
		public Color textColour()
		{
			return text;
		}
	}

	private Client client;
	private ChatMessageManager chat;
	private ConfigManager configManager;
	private Settings settings;
	private NpcChatterPlugin plugin;
	private OkHttpClient okHttp;
	private Call call;
	private EventBus eventBus;
	private OverlayManager overlayManager;
	private CardOverlay overlay;

	@Before
	public void setUp()
	{
		client = mock(Client.class);
		chat = mock(ChatMessageManager.class);
		configManager = mock(ConfigManager.class);
		settings = new Settings();
		okHttp = mock(OkHttpClient.class);
		call = mock(Call.class);
		when(okHttp.newCall(any(Request.class))).thenReturn(call);
		eventBus = mock(EventBus.class);
		overlayManager = mock(OverlayManager.class);
		overlay = new CardOverlay(client, settings);
		when(client.getCanvasWidth()).thenReturn(765);
		when(client.getCanvasHeight()).thenReturn(503);
		final Player me = mock(Player.class);
		when(me.getWorldLocation()).thenReturn(HERE);
		when(client.getLocalPlayer()).thenReturn(me);

		plugin = new NpcChatterPlugin();
		Guice.createInjector(binder ->
		{
			binder.bind(Client.class).toInstance(client);
			binder.bind(ChatMessageManager.class).toInstance(chat);
			binder.bind(ConfigManager.class).toInstance(configManager);
			binder.bind(NpcChatterConfig.class).toInstance(settings);
			binder.bind(OkHttpClient.class).toInstance(okHttp);
			binder.bind(Gson.class).toInstance(new Gson());
			binder.bind(EventBus.class).toInstance(eventBus);
			binder.bind(OverlayManager.class).toInstance(overlayManager);
			binder.bind(CardOverlay.class).toInstance(overlay);
		}).injectMembers(plugin);
		plugin.startUp();
	}

	private static NPC npc(String name, WorldPoint where)
	{
		final NPC npc = mock(NPC.class);
		when(npc.getName()).thenReturn(name);
		when(npc.getWorldLocation()).thenReturn(where);
		return npc;
	}

	private void say(String name, String text)
	{
		plugin.onOverheadTextChanged(new OverheadTextChanged(npc(name, HERE.dx(3)), text));
	}

	private void show(int widgetId, String text)
	{
		final Widget widget = mock(Widget.class);
		when(widget.isHidden()).thenReturn(false);
		when(widget.getText()).thenReturn(text);
		when(client.getWidget(widgetId)).thenReturn(widget);
	}

	private void openNpcBox(String name, String text)
	{
		show(InterfaceID.ChatLeft.UNIVERSE, null);
		show(InterfaceID.ChatLeft.NAME, name);
		show(InterfaceID.ChatLeft.TEXT, text);
	}

	private void openPlayerBox(String name, String text)
	{
		show(InterfaceID.ChatRight.UNIVERSE, null);
		show(InterfaceID.ChatRight.NAME, name);
		show(InterfaceID.ChatRight.TEXT, text);
	}

	private void closeBoxes()
	{
		Mockito.reset(client);
		final Player me = mock(Player.class);
		when(me.getWorldLocation()).thenReturn(HERE);
		when(client.getLocalPlayer()).thenReturn(me);
	}

	private void tick()
	{
		plugin.onGameTick(new GameTick());
	}

	private void configChanged(String group)
	{
		final ConfigChanged event = new ConfigChanged();
		event.setGroup(group);
		plugin.onConfigChanged(event);
	}

	/** Every message queued so far. */
	private List<QueuedMessage> queued()
	{
		final ArgumentCaptor<QueuedMessage> captor = ArgumentCaptor.forClass(QueuedMessage.class);
		verify(chat, atLeast(0)).queue(captor.capture());
		return captor.getAllValues();
	}

	/** The plain text of every line queued so far, tags stripped. */
	private List<String> lines()
	{
		return queued().stream().map(m -> Text.removeTags(m.getRuneLiteFormattedMessage())).collect(Collectors.toList());
	}

	@Test
	public void anNpcsOverheadLineIsOneConsoleLineInBothColours()
	{
		say("Guard", "Halt!");
		final List<QueuedMessage> queued = queued();
		assertEquals(1, queued.size());
		assertEquals(ChatMessageType.CONSOLE, queued.get(0).getType());
		final String value = queued.get(0).getRuneLiteFormattedMessage();
		assertEquals("Guard: Halt!", Text.removeTags(value));
		assertTrue(value, value.contains("<col=000080>Guard: "));
		assertTrue(value, value.contains("<col=000000>Halt!"));
	}

	@Test
	public void aPlayersOverheadLineIsNeverShown()
	{
		final Player other = mock(Player.class);
		when(other.getName()).thenReturn("Zezima");
		when(other.getWorldLocation()).thenReturn(HERE);
		plugin.onOverheadTextChanged(new OverheadTextChanged(other, "Buying gf"));
		assertTrue(lines().isEmpty());
	}

	@Test
	public void nothingIsShownWithNoLocalPlayer()
	{
		when(client.getLocalPlayer()).thenReturn(null);
		say("Guard", "Halt!");
		assertTrue(lines().isEmpty());
	}

	@Test
	public void theDistanceSettingCountsTiles()
	{
		settings.distance = 2;
		plugin.onOverheadTextChanged(new OverheadTextChanged(npc("Guard", HERE.dx(3)), "Halt!"));
		plugin.onOverheadTextChanged(new OverheadTextChanged(npc("Man", HERE.dx(2)), "Hello."));
		assertEquals(List.of("Man: Hello."), lines());
	}

	@Test
	public void anotherPlaneIsTooFarOnlyWhenADistanceIsSet()
	{
		final WorldPoint upstairs = new WorldPoint(3200, 3200, 1);
		settings.distance = 5;
		plugin.onOverheadTextChanged(new OverheadTextChanged(npc("Guard", upstairs), "Halt!"));
		assertTrue(lines().isEmpty());
		settings.distance = 0;
		plugin.onOverheadTextChanged(new OverheadTextChanged(npc("Guard", upstairs), "Halt!"));
		assertEquals(List.of("Guard: Halt!"), lines());
	}

	@Test
	public void theSameLineTwiceIsShownOnceAndAGapOfZeroShowsBoth()
	{
		say("Guard", "Halt!");
		say("Guard", "Halt!");
		assertEquals(1, lines().size());
		settings.gap = 0;
		say("Guard", "Halt!");
		assertEquals(2, lines().size());
	}

	@Test
	public void theOverheadCopyOfTheOpenBoxIsNotShownButTheBoxLineIs()
	{
		openNpcBox("Hans", "Hello there,<br>adventurer.");
		say("Hans", "Hello there, adventurer.");
		assertTrue(lines().isEmpty());
		tick();
		assertEquals(List.of("Hans: Hello there, adventurer."), lines());
		say("Guard", "Halt!");
		assertEquals(List.of("Hans: Hello there, adventurer.", "Guard: Halt!"), lines());
	}

	@Test
	public void aBoxOpenForManyTicksIsLoggedOnceAndAgainAfterItCloses()
	{
		openNpcBox("Hans", "Hello.");
		tick();
		tick();
		tick();
		assertEquals(List.of("Hans: Hello."), lines());
		closeBoxes();
		tick();
		openNpcBox("Hans", "Hello.");
		tick();
		assertEquals(List.of("Hans: Hello.", "Hans: Hello."), lines());
	}

	@Test
	public void aPlayersReplyIsLoggedWithTheirName()
	{
		openPlayerBox("Zezima", "Hi.");
		tick();
		assertEquals(List.of("Zezima: Hi."), lines());
	}

	@Test
	public void aBoxWithLineBreaksBecomesOneLine()
	{
		openNpcBox("<col=1>Hans</col>", "Line one<br>line two");
		tick();
		assertEquals(List.of("Hans: Line one line two"), lines());
	}

	@Test
	public void switchedOffNpcLinesShowNothingAndDoNotFallThroughToAnotherBox()
	{
		settings.npcLines = false;
		openNpcBox("Hans", "Hello.");
		openPlayerBox("Zezima", "Hi.");
		tick();
		assertTrue(lines().isEmpty());
	}

	@Test
	public void switchingNpcLinesOnMidConversationLogsTheOpenBox()
	{
		settings.npcLines = false;
		openNpcBox("Hans", "Hello.");
		tick();
		settings.npcLines = true;
		tick();
		assertEquals(List.of("Hans: Hello."), lines());
	}

	@Test
	public void switchedOffRepliesShowNothing()
	{
		settings.replies = false;
		openPlayerBox("Zezima", "Hi.");
		tick();
		assertTrue(lines().isEmpty());
	}

	@Test
	public void messageBoxesAreOffByDefaultAndWhenOnAreTheTextAloneInTheTextColour()
	{
		show(InterfaceID.Messagebox.UNIVERSE, null);
		show(InterfaceID.Messagebox.TEXT, "You need a key<br>to open this door.");
		tick();
		assertTrue(lines().isEmpty());
		settings.messages = true;
		tick();
		assertEquals(List.of("You need a key to open this door."), lines());
		final String value = queued().get(0).getRuneLiteFormattedMessage();
		assertTrue(value, value.contains("<col=000000>You need a key"));
		assertFalse(value, value.contains("000080"));
	}

	@Test
	public void anIgnoredNpcsBoxIsSilentButTheReplyIsNot()
	{
		settings.ignored = "hans";
		configChanged(NpcChatterConfig.GROUP);
		openNpcBox("Hans", "Hello.");
		tick();
		closeBoxes();
		openPlayerBox("Zezima", "Hi.");
		tick();
		assertEquals(List.of("Zezima: Hi."), lines());
	}

	@Test
	public void dialogueSkipsTheGapTheDistanceAndTheOnlyList()
	{
		settings.only = "guard";
		settings.distance = 1;
		configChanged(NpcChatterConfig.GROUP);
		openNpcBox("Hans", "Hello.");
		tick();
		closeBoxes();
		tick();
		openNpcBox("Hans", "Hello.");
		tick();
		assertEquals(List.of("Hans: Hello.", "Hans: Hello."), lines());
	}

	@Test
	public void theListsAreRebuiltOnlyForThisPluginsGroup()
	{
		settings.ignored = "guard";
		configChanged("some-other-plugin");
		say("Guard", "Halt!");
		assertEquals(List.of("Guard: Halt!"), lines());
		configChanged(NpcChatterConfig.GROUP);
		say("Guard", "Move along.");
		assertEquals(List.of("Guard: Halt!"), lines());
	}

	@Test
	public void theOnlyListLetsOnlyItsNamesThrough()
	{
		settings.only = "*crier";
		configChanged(NpcChatterConfig.GROUP);
		say("Guard", "Halt!");
		say("Town crier", "Oyez!");
		assertEquals(List.of("Town crier: Oyez!"), lines());
	}

	@Test
	public void hoppingForgetsTheRepeatGap()
	{
		say("Guard", "Halt!");
		final GameStateChanged hop = new GameStateChanged();
		hop.setGameState(GameState.HOPPING);
		plugin.onGameStateChanged(hop);
		say("Guard", "Halt!");
		assertEquals(2, lines().size());
	}

	@Test
	public void loadingKeepsTheRepeatGap()
	{
		say("Guard", "Halt!");
		final GameStateChanged loading = new GameStateChanged();
		loading.setGameState(GameState.LOADING);
		plugin.onGameStateChanged(loading);
		say("Guard", "Halt!");
		assertEquals(1, lines().size());
	}

	/** The entry the plugin added to the menu, or null; the right-click is on "Guard", Shift held or not. */
	private MenuEntry rightClick(String npcName, MenuAction type, boolean shift)
	{
		final Menu menu = mock(Menu.class);
		final MenuEntry added = mock(MenuEntry.class, Answers.RETURNS_SELF);
		when(client.getMenu()).thenReturn(menu);
		when(menu.createMenuEntry(-1)).thenReturn(added);
		when(client.isKeyPressed(KeyCode.KC_SHIFT)).thenReturn(shift);
		final MenuEntry examine = mock(MenuEntry.class);
		when(examine.getType()).thenReturn(type);
		when(examine.getTarget()).thenReturn("<col=ffff00>" + npcName);
		final NPC target = npc(npcName, HERE);
		when(examine.getNpc()).thenReturn(target);
		plugin.onMenuEntryAdded(new MenuEntryAdded(examine));
		return Mockito.mockingDetails(menu).getInvocations().isEmpty() ? null : added;
	}

	private void click(MenuEntry added)
	{
		@SuppressWarnings("unchecked")
		final ArgumentCaptor<Consumer<MenuEntry>> onClick = ArgumentCaptor.forClass(Consumer.class);
		verify(added).onClick(onClick.capture());
		onClick.getValue().accept(added);
	}

	@Test
	public void shiftRightClickOffersIgnoreAndTheClickAddsTheName()
	{
		settings.ignored = "man";
		configChanged(NpcChatterConfig.GROUP);
		final MenuEntry added = rightClick("Guard", MenuAction.EXAMINE_NPC, true);
		verify(added).setOption("Ignore chatter");
		verify(added).setType(MenuAction.RUNELITE);
		verify(added).setDeprioritized(true);
		click(added);
		verify(configManager).setConfiguration(NpcChatterConfig.GROUP, "ignored", "man, Guard");
	}

	@Test
	public void aListedNpcOffersUnignoreAndTheClickRemovesTheName()
	{
		settings.ignored = "Guard, man";
		configChanged(NpcChatterConfig.GROUP);
		final MenuEntry added = rightClick("Guard", MenuAction.EXAMINE_NPC, true);
		verify(added).setOption("Unignore chatter");
		click(added);
		verify(configManager).setConfiguration(NpcChatterConfig.GROUP, "ignored", "man");
	}

	@Test
	public void noEntryWithoutShiftWithTheSwitchOffOnAnotherEntryOrForAWildcard()
	{
		assertEquals(null, rightClick("Guard", MenuAction.EXAMINE_NPC, false));
		assertEquals(null, rightClick("Guard", MenuAction.NPC_FIRST_OPTION, true));
		settings.shiftMenu = false;
		assertEquals(null, rightClick("Guard", MenuAction.EXAMINE_NPC, true));
		settings.shiftMenu = true;
		settings.ignored = "town*";
		configChanged(NpcChatterConfig.GROUP);
		assertEquals(null, rightClick("Town crier", MenuAction.EXAMINE_NPC, true));
	}

	@Test
	public void restartingThePluginForgetsTheRepeatGap()
	{
		say("Guard", "Halt!");
		plugin.shutDown();
		plugin.startUp();
		say("Guard", "Halt!");
		assertEquals(2, lines().size());
	}

	/** Every plugin message posted so far. */
	private List<PluginMessage> posted()
	{
		final ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
		verify(eventBus, atLeast(0)).post(captor.capture());
		final List<PluginMessage> messages = new ArrayList<>();
		for (final Object event : captor.getAllValues())
		{
			if (event instanceof PluginMessage)
			{
				messages.add((PluginMessage) event);
			}
		}
		return messages;
	}

	/** The plugin messages posted so far with this name. */
	private List<PluginMessage> posted(String name)
	{
		final List<PluginMessage> named = new ArrayList<>();
		for (final PluginMessage message : posted())
		{
			if (name.equals(message.getName()))
			{
				named.add(message);
			}
		}
		return named;
	}

	/** The wiki requests made so far whose query asks for {@code what}, "extracts" or "pageimages". */
	private int wikiCalls(String what)
	{
		final ArgumentCaptor<Request> captor = ArgumentCaptor.forClass(Request.class);
		verify(okHttp, atLeast(0)).newCall(captor.capture());
		int count = 0;
		for (final Request request : captor.getAllValues())
		{
			if (what.equals(request.url().queryParameter("prop")))
			{
				count++;
			}
		}
		return count;
	}

	@Test
	public void t27WithWikiInfoOffNoLineAsksTheWiki()
	{
		settings.wikiInfo = false;
		say("Fur trader", "Hey! Get your hands off there!");
		say("Fur trader", "Hey!");
		verify(okHttp, never()).newCall(any(Request.class));
	}

	@Test
	public void t28TheSameNpcAsksTheWikiOnceAndAnotherNpcOnceMore()
	{
		say("Fur trader", "Hey! Get your hands off there!");
		say("Fur trader", "Hey!");
		assertEquals("one question for the paragraph", 1, wikiCalls("extracts"));
		assertEquals("one for the picture", 1, wikiCalls("pageimages"));
		say("Man", "Hello.");
		assertEquals(2, wikiCalls("extracts"));
		assertEquals(2, wikiCalls("pageimages"));
		verify(okHttp, org.mockito.Mockito.times(4)).newCall(any(Request.class));
	}

	@Test
	public void t28WithHoverCardsOffNoLineAsksTheWiki()
	{
		settings.hoverCards = false;
		say("Fur trader", "Hey!");
		verify(okHttp, never()).newCall(any(Request.class));
	}

	/** T37, added 2026-11-30 with the id lookup: an NPC with an id asks the wiki which page it is, not its name. */
	@Test
	public void t37AnNpcWithAnIdAsksTheLookupOnceAndNotItsName()
	{
		final NPC guard = npc("Guard", HERE.dx(3));
		when(guard.getId()).thenReturn(1158);
		plugin.onOverheadTextChanged(new OverheadTextChanged(guard, "Halt!"));
		plugin.onOverheadTextChanged(new OverheadTextChanged(guard, "Move along."));
		final ArgumentCaptor<Request> captor = ArgumentCaptor.forClass(Request.class);
		verify(okHttp, org.mockito.Mockito.times(1)).newCall(captor.capture());
		assertEquals("HEAD", captor.getValue().method());
		assertEquals("https://oldschool.runescape.wiki/w/Special:Lookup?type=npc&id=1158", captor.getValue().url().toString());
		assertEquals("no question by the name", 0, wikiCalls("extracts"));
		assertEquals(1158, posted("line").get(0).getData().get("npcId"));
	}

	@Test
	public void t29StartUpSaysHelloAndAnNpcLineIsPostedWithExactlySixFields()
	{
		assertEquals(1, posted("hello").size());
		assertEquals("npc-chat-text", posted("hello").get(0).getNamespace());
		assertEquals(Map.of("version", Version.CURRENT), posted("hello").get(0).getData());

		final NPC trader = npc("Fur trader", HERE.dx(3));
		when(trader.getCombatLevel()).thenReturn(21);
		plugin.onOverheadTextChanged(new OverheadTextChanged(trader, "Hey! Get your hands off there!"));
		assertEquals(1, posted("line").size());
		final PluginMessage line = posted("line").get(0);
		assertEquals("npc-chat-text", line.getNamespace());
		// The npcId field was added 2026-11-30 with the id lookup, at the user's request.
		assertEquals(Set.of("line", "name", "start", "end", "combat", "npcId"), line.getData().keySet());
		assertEquals("Fur trader: Hey! Get your hands off there!", line.getData().get("line"));
		assertEquals("Fur trader", line.getData().get("name"));
		assertEquals(0, line.getData().get("start"));
		assertEquals(10, line.getData().get("end"));
		assertEquals(21, line.getData().get("combat"));
	}

	@Test
	public void t29ARepliesAndAMessageBoxPostNothing()
	{
		settings.messages = true;
		openPlayerBox("Zezima", "Hi.");
		tick();
		closeBoxes();
		show(InterfaceID.Messagebox.UNIVERSE, null);
		show(InterfaceID.Messagebox.TEXT, "You need a key.");
		tick();
		assertEquals(2, lines().size());
		assertTrue(posted("line").isEmpty());
	}

	@Test
	public void t29ADialogueLineOfAnNpcIsPostedWithTheNearestNpcsLevel()
	{
		openNpcBox("Hans", "Hello there.");
		tick();
		assertEquals(1, posted("line").size());
		assertEquals("Hans: Hello there.", posted("line").get(0).getData().get("line"));
		assertEquals(0, posted("line").get(0).getData().get("combat"));
	}

	/** The chat's scroll area holds one line, and the mouse is {@code mouseX} px in from its left, on its first row. */
	private void hoverOn(String lineText, int mouseX)
	{
		final Widget line = mock(Widget.class);
		when(line.isHidden()).thenReturn(false);
		when(line.getText()).thenReturn(lineText);
		when(line.getBounds()).thenReturn(new Rectangle(10, 400, 480, 14));
		final Widget area = mock(Widget.class);
		when(area.isHidden()).thenReturn(false);
		when(area.getBounds()).thenReturn(new Rectangle(0, 380, 500, 100));
		when(area.getDynamicChildren()).thenReturn(new Widget[] {line});
		when(client.getWidget(InterfaceID.Chatbox.SCROLLAREA)).thenReturn(area);
		when(client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(10 + mouseX, 405));
	}

	private static final String TRADER_LINE = "<col=000080>Fur trader: </col><col=000000>Hey!</col>";

	/** Draws one frame of the overlay on a clear canvas and says whether anything was painted. */
	private boolean paintsACard()
	{
		final BufferedImage canvas = new BufferedImage(765, 503, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D g = canvas.createGraphics();
		overlay.render(g);
		g.dispose();
		for (int y = 0; y < canvas.getHeight(); y++)
		{
			for (int x = 0; x < canvas.getWidth(); x++)
			{
				if (canvas.getRGB(x, y) != 0)
				{
					return true;
				}
			}
		}
		return false;
	}

	/** Right-clicks with the menu mocked; the entry added, or null when the plugin added none. */
	private MenuEntry openMenu()
	{
		final Menu menu = mock(Menu.class);
		final MenuEntry added = mock(MenuEntry.class, Answers.RETURNS_SELF);
		when(client.getMenu()).thenReturn(menu);
		when(menu.createMenuEntry(-1)).thenReturn(added);
		plugin.onMenuOpened(new MenuOpened());
		return Mockito.mockingDetails(menu).getInvocations().isEmpty() ? null : added;
	}

	@Test
	public void t30WhileChatHoverInfoAnswersNeitherTheCardNorTheEntryShows()
	{
		say("Fur trader", "Hey!");
		hoverOn(TRADER_LINE, 5);
		assertTrue("the card shows over a known line", paintsACard());

		plugin.onPluginMessage(new PluginMessage("chat-hover-info", "here"));
		assertFalse("no card once Chat Hover Info answers", paintsACard());
		assertNull(openMenu());

		plugin.onPluginMessage(new PluginMessage("chat-hover-info", "gone"));
		assertTrue("the card is back", paintsACard());
		assertNotEquals(null, openMenu());
	}

	@Test
	public void t30AnotherNamespaceAndHoppingChangeTheHandOffAsTheyShould()
	{
		say("Fur trader", "Hey!");
		hoverOn(TRADER_LINE, 5);
		plugin.onPluginMessage(new PluginMessage("some-other-plugin", "here"));
		assertTrue("another plugin's word is no hand-off", paintsACard());
		plugin.onPluginMessage(new PluginMessage("chat-hover-info", "here"));
		assertFalse(paintsACard());
		final GameStateChanged login = new GameStateChanged();
		login.setGameState(GameState.LOGIN_SCREEN);
		plugin.onGameStateChanged(login);
		say("Fur trader", "Hey!");
		assertTrue("the hand-off is forgotten at the login screen", paintsACard());
	}

	@Test
	public void t31RightClickingAKnownNpcLineAddsOneOpenWikiThatBrowsesTheAddress()
	{
		say("Fur trader", "Hey!");
		hoverOn(TRADER_LINE, 5);
		assertTrue(paintsACard());
		final List<String> browsed = new ArrayList<>();
		plugin.browser = browsed::add;
		final MenuEntry added = openMenu();
		verify(added).setOption("Open wiki");
		verify(added).setType(MenuAction.RUNELITE);
		click(added);
		assertEquals(List.of("https://oldschool.runescape.wiki/w/Special:Search?search=Fur+trader"), browsed);
	}

	@Test
	public void t31AnUnknownLineOrTheMouseOffTheNameAddsNoEntry()
	{
		hoverOn(TRADER_LINE, 5);
		paintsACard();
		assertNull("a line this plugin did not queue", openMenu());

		say("Fur trader", "Hey!");
		hoverOn(TRADER_LINE, 300);
		paintsACard();
		assertNull("the mouse is on the words, not the name", openMenu());
	}

	@Test
	public void t31HoverCardsOffAddsNoEntryAndPaintsNothing()
	{
		say("Fur trader", "Hey!");
		hoverOn(TRADER_LINE, 5);
		assertTrue(paintsACard());
		settings.hoverCards = false;
		assertNull(openMenu());
		assertFalse(paintsACard());
	}
}
