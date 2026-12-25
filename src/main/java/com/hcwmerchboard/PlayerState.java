package com.hcwmerchboard;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Snapshot of what matters about the player. Never leaves the computer. */
class PlayerState
{
	long cash;
	boolean bankSeen;
	int freeSlots = 8;
	Set<Integer> offered = new HashSet<>();
	/** Empty while logged out: then levels are not checked. */
	Map<String, Integer> levels = Collections.emptyMap();
	boolean loggedIn;
	boolean hardcoreWorld;

	PlayerState copy()
	{
		PlayerState s = new PlayerState();
		s.cash = cash;
		s.bankSeen = bankSeen;
		s.freeSlots = freeSlots;
		s.offered = new HashSet<>(offered);
		s.levels = new HashMap<>(levels);
		s.loggedIn = loggedIn;
		s.hardcoreWorld = hardcoreWorld;
		return s;
	}
}
