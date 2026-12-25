package com.hcwmerchboard;

import java.util.List;
import java.util.Map;

/** One way to turn items into another item. Loaded from recipes.json. */
class Recipe
{
	static class Input
	{
		/** 0 means coins. */
		int id;
		String name;
		double qty;
	}

	int id;
	String name;
	String note;
	double qty;
	List<Input> inputs;
	Map<String, Integer> skills;
	String facility;
	/** Estimated actions per hour, banking included. */
	double perHour;
}
