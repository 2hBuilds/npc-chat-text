package com.npcchatter;

import com.google.inject.Guice;
import java.awt.Color;
import java.util.List;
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
import net.runelite.api.events.OverheadTextChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.util.Text;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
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

	@Before
	public void setUp()
	{
		client = mock(Client.class);
		chat = mock(ChatMessageManager.class);
		configManager = mock(ConfigManager.class);
		settings = new Settings();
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
}
