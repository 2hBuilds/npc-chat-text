package com.npcchatter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T35, added 2026-11-30 at the user's request ("Yes, add it"): {@link WikiLookup} finds an NPC's own wiki page from its
 * id, so a name the wiki only lists ("Guard") still gets that NPC's paragraph and picture.
 */
public class WikiLookupTest
{
	/** "Wiki info" on or off, as a test sets it. */
	private boolean wikiOn = true;
	private final NpcChatterConfig config = new NpcChatterConfig()
	{
		@Override
		public boolean wikiInfo()
		{
			return wikiOn;
		}
	};
	private Call.Factory calls;
	private Call call;
	private final List<String> told = new ArrayList<>();
	private WikiLookup lookup;

	@Before
	public void setUp()
	{
		calls = mock(Call.Factory.class);
		call = mock(Call.class);
		when(calls.newCall(any(Request.class))).thenReturn(call);
		lookup = new WikiLookup(calls, config, told::add);
	}

	/** The callback of the one call made so far. */
	private Callback callback()
	{
		final ArgumentCaptor<Callback> captor = ArgumentCaptor.forClass(Callback.class);
		verify(call).enqueue(captor.capture());
		return captor.getValue();
	}

	/** A 200 answer whose redirects ended on {@code finalUrl}. */
	private static Response endedOn(String finalUrl)
	{
		return new Response.Builder()
			.request(new Request.Builder().url(finalUrl).head().build())
			.protocol(Protocol.HTTP_1_1)
			.code(200)
			.message("OK")
			.build();
	}

	@Test
	public void t35TheTitleIsReadFromThePageTheLookupEndsOn()
	{
		assertEquals("Warrior (Lost City)",
			WikiLookup.titleOf(HttpUrl.get("https://oldschool.runescape.wiki/w/Warrior_(Lost_City)")));
		assertEquals("Ali M'orrisane", WikiLookup.titleOf(HttpUrl.get("https://oldschool.runescape.wiki/w/Ali_M%27orrisane")));
		assertEquals("the front page", "", WikiLookup.titleOf(HttpUrl.get("https://oldschool.runescape.wiki/")));
		assertEquals("a special page", "",
			WikiLookup.titleOf(HttpUrl.get("https://oldschool.runescape.wiki/w/Special:Lookup?type=npc&id=1")));
		assertEquals("another host", "", WikiLookup.titleOf(HttpUrl.get("https://example.com/w/Hans")));
	}

	@Test
	public void t35TheRequestIsAHeadOfTheLookupWithThePluginsUserAgent()
	{
		final Request request = WikiLookup.requestFor(1158);
		assertEquals("HEAD", request.method());
		assertEquals("https://oldschool.runescape.wiki/w/Special:Lookup?type=npc&id=1158", request.url().toString());
		assertEquals(WikiSummaries.USER_AGENT, request.header("User-Agent"));
	}

	@Test
	public void t35AnAnsweredIdKeepsItsOwnPageAndHandsItOn() throws IOException
	{
		lookup.fetch(1158, "Guard");
		assertNull("not known while waiting", lookup.titleFor(1158));
		callback().onResponse(call, endedOn("https://oldschool.runescape.wiki/w/Warrior_(Lost_City)"));
		assertEquals("Warrior (Lost City)", lookup.titleFor(1158));
		assertEquals(List.of("Warrior (Lost City)"), told);
		lookup.fetch(1158, "Guard");
		verify(calls, times(1)).newCall(any(Request.class));
	}

	@Test
	public void t35TheFrontPageOrAFailureKeepsTheName() throws IOException
	{
		lookup.fetch(3010, "Guard");
		callback().onResponse(call, endedOn("https://oldschool.runescape.wiki/"));
		assertEquals("Guard", lookup.titleFor(3010));

		final Call second = mock(Call.class);
		when(calls.newCall(any(Request.class))).thenReturn(second);
		lookup.fetch(42, "Man");
		final ArgumentCaptor<Callback> captor = ArgumentCaptor.forClass(Callback.class);
		verify(second).enqueue(captor.capture());
		captor.getValue().onFailure(second, new IOException("offline"));
		assertEquals("Man", lookup.titleFor(42));
		assertEquals(List.of("Guard", "Man"), told);
	}

	@Test
	public void t35NothingIsAskedWithWikiInfoOffOrWithoutAnId()
	{
		wikiOn = false;
		lookup.fetch(1158, "Guard");
		wikiOn = true;
		lookup.fetch(0, "Guard");
		lookup.fetch(-1, "Guard");
		verify(calls, never()).newCall(any(Request.class));
	}
}
