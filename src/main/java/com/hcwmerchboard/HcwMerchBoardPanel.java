package com.hcwmerchboard;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.materialtabs.MaterialTab;
import net.runelite.client.ui.components.materialtabs.MaterialTabGroup;
import net.runelite.client.util.LinkBrowser;

class HcwMerchBoardPanel extends PluginPanel
{
	private static final Locale LOCALE = Locale.ENGLISH;
	/** Not the RuneScape font: its 2 and 5 are hard to tell apart. */
	private static final Font TEXT = new Font(Font.SANS_SERIF, Font.PLAIN, 12);
	private static final Font BOLD = new Font(Font.SANS_SERIF, Font.BOLD, 13);
	private static final int MAX_CARDS = 25;
	private static final Color PROFIT = ColorScheme.PROGRESS_COMPLETE_COLOR;
	private static final Color WARNING = ColorScheme.PROGRESS_INPROGRESS_COLOR;
	private static final Color PRICE = ColorScheme.GRAND_EXCHANGE_PRICE;

	private final ItemManager itemManager;
	private final Runnable opened;
	private final Runnable closed;
	private final JLabel status = new JLabel("Loading prices...");
	private final JLabel summary = new JLabel();
	private final JPanel flipList = column();
	private final JPanel makeList = column();

	HcwMerchBoardPanel(ItemManager itemManager, Runnable opened, Runnable closed, Runnable refresh)
	{
		this.itemManager = itemManager;
		this.opened = opened;
		this.closed = closed;
		setLayout(new BorderLayout(0, 8));
		setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

		JLabel title = new JLabel("HCW Merch Board");
		title.setFont(BOLD);
		title.setForeground(Color.WHITE);
		status.setFont(TEXT);
		summary.setFont(TEXT);
		JButton button = new JButton("Refresh");
		button.setFocusable(false);
		button.addActionListener(e ->
		{
			status.setText("Loading prices...");
			refresh.run();
		});
		JPanel titleRow = new JPanel(new BorderLayout());
		titleRow.add(title, BorderLayout.WEST);
		titleRow.add(button, BorderLayout.EAST);

		JPanel display = new JPanel(new BorderLayout());
		MaterialTabGroup tabs = new MaterialTabGroup(display);
		tabs.setLayout(new GridLayout(1, 2, 4, 0));
		MaterialTab flips = new MaterialTab("Flips", tabs, flipList);
		tabs.addTab(flips);
		tabs.addTab(new MaterialTab("Production", tabs, makeList));
		tabs.select(flips);

		JPanel top = column();
		top.add(left(titleRow));
		top.add(left(status));
		top.add(left(summary));
		top.add(left(tabs));
		add(top, BorderLayout.NORTH);
		add(display, BorderLayout.CENTER);
	}

	@Override
	public void onActivate()
	{
		opened.run();
	}

	@Override
	public void onDeactivate()
	{
		closed.run();
	}

	void show(PlayerState s, List<Calculator.Flip> flips, List<Calculator.Make> makes, long at, String error)
	{
		if (error != null)
		{
			status.setForeground(WARNING);
			status.setText(html("Could not refresh: " + escape(error) + (at > 0 ? ". Showing prices from " + time(at) + "." : ".")));
		}
		else if (at > 0)
		{
			status.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			status.setText("Prices from " + time(at));
		}
		summary.setForeground(s.loggedIn && !s.hardcoreWorld ? WARNING : ColorScheme.LIGHT_GRAY_COLOR);
		summary.setText(html(summary(s)));
		if (flips == null || makes == null)
		{
			return;
		}

		flipList.removeAll();
		makeList.removeAll();
		String empty = s.cash <= 0 ? "Your cash is not known yet. Open your bank once, or enter Cash in the settings." : null;
		if (empty != null || flips.isEmpty())
		{
			flipList.add(message(empty != null ? empty : s.freeSlots == 0 ? "All your GE slots are in use."
				: "No flips within your settings. Lower the minimum profit or allow more risk."));
		}
		if (empty != null || makes.isEmpty())
		{
			makeList.add(message(empty != null ? empty : "Nothing profitable at your levels. Raise Missing levels to see what comes next."));
		}
		flips.stream().limit(MAX_CARDS).forEach(f -> flipList.add(card(f)));
		makes.stream().limit(MAX_CARDS).forEach(m -> makeList.add(card(m)));
		revalidate();
		repaint();
	}

	private static String summary(PlayerState s)
	{
		if (!s.loggedIn)
		{
			return "Not logged in: levels and GE slots are not taken into account yet.";
		}
		String t = "Cash " + shortGp(s.cash) + " · " + s.freeSlots + (s.freeSlots == 1 ? " slot free" : " slots free");
		if (!s.hardcoreWorld)
		{
			t += "<br>This is not a Hardcore World. The prices below only apply there.";
		}
		return t;
	}

	private JPanel card(Calculator.Flip f)
	{
		JPanel c = card(f.id, f.name, null);
		c.add(row("Quantity", num(f.qty), Color.WHITE));
		c.add(row("Buy at", num(f.buy), PRICE));
		c.add(row("Sell at", num(f.sell), PRICE));
		c.add(row("Profit", "+" + num(f.profit), PROFIT));
		c.add(row("Investment", shortGp(f.qty * f.buy), ColorScheme.LIGHT_GRAY_COLOR));
		if (f.limit > 0)
		{
			c.add(row("Limit per 4 hours", num(f.limit), ColorScheme.LIGHT_GRAY_COLOR));
		}
		if (f.falling)
		{
			c.add(warning("The last sale was much lower. Start small."));
		}
		return c;
	}

