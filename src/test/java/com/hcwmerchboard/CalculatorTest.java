package com.hcwmerchboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class CalculatorTest
{
	private static PriceData.Period period(double hi, double lo, long vol)
	{
		PriceData.Period p = new PriceData.Period();
		p.avgHighPrice = hi;
		p.avgLowPrice = lo;
		p.highPriceVolume = vol;
		p.lowPriceVolume = vol;
		return p;
	}

	/** Item 1 trades at 1000-1100, item 2 at 100-110. */
	private static PriceData data()
	{
		PriceData d = new PriceData();
		d.items = new HashMap<>();
		for (int id = 1; id <= 2; id++)
		{
			PriceData.Item i = new PriceData.Item();
			i.id = id;
			i.name = "Item " + id;
			i.limit = 1000;
			d.items.put(id, i);
		}
		d.hours = new ArrayList<>();
		d.days = new ArrayList<>();
		for (int i = 0; i < 24; i++)
		{
			d.hours.add(both(100));
		}
		for (int i = 0; i < 7; i++)
		{
			d.days.add(both(2400));
		}
		d.latest = new HashMap<>();
		return d;
	}

	private static Map<Integer, PriceData.Period> both(long vol)
	{
		Map<Integer, PriceData.Period> m = new HashMap<>();
		m.put(1, period(1100, 1000, vol));
		m.put(2, period(110, 100, vol));
		return m;
	}

	private static PlayerState player(long cash, int slots)
	{
		PlayerState p = new PlayerState();
		p.cash = cash;
		p.freeSlots = slots;
		return p;
	}

	private static Recipe recipe()
	{
		Recipe r = new Recipe();
		r.id = 1;
		r.name = "Item 1";
		r.qty = 1;
		r.perHour = 1000;
		r.skills = Collections.singletonMap("Crafting", 10);
		Recipe.Input in = new Recipe.Input();
		in.id = 2;
		in.name = "Item 2";
		in.qty = 2;
		r.inputs = Collections.singletonList(in);
		return r;
	}

	@Test
	public void flipIsCappedByMarketAndCash()
	{
		Calculator c = new Calculator(data());
		Calculator.Flip f = c.flips(player(10_000_000, 2), Risk.SAFE, 0).get(0);
		assertEquals(1, f.id);
		assertEquals(1010, f.buy);
		assertEquals(1090, f.sell);
		assertEquals(40, f.qty);
		assertEquals(3200, f.profit);
		assertEquals(4, c.flips(player(8_100, 2), Risk.SAFE, 0).stream().filter(x -> x.id == 1).findFirst().get().qty);
	}

	@Test
	public void noFlipsForOfferedItemsOrFullSlots()
	{
		Calculator c = new Calculator(data());
		PlayerState p = player(1_000_000, 2);
		p.offered.add(1);
		assertTrue(c.flips(p, Risk.SAFE, 0).stream().noneMatch(f -> f.id == 1));
		assertTrue(c.flips(player(1_000_000, 0), Risk.SAFE, 0).isEmpty());
	}

	@Test
	public void productionUsesWorstPricesAndLevels()
	{
		Calculator c = new Calculator(data());
		PlayerState p = player(1_000_000, 8);
		p.levels = Collections.singletonMap("Crafting", 9);
		List<Recipe> r = Collections.singletonList(recipe());
		assertTrue(c.production(r, p, 0, SellMode.INSTANT, 0).isEmpty());
		Calculator.Make m = c.production(r, p, 1, SellMode.INSTANT, 0).get(0);
		assertEquals(1, m.levelsShort);
		assertEquals(220, m.cost, .001);
		assertEquals(780, m.profit, .001);
		assertEquals(120, m.batch);
		assertEquals(880, c.production(r, p, 1, SellMode.LIST, 0).get(0).profit, .001);
		assertTrue(c.production(r, p, 1, SellMode.INSTANT, 1_000_000).isEmpty());
	}
}
