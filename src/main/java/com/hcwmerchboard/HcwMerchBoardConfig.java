package com.hcwmerchboard;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

@ConfigGroup(HcwMerchBoardConfig.GROUP)
public interface HcwMerchBoardConfig extends Config
{
	String GROUP = "hcw-merch-board";

	@Range(max = Integer.MAX_VALUE)
	@ConfigItem(position = 1, keyName = "cash", name = "Cash (0 = automatic)",
		description = "At 0 the plugin counts the coins and platinum tokens in your inventory and bank")
	default int cash()
	{
		return 0;
	}

	@ConfigItem(position = 2, keyName = "risk", name = "Flip risk",
		description = "Safe only shows items that trade almost every hour")
	default Risk risk()
	{
		return Risk.NORMAL;
	}

	@Range(max = Integer.MAX_VALUE)
	@ConfigItem(position = 3, keyName = "minProfit", name = "Minimum profit",
		description = "Hide flips and production that earn less than this")
	default int minProfit()
	{
		return 2000;
	}

	@Range(max = 98)
	@ConfigItem(position = 4, keyName = "levelsShort", name = "Missing levels (production)",
		description = "Also show methods for which you still miss this many levels")
	default int levelsShort()
	{
		return 0;
	}

	@ConfigItem(position = 5, keyName = "sellMode", name = "Selling (production)",
		description = "List and wait uses the price buyers usually pay. Sell instantly uses the lower price you get right away")
	default SellMode sellMode()
	{
		return SellMode.LIST;
	}
}
