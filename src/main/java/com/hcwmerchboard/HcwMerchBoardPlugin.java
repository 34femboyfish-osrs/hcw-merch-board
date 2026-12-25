package com.hcwmerchboard;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.ItemContainer;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GrandExchangeOfferChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;
import okhttp3.OkHttpClient;

@Slf4j
@PluginDescriptor(
	name = "HCW Merch Board",
	description = "Flips and production methods with Hardcore World prices",
	tags = {"hardcore", "hcw", "flip", "merch", "production", "grand exchange"}
)
public class HcwMerchBoardPlugin extends Plugin
{
	private static final int REFRESH_SECONDS = 120;
	private static final int PLATINUM_VALUE = 1000;
	private static final String BANK_KEY = "bankCash";

	@Inject
	private Client client;
	@Inject
	private ClientThread clientThread;
	@Inject
	private ClientToolbar clientToolbar;
	@Inject
	private ConfigManager configManager;
	@Inject
	private HcwMerchBoardConfig config;
	@Inject
	private ItemManager itemManager;
	@Inject
	private OkHttpClient okHttpClient;
	@Inject
	private Gson gson;

	private ScheduledExecutorService executor;
	private ScheduledFuture<?> refreshTask;
	private PriceClient prices;
	private List<Recipe> recipes;
	private HcwMerchBoardPanel panel;
	private NavigationButton button;

	/** Written on the background thread only. */
	private volatile Calculator calculator;
	private volatile long loadedAt;
	private volatile String error;
	private volatile boolean panelOpen;

	/** Touched on the client thread only. */
	private boolean stateDirty;

	@Override
	protected void startUp() throws IOException
	{
		try (InputStream in = HcwMerchBoardPlugin.class.getResourceAsStream("recipes.json");
			Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8))
		{
			recipes = gson.fromJson(reader, new TypeToken<List<Recipe>>(){}.getType());
		}
		prices = new PriceClient(okHttpClient, gson);
		executor = Executors.newSingleThreadScheduledExecutor(r ->
		{
			Thread t = new Thread(r, "hcw-merch-board");
			t.setDaemon(true);
			return t;
		});
		panel = new HcwMerchBoardPanel(itemManager, this::panelOpened, () -> panelOpen = false, () -> refresh(true));
		BufferedImage icon = ImageUtil.loadImageResource(HcwMerchBoardPlugin.class, "icon.png");
		button = NavigationButton.builder().tooltip("HCW Merch Board").icon(icon).priority(6).panel(panel).build();
		clientToolbar.addNavigation(button);
		refreshTask = executor.scheduleWithFixedDelay(() -> load(false), REFRESH_SECONDS, REFRESH_SECONDS, TimeUnit.SECONDS);
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(button);
		refreshTask.cancel(true);
		executor.shutdownNow();
		panelOpen = false;
		calculator = null;
		loadedAt = 0;
		error = null;
	}

	private void panelOpened()
	{
		panelOpen = true;
		refresh(false);
	}

	private void refresh(boolean force)
	{
		if (!executor.isShutdown())
		{
			executor.execute(() -> load(force));
		}
	}

	/** Background thread. Only downloads while the panel is open. */
	private void load(boolean force)
	{
		if (!panelOpen)
		{
			return;
		}
		long age = System.currentTimeMillis() - loadedAt;
		if (age >= (force ? 15_000 : (REFRESH_SECONDS - 5) * 1000L))
		{
			try
			{
				calculator = new Calculator(prices.load());
				loadedAt = System.currentTimeMillis();
				error = null;
			}
			catch (IOException e)
			{
				log.debug("Could not load Hardcore World prices", e);
				error = e.getMessage();
			}
			catch (RuntimeException e)
			{
				// Keep the schedule alive
				log.warn("Unexpected price data", e);
				error = "unexpected price data";
			}
		}
		redraw();
	}

	/** Reads the player on the client thread, calculates in the background, draws on the Swing thread. */
	private void redraw()
	{
		clientThread.invoke(() ->
		{
			PlayerState state = readPlayer();
			if (!executor.isShutdown())
			{
				executor.execute(() -> calculate(state));
			}
		});
	}

	private void calculate(PlayerState state)
	{
		Calculator c = calculator;
		List<Calculator.Flip> flips = c == null ? null : c.flips(state, config.risk(), config.minProfit());
		List<Calculator.Make> makes = c == null ? null : c.production(recipes, state, config.levelsShort(), config.sellMode(), config.minProfit());
		long at = loadedAt;
		String err = error;
		SwingUtilities.invokeLater(() -> panel.show(state, flips, makes, at, err));
	}

	private PlayerState readPlayer()
	{
		PlayerState s = new PlayerState();
		s.loggedIn = client.getGameState() == GameState.LOGGED_IN;
		if (s.loggedIn)
		{
			s.hardcoreWorld = client.getWorldType().contains(WorldType.HARDCORE_MAIN);
			Map<String, Integer> levels = new HashMap<>();
			for (Skill skill : Skill.values())
			{
				levels.put(skill.getName(), client.getRealSkillLevel(skill));
			}
			s.levels = levels;
			int slots = client.getWorldType().contains(WorldType.MEMBERS) ? 8 : 3;
			GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
			if (offers != null)
			{
				for (GrandExchangeOffer o : offers)
				{
					if (o != null && o.getState() != GrandExchangeOfferState.EMPTY)
					{
						slots--;
						s.offered.add(o.getItemId());
					}
				}
			}
			s.freeSlots = Math.max(0, slots);
		}
		Long bank = configManager.getRSProfileConfiguration(HcwMerchBoardConfig.GROUP, BANK_KEY, Long.class);
		s.bankSeen = bank != null;
		s.cash = config.cash() > 0 ? config.cash()
			: (bank == null ? 0 : bank) + coins(client.getItemContainer(InventoryID.INV));
		return s;
	}

	private static long coins(ItemContainer c)
	{
		return c == null ? 0 : c.count(ItemID.COINS) + (long) PLATINUM_VALUE * c.count(ItemID.PLATINUM);
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		int id = event.getContainerId();
		if (id == InventoryID.BANK)
		{
			configManager.setRSProfileConfiguration(HcwMerchBoardConfig.GROUP, BANK_KEY, coins(event.getItemContainer()));
			stateDirty = true;
		}
		else if (id == InventoryID.INV)
		{
			stateDirty = true;
		}
	}

	@Subscribe
	public void onGrandExchangeOfferChanged(GrandExchangeOfferChanged event)
	{
		stateDirty = true;
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		stateDirty = true;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		stateDirty = true;
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		stateDirty = true;
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (HcwMerchBoardConfig.GROUP.equals(event.getGroup()) && !BANK_KEY.equals(event.getKey()) && panelOpen)
		{
			redraw();
		}
	}

	/** Cheap check of every tick; recalculates at most once per 5 seconds, and only while the panel is open. */
	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (stateDirty && panelOpen && client.getTickCount() % 8 == 0)
		{
			stateDirty = false;
			redraw();
		}
	}

	@Provides
	HcwMerchBoardConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(HcwMerchBoardConfig.class);
	}
}
