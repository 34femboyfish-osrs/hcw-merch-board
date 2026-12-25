package com.hcwmerchboard;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** All the arithmetic. No RuneLite classes, so it can be tested on its own. */
class Calculator
{
	static class Flip
	{
		int id;
		String name;
		int limit;
		long buy;
		long sell;
		long qty;
		long profit;
		double score;
		/** Most recent instant-sell was far below our bid. */
		boolean falling;

		long margin()
		{
			return sell - buy;
		}
	}

	static class Make
	{
		Recipe recipe;
		double cost;
		double sell;
		double profit;
		long batch;
		double perHour;
		double batchProfit;
		double score;
		int levelsShort;
		/** The very latest trades would give a loss. */
		boolean lossNow;
	}

	/** Volume-weighted prices of one item. */
	private static class Agg
	{
		double hi3, lo3, hi24, lo24;
		long hv3, lv3, hv24, lv24;
		int bothHours;
	}

	private static class Price
	{
		double hi, lo;
		/** Cautious price for a sell offer that waits for a buyer. */
		double offer;
		double hiVol, loVol;
	}

	private static final double MARKET_SHARE = .1;

	private final PriceData data;
	private final Map<Integer, Agg> aggs = new HashMap<>();

	Calculator(PriceData data)
	{
		this.data = data;
		for (int i = 0; i < data.hours.size(); i++)
		{
			for (Map.Entry<Integer, PriceData.Period> e : data.hours.get(i).entrySet())
			{
				PriceData.Period p = e.getValue();
				Agg a = aggs.computeIfAbsent(e.getKey(), k -> new Agg());
				if (p.highPriceVolume > 0 && p.avgHighPrice != null)
				{
					a.hi24 += p.avgHighPrice * p.highPriceVolume;
					a.hv24 += p.highPriceVolume;
					if (i < 3)
					{
						a.hi3 += p.avgHighPrice * p.highPriceVolume;
						a.hv3 += p.highPriceVolume;
					}
				}
				if (p.lowPriceVolume > 0 && p.avgLowPrice != null)
				{
					a.lo24 += p.avgLowPrice * p.lowPriceVolume;
					a.lv24 += p.lowPriceVolume;
					if (i < 3)
					{
						a.lo3 += p.avgLowPrice * p.lowPriceVolume;
						a.lv3 += p.lowPriceVolume;
					}
				}
				if (p.highPriceVolume > 0 && p.lowPriceVolume > 0)
				{
					a.bothHours++;
				}
			}
		}
		for (Agg a : aggs.values())
		{
			a.hi24 = a.hv24 > 0 ? a.hi24 / a.hv24 : 0;
			a.lo24 = a.lv24 > 0 ? a.lo24 / a.lv24 : 0;
			a.hi3 = a.hv3 > 0 ? a.hi3 / a.hv3 : 0;
			a.lo3 = a.lv3 > 0 ? a.lo3 / a.lv3 : 0;
		}
	}

	List<Flip> flips(PlayerState player, Risk risk, long minProfit)
	{
		List<Flip> out = new ArrayList<>();
		if (player.freeSlots <= 0)
		{
			return out;
		}
		double budget = (double) player.cash / player.freeSlots;
		for (Map.Entry<Integer, Agg> e : aggs.entrySet())
		{
			Agg a = e.getValue();
			PriceData.Item item = data.items.get(e.getKey());
			if (item == null || player.offered.contains(item.id) || a.hi3 <= 0 || a.lo3 <= 0 || a.hi24 <= 0 || a.lo24 <= 0)
			{
				continue;
			}
			double high = Math.min(a.hi3, a.hi24);
			double low = Math.max(a.lo3, a.lo24);
			double spread = high - low;
			double move = (a.hi3 + a.lo3) / (a.hi24 + a.lo24) - 1;
			long volume = Math.min(a.hv24, a.lv24);
			Flip f = new Flip();
			f.id = item.id;
			f.name = item.name;
			f.limit = item.limit;
			f.buy = Math.round(low + .1 * spread);
			f.sell = Math.round(high - .1 * spread);
			if (f.buy <= 0 || f.margin() < 2 || volume < 5 || a.bothHours < risk.minHours || spread / low >= risk.maxSpread
				|| move <= risk.minMove || move >= risk.maxMove)
			{
				continue;
			}
			// A tenth of what trades in four hours
			double q = Math.min(budget / f.buy, MARKET_SHARE * volume / 6);
			f.qty = (long) Math.floor(item.limit > 0 ? Math.min(item.limit, q) : q);
			f.profit = f.qty * f.margin();
			f.score = f.profit * a.bothHours / 24.0;
			if (f.qty <= 0 || f.profit < minProfit)
			{
				continue;
			}
			PriceData.Last l = data.latest.get(item.id);
			f.falling = l != null && l.low != null && l.lowTime != null && data.at - l.lowTime < 3600 && l.low < f.buy * .95;
			out.add(f);
		}
		out.sort(Comparator.comparingDouble((Flip f) -> f.score).reversed());
		return out;
	}

