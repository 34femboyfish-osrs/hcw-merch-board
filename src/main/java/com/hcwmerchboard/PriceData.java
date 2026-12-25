package com.hcwmerchboard;

import java.util.List;
import java.util.Map;

/** Everything downloaded from the Hardcore World price API. Lists are newest first. */
class PriceData
{
	static class Item
	{
		int id;
		String name;
		int limit;
	}

	static class Period
	{
		Double avgHighPrice;
		Double avgLowPrice;
		long highPriceVolume;
		long lowPriceVolume;
	}

	static class Last
	{
		Long high;
		Long highTime;
		Long low;
		Long lowTime;
	}

	Map<Integer, Item> items;
	List<Map<Integer, Period>> hours;
	List<Map<Integer, Period>> days;
	Map<Integer, Last> latest;
	/** Epoch seconds. */
	long at;
}
