package com.npcchatter;

import com.google.gson.Gson;
import com.google.inject.Guice;
import net.runelite.api.Client;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.overlay.OverlayManager;
import okhttp3.OkHttpClient;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * The real plugin class, started and stopped with mocked RuneLite services: the flow a player's client runs, without
 * a client. This plugin has no sidebar panel, so there is no button to check. Every field the plugin injects gets
 * a mock through Guice, the way RuneLite injects it; the settings are their defaults.
 */
public class NpcChatterPluginFlowTest
{
	private Client client;
	private ItemManager itemManager;
	private ChatMessageManager chatMessageManager;
	private NpcChatterPlugin plugin;

	@Before
	public void setUp()
	{
		client = Mockito.mock(Client.class);
		itemManager = Mockito.mock(ItemManager.class);
		chatMessageManager = Mockito.mock(ChatMessageManager.class);
		final ConfigManager configManager = Mockito.mock(ConfigManager.class);
		final NpcChatterConfig config = new NpcChatterConfig()
		{
		};
		// The client thread runs a task at once, in the caller's thread, so a start-up that hands work to it is seen.
		final ClientThread clientThread = Mockito.mock(ClientThread.class);
		Mockito.doAnswer(call ->
		{
			final Runnable task = call.getArgument(0);
			task.run();
			return null;
		}).when(clientThread).invoke(any(Runnable.class));
		Mockito.doAnswer(call ->
		{
			final Runnable task = call.getArgument(0);
			task.run();
			return null;
		}).when(clientThread).invokeLater(any(Runnable.class));

		plugin = new NpcChatterPlugin();
		Guice.createInjector(binder ->
		{
			binder.bind(ConfigManager.class).toInstance(configManager);
			binder.bind(Client.class).toInstance(client);
			binder.bind(ClientThread.class).toInstance(clientThread);
			binder.bind(ItemManager.class).toInstance(itemManager);
			binder.bind(ChatMessageManager.class).toInstance(chatMessageManager);
			binder.bind(NpcChatterConfig.class).toInstance(config);
			binder.bind(OkHttpClient.class).toInstance(Mockito.mock(OkHttpClient.class));
			binder.bind(Gson.class).toInstance(new Gson());
			binder.bind(EventBus.class).toInstance(Mockito.mock(EventBus.class));
			binder.bind(OverlayManager.class).toInstance(Mockito.mock(OverlayManager.class));
		}).injectMembers(plugin);
	}

	@Test
	public void thePluginStartsUpAndShutsDownAndStartsAgain()
	{
		plugin.startUp();
		plugin.shutDown();
		plugin.startUp();
		plugin.shutDown();
	}

	@Test
	public void startingUpAndShuttingDownCallNothingOnTheClientOrTheChat()
	{
		plugin.startUp();
		plugin.shutDown();
		verifyNoInteractions(client, itemManager, chatMessageManager);
	}
}
