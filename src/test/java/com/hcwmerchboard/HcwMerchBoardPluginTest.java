package com.hcwmerchboard;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class HcwMerchBoardPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(HcwMerchBoardPlugin.class);
		RuneLite.main(args);
	}
}
