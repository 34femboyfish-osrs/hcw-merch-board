package com.hcwmerchboard;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Downloads Hardcore World prices. Blocking: call it from a background thread only. */
class PriceClient
{
	private static final HttpUrl API = HttpUrl.get("https://prices.runescape.wiki/api/v2/osrs-hc");
	private static final int HOURS = 24;
	private static final int DAYS = 7;

	private static class Wrapped<T>
	{
		Map<Integer, T> data;
	}

	private static final Type MAPPING = new TypeToken<List<PriceData.Item>>(){}.getType();
	private static final Type PERIOD = new TypeToken<Wrapped<PriceData.Period>>(){}.getType();
	private static final Type LATEST = new TypeToken<Wrapped<PriceData.Last>>(){}.getType();

	private final OkHttpClient http;
	private final Gson gson;
	private Map<Integer, PriceData.Item> items;
	/** Finished hours and days never change, so each is fetched once. */
	private final TreeMap<Long, Map<Integer, PriceData.Period>> hours = new TreeMap<>(Collections.reverseOrder());
	private final TreeMap<Long, Map<Integer, PriceData.Period>> days = new TreeMap<>(Collections.reverseOrder());

	PriceClient(OkHttpClient http, Gson gson)
	{
		this.http = http;
		this.gson = gson;
	}

	PriceData load() throws IOException
	{
		if (items == null)
		{
			List<PriceData.Item> list = get("mapping", null, MAPPING);
			Map<Integer, PriceData.Item> m = new HashMap<>();
			list.forEach(i -> m.put(i.id, i));
			items = m;
		}
		long now = System.currentTimeMillis() / 1000;
		// One extra, because the newest period may not be published yet
		fill(hours, "1h", now, 3600, HOURS + 1);
		fill(days, "24h", now, 86400, DAYS + 1);
		if (hours.size() < 20 || days.isEmpty())
		{
			throw new IOException("not enough price history");
		}
		Wrapped<PriceData.Last> latest = get("latest", null, LATEST);
		if (latest == null || latest.data == null)
		{
			throw new IOException("no latest prices");
		}
		PriceData d = new PriceData();
		d.items = items;
		d.hours = newest(hours, HOURS);
		d.days = newest(days, DAYS);
		d.latest = latest.data;
		d.at = now;
		return d;
	}

	private static <T> List<T> newest(TreeMap<Long, T> m, int n)
	{
		List<T> l = new ArrayList<>(m.values());
		return new ArrayList<>(l.subList(0, Math.min(n, l.size())));
	}

	private void fill(TreeMap<Long, Map<Integer, PriceData.Period>> into, String path, long now, long step, int n) throws IOException
	{
		long top = now / step * step;
		into.keySet().removeIf(t -> t < top - step * n);
		for (int i = 1; i <= n; i++)
		{
			long t = top - step * i;
			if (into.containsKey(t))
			{
				continue;
			}
			Wrapped<PriceData.Period> w = get(path, t, PERIOD);
			if (w != null && w.data != null && !w.data.isEmpty())
			{
				into.put(t, w.data);
			}
		}
	}

	private <T> T get(String path, Long timestamp, Type type) throws IOException
	{
		HttpUrl.Builder url = API.newBuilder().addPathSegment(path);
		if (timestamp != null)
		{
			url.addQueryParameter("timestamp", Long.toString(timestamp));
		}
		Request request = new Request.Builder()
			.url(url.build())
			.header("User-Agent", "hcw-merch-board RuneLite plugin")
			.build();
		try (Response response = http.newCall(request).execute())
		{
			ResponseBody body = response.body();
			if (!response.isSuccessful() || body == null)
			{
				throw new IOException("price server returned code " + response.code());
			}
			return gson.fromJson(body.charStream(), type);
		}
		catch (JsonParseException e)
		{
			throw new IOException("unreadable answer from the price server", e);
		}
	}
}
