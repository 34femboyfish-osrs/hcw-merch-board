package com.hcwmerchboard;

import lombok.AllArgsConstructor;

@AllArgsConstructor
public enum SellMode
{
	/** List at the price buyers usually pay, and wait. */
	LIST("List and wait"),
	/** Sell into existing bids right away. */
	INSTANT("Sell instantly");

	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
