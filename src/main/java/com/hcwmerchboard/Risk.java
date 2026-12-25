package com.hcwmerchboard;

import lombok.AllArgsConstructor;

@AllArgsConstructor
public enum Risk
{
	SAFE("Safe", 18, .15, -.03, .05),
	NORMAL("Normal", 12, .25, -.05, .10),
	BOLD("Bold", 8, .40, -.15, .25);

	private final String label;
	/** Hours of the last 24 in which the item was both bought and sold. */
	final int minHours;
	final double maxSpread;
	/** Allowed price move of the last 3 hours against the day average. */
	final double minMove;
	final double maxMove;

	@Override
	public String toString()
	{
		return label;
	}
}