	List<Make> production(Collection<Recipe> recipes, PlayerState player, int maxLevelsShort, SellMode mode, long minProfit)
	{
		Map<Integer, Make> best = new HashMap<>();
		Map<Integer, Price> cache = new HashMap<>();
		for (Recipe r : recipes)
		{
			int gap = levelsShort(r, player.levels);
			if (gap > maxLevelsShort)
			{
				continue;
			}
			Make m = make(r, player.cash, cache, mode == SellMode.LIST);
			if (m == null || m.batchProfit < minProfit)
			{
				continue;
			}
			m.levelsShort = gap;
			Make old = best.get(r.id);
			if (old == null || m.score > old.score)
			{
				best.put(r.id, m);
			}
		}
		List<Make> out = new ArrayList<>(best.values());
		out.sort(Comparator.comparingDouble((Make m) -> m.score).reversed());
		return out;
	}

	static int levelsShort(Recipe r, Map<String, Integer> levels)
	{
		int gap = 0;
		if (!levels.isEmpty())
		{
			for (Map.Entry<String, Integer> s : r.skills.entrySet())
			{
				gap += Math.max(0, s.getValue() - levels.getOrDefault(s.getKey(), 1));
			}
		}
		return gap;
	}

	private Make make(Recipe r, long cash, Map<Integer, Price> cache, boolean patient)
	{
		Price out = cache.computeIfAbsent(r.id, this::price);
		double sellPrice = patient ? out.offer : out.lo;
		if (sellPrice <= 0)
		{
			return null;
		}
		Make m = new Make();
		m.recipe = r;
		m.sell = sellPrice * r.qty;
		double limit = MARKET_SHARE * (patient ? out.hiVol : out.loVol) / r.qty;
		Double lastProfit = last(r.id, patient);
		lastProfit = lastProfit == null ? null : lastProfit * r.qty;
		for (Recipe.Input in : r.inputs)
		{
			if (in.id == 0)
			{
				m.cost += in.qty;
				lastProfit = lastProfit == null ? null : lastProfit - in.qty;
				continue;
			}
			Price p = cache.computeIfAbsent(in.id, this::price);
			if (p.hi <= 0)
			{
				return null;
			}
			m.cost += p.hi * in.qty;
			PriceData.Item item = data.items.get(in.id);
			double available = MARKET_SHARE * p.hiVol;
			if (item != null && item.limit > 0)
			{
				available = Math.min(available, item.limit);
			}
			limit = Math.min(limit, available / in.qty);
			Double l = last(in.id, true);
			lastProfit = lastProfit == null || l == null ? null : lastProfit - l * in.qty;
		}
		m.profit = m.sell - m.cost;
		m.batch = (long) Math.floor(Math.min(limit, cash / m.cost));
		if (m.profit <= 0 || m.batch <= 0)
		{
			return null;
		}
		m.perHour = m.profit * r.perHour;
		m.batchProfit = m.batch * m.profit;
		// What one hour of work earns, unless market or cash runs out sooner
		m.score = m.profit * Math.min(r.perHour, m.batch);
		m.lossNow = lastProfit != null && lastProfit <= 0;
		return m;
	}

	private Double last(int id, boolean high)
	{
		PriceData.Last l = data.latest.get(id);
		Long v = l == null ? null : high ? l.high : l.low;
		return v == null ? null : v.doubleValue();
	}

	/** Worst of the 7-day median and the last 24 hours, so profits are not overstated. */
	private Price price(int id)
	{
		Price p = new Price();
		List<Double> hs = new ArrayList<>();
		List<Double> ls = new ArrayList<>();
		for (Map<Integer, PriceData.Period> day : data.days)
		{
			PriceData.Period d = day.get(id);
			if (d == null)
			{
				continue;
			}
			p.hiVol += d.highPriceVolume;
			p.loVol += d.lowPriceVolume;
			if (d.highPriceVolume > 0 && d.avgHighPrice != null)
			{
				hs.add(d.avgHighPrice);
			}
			if (d.lowPriceVolume > 0 && d.avgLowPrice != null)
			{
				ls.add(d.avgLowPrice);
			}
		}
		int n = Math.max(1, data.days.size());
		p.hiVol /= n;
		p.loVol /= n;
		Agg a = aggs.get(id);
		double highMedian = median(hs);
		double highDay = a == null ? 0 : a.hi24;
		p.hi = Math.max(highMedian, highDay);
		p.offer = lowest(highMedian, highDay);
		double lowMedian = median(ls);
		double lowDay = a == null ? 0 : a.lo24;
		p.lo = lowest(lowMedian, lowDay);
		return p;
	}

	private static double lowest(double a, double b)
	{
		return a > 0 && b > 0 ? Math.min(a, b) : Math.max(a, b);
	}

	private static double median(List<Double> v)
	{
		if (v.isEmpty())
		{
			return 0;
		}
		Collections.sort(v);
		return (v.get((v.size() - 1) / 2) + v.get(v.size() / 2)) / 2;
	}
}
