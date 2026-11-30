package com.npcchatter;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The wiki page of one NPC, found by its id: many NPCs share a name whose wiki page is only a list ("Guard", "Man", "Fur
 * trader"), and the wiki's own {@code Special:Lookup} sends an NPC id to the page of that very NPC ("Warrior (Lost
 * City)"). What is sent is the id and nothing else, to {@code oldschool.runescape.wiki}, through RuneLite's own HTTP
 * client with this plugin's User-Agent, as a HEAD request (no page is downloaded): the address the redirect ends on is the
 * page. An id the wiki does not know ends on its front page, and then the NPC's name is used. The answer is kept, at most
 * {@value #MAX_CACHED} ids, and handed to {@code onTitle} so that the paragraph and the picture are asked for at once.
 * Asking is capped as the paragraphs are: {@value #MAX_IN_FLIGHT} at a time, {@value #MAX_PER_MINUTE} calls a minute.
 *
 * <p>Choice: a failed call keeps the name, is not retried in the same run, and is logged as a warning once.
 */
final class WikiLookup
{
	private static final Logger log = LoggerFactory.getLogger(WikiLookup.class);

	private static final int MAX_CACHED = 500;
	private static final int MAX_IN_FLIGHT = 10;
	private static final int MAX_PER_MINUTE = 60;
	private static final long MINUTE_NANOS = 60_000_000_000L;

	private final Call.Factory calls;
	private final NpcChatterConfig config;
	/** Told the title to use once an id is answered: the NPC's own page, or its name. Called on the HTTP thread. */
	private final Consumer<String> onTitle;
	/** Guards everything below: the answers arrive on the HTTP client's thread and are read on the client thread. */
	private final Object lock = new Object();
	/** The title to use by id; at most {@link #MAX_CACHED}, the oldest out. */
	private final Map<Integer, String> titles = new LinkedHashMap<Integer, String>()
	{
		@Override
		protected boolean removeEldestEntry(Map.Entry<Integer, String> eldest)
		{
			return size() > MAX_CACHED;
		}
	};
	/** The ids waiting for their answer, with the name to fall back to. */
	private final Map<Integer, String> inFlight = new HashMap<>();
	private long windowStart = System.nanoTime();
	private int startedInWindow;
	private boolean warned;

	/**
	 * @param calls where calls are made: RuneLite's own HTTP client, or a stand-in in a test
	 * @param config the settings; with "Wiki info" off no call is made
	 * @param onTitle told the title to use once an id is answered
	 */
	WikiLookup(Call.Factory calls, NpcChatterConfig config, Consumer<String> onTitle)
	{
		this.calls = calls;
		this.config = config;
		this.onTitle = onTitle;
	}

	/** The wiki's lookup address of an NPC id, which "Open wiki" opens too. */
	static String lookupUrl(int npcId)
	{
		return "https://" + WikiSummaries.HOST + "/w/Special:Lookup?type=npc&id=" + npcId;
	}

	/**
	 * The page title an answered lookup ended on: the page's path after {@code /w/}, its underscores read as spaces
	 * ("Warrior_(Lost_City)" is "Warrior (Lost City)"); "" for the wiki's front page, a special page, or another host.
	 */
	static String titleOf(HttpUrl url)
	{
		if (url == null || !WikiSummaries.HOST.equals(url.host()))
		{
			return "";
		}
		final List<String> segments = url.pathSegments();
		if (segments.size() != 2 || !"w".equals(segments.get(0)) || segments.get(1).isEmpty()
			|| segments.get(1).startsWith("Special:"))
		{
			return "";
		}
		return segments.get(1).replace('_', ' ');
	}

	/** The title to use for this id: the NPC's own page, or its name when the wiki had none; null while not yet known. */
	String titleFor(int npcId)
	{
		synchronized (lock)
		{
			return titles.get(npcId);
		}
	}

	/**
	 * Asks the wiki which page this NPC id is, in the background. Nothing happens with "Wiki info" off, for an id of 0 or
	 * less, for an id already known or waiting, when 10 are waiting, or when 60 calls were started in the last minute.
	 */
	void fetch(int npcId, String name)
	{
		if (!config.wikiInfo() || npcId <= 0 || name == null || name.trim().isEmpty())
		{
			return;
		}
		synchronized (lock)
		{
			if (titles.containsKey(npcId) || inFlight.containsKey(npcId) || inFlight.size() >= MAX_IN_FLIGHT
				|| !startCall())
			{
				return;
			}
			inFlight.put(npcId, name);
		}
		ask(npcId);
	}

	/** Counts one call started in the minute, or says there is no room. The caller holds {@link #lock}. */
	private boolean startCall()
	{
		final long now = System.nanoTime();
		if (now - windowStart >= MINUTE_NANOS)
		{
			windowStart = now;
			startedInWindow = 0;
		}
		if (startedInWindow >= MAX_PER_MINUTE)
		{
			return false;
		}
		startedInWindow++;
		return true;
	}

	/** The HEAD request of the lookup, with this plugin's User-Agent and nothing about the player. */
	static Request requestFor(int npcId)
	{
		return new Request.Builder()
			.url(lookupUrl(npcId))
			.head()
			.header("User-Agent", WikiSummaries.USER_AGENT)
			.build();
	}

	private void ask(int npcId)
	{
		if (!config.wikiInfo())
		{
			synchronized (lock)
			{
				inFlight.remove(npcId);
			}
			return;
		}
		try
		{
			calls.newCall(requestFor(npcId)).enqueue(new Callback()
			{
				@Override
				public void onFailure(Call call, IOException e)
				{
					finish(npcId, "", e.toString());
				}

				@Override
				public void onResponse(Call call, Response response)
				{
					// Choice: only a body that is there is closed; a HEAD answer's is empty, and closing an answer with none throws.
					final ResponseBody body = response.body();
					try
					{
						final String title = response.isSuccessful() ? titleOf(response.request().url()) : "";
						finish(npcId, title, response.isSuccessful() ? null : "HTTP " + response.code());
					}
					finally
					{
						if (body != null)
						{
							body.close();
						}
					}
				}
			});
		}
		catch (RuntimeException e)
		{
			finish(npcId, "", e.toString());
		}
	}

	/** Keeps the title (the name when {@code title} is empty) and hands it on; {@code why} is a failure to log, or null. */
	private void finish(int npcId, String title, String why)
	{
		final String use;
		synchronized (lock)
		{
			final String name = inFlight.remove(npcId);
			use = title.isEmpty() ? (name == null ? "" : name) : title;
			titles.put(npcId, use);
			if (why != null && !warned)
			{
				warned = true;
				log.warn("the wiki's NPC lookup failed: {}", why);
			}
			else if (why != null)
			{
				log.debug("the wiki's NPC lookup failed: {}", why);
			}
		}
		if (!use.isEmpty())
		{
			onTitle.accept(use);
		}
	}
}