	private JPanel card(Calculator.Make m)
	{
		Recipe r = m.recipe;
		JPanel c = card(r.id, r.name, r.note);
		String from = r.inputs.stream()
			.map(i -> i.id == 0 ? num(Math.round(i.qty)) + " gp" : (i.qty == 1 ? "" : amount(i.qty) + " ") + i.name)
			.collect(Collectors.joining(", "));
		c.add(text(from, ColorScheme.LIGHT_GRAY_COLOR));
		c.add(row("Materials", num(Math.round(m.cost)), PRICE));
		c.add(row(r.qty == 1 ? "Sells for" : "Sells for (" + amount(r.qty) + ")", num(Math.round(m.sell)), PRICE));
		c.add(row("Profit each", "+" + num(Math.round(m.profit)), PROFIT));
		c.add(row("Per hour (estimate)", shortGp(Math.round(m.perHour)), PROFIT));
		c.add(row("Make at most", num(m.batch), Color.WHITE));
		c.add(row("Total profit", "+" + shortGp(Math.round(m.batchProfit)), PROFIT));
		if (!r.skills.isEmpty())
		{
			String need = r.skills.entrySet().stream().sorted(Map.Entry.comparingByKey())
				.map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", "));
			c.add(text((m.levelsShort > 0 ? "Not yet: " : "") + need, m.levelsShort > 0 ? WARNING : ColorScheme.LIGHT_GRAY_COLOR));
		}
		if (r.facility != null && !r.facility.isEmpty())
		{
			c.add(text("At: " + r.facility, ColorScheme.LIGHT_GRAY_COLOR));
		}
		if (m.lossNow)
		{
			c.add(warning("A loss at the very latest trades. Test a few first."));
		}
		return c;
	}

	private JPanel card(int id, String name, String note)
	{
		JPanel c = new JPanel()
		{
			@Override
			public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};
		c.setLayout(new BoxLayout(c, BoxLayout.Y_AXIS));
		c.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		c.setAlignmentX(LEFT_ALIGNMENT);
		c.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(0, 0, 6, 0, ColorScheme.DARK_GRAY_COLOR),
			BorderFactory.createEmptyBorder(6, 8, 6, 8)));
		JLabel icon = new JLabel();
		icon.setPreferredSize(new Dimension(36, 32));
		if (itemManager != null)
		{
			itemManager.getImage(id).addTo(icon);
		}
		JLabel title = new JLabel(html("<b>" + escape(name) + "</b>" + (note == null || note.isEmpty() ? "" : "<br>" + escape(note)), 145));
		title.setForeground(Color.WHITE);
		title.setFont(TEXT);
		JPanel head = new JPanel(new BorderLayout(6, 0));
		head.setOpaque(false);
		head.add(icon, BorderLayout.WEST);
		head.add(title, BorderLayout.CENTER);
		head.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		head.setToolTipText("Open the wiki page");
		head.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				if (e.getButton() == MouseEvent.BUTTON1)
				{
					LinkBrowser.browse("https://oldschool.runescape.wiki/w/Special:Lookup?type=item&id=" + id);
				}
			}
		});
		c.add(left(head));
		return c;
	}

	private static JPanel row(String key, String value, Color color)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setOpaque(false);
		JLabel k = new JLabel(key);
		k.setFont(TEXT);
		k.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		JLabel v = new JLabel(value, SwingConstants.RIGHT);
		v.setFont(TEXT);
		v.setForeground(color);
		p.add(k, BorderLayout.WEST);
		p.add(v, BorderLayout.EAST);
		return left(p);
	}

	private static JLabel text(String t, Color color)
	{
		JLabel l = new JLabel(html(escape(t)));
		l.setFont(TEXT);
		l.setForeground(color);
		return left(l);
	}

	private static JLabel warning(String t)
	{
		return text(t, WARNING);
	}

	private static JLabel message(String t)
	{
		JLabel l = text(t, ColorScheme.LIGHT_GRAY_COLOR);
		l.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
		return l;
	}

	private static JPanel column()
	{
		JPanel p = new JPanel();
		p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
		return p;
	}

	private static <T extends javax.swing.JComponent> T left(T c)
	{
		c.setAlignmentX(LEFT_ALIGNMENT);
		return c;
	}

	private static String html(String body)
	{
		return html(body, 185);
	}

	/** A fixed width makes Swing wrap long lines instead of cutting them off. */
	private static String html(String body, int width)
	{
		return "<html><body style='width:" + Math.round(width * .75f) + "pt'>" + body + "</body></html>";
	}

	private static String escape(String s)
	{
		return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	private static String time(long millis)
	{
		return DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis));
	}

	private static String num(long n)
	{
		return NumberFormat.getIntegerInstance(LOCALE).format(n);
	}

	private static String amount(double q)
	{
		return q == Math.rint(q) ? num(Math.round(q)) : String.format(LOCALE, "%.1f", q);
	}

	static String shortGp(long n)
	{
		if (Math.abs(n) >= 1_000_000)
		{
			return String.format(LOCALE, "%.1fm", n / 1e6);
		}
		return Math.abs(n) >= 10_000 ? num(Math.round(n / 1e3)) + "k" : num(n);
	}
}
