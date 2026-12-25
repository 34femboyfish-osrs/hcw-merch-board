# HCW Merch Board

Flips and production methods for Old School RuneScape **Hardcore Worlds**, sized to your own cash, free Grand Exchange
slots and levels.

## Features

- **Flips**: what to buy, how many, at which price, and what to sell it for. Items you already have an offer for are
  left out.
- **Production**: what you can make at a profit with your levels, how many the market can take, and the estimated profit
  per hour.

Open your bank once so the plugin knows your cash, or enter an amount in the settings.

## Settings

| Setting | Default | What it does |
|---|---|---|
| Cash | 0 | 0 = coins and platinum tokens in your bank and inventory |
| Flip risk | Normal | How often an item has to trade before it is shown |
| Minimum profit | 2,000 | Hides everything that earns less |
| Missing levels | 0 | Also shows production methods for which you still miss some levels |
| Selling | List and wait | Whether production assumes you wait for a buyer or sell instantly |

## How it calculates

- Flips use the average prices of the last 3 and 24 hours, and at most 10% of what trades in 4 hours.
- Production uses the worse of the 7-day median and the last 24 hours, and at most 10% of the daily volume.
- Rates per hour are estimates. Quest requirements are not checked, and no Grand Exchange tax is subtracted.

The numbers are estimates, not promises: Hardcore Worlds are a small market and prices move quickly.

## Privacy

The plugin only downloads public prices from the OSRS Wiki real-time prices API (`prices.runescape.wiki`), and only while
its panel is open. Your name, levels, cash and offers stay on your computer. It never clicks or types for you.

## Credits

Prices and recipe data come from the [Old School RuneScape Wiki](https://oldschool.runescape.wiki). `recipes.json` is
adapted from the wiki and is available under [CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/). The
code is available under the BSD 2-Clause license, see `LICENSE`.
