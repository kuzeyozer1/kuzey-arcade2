package dev.kuzey.freeplay.gui;

import dev.kuzey.freeplay.util.Txt;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A chest menu that runs only on the server. Nothing can be taken out of it:
 * every slot is a button. Clients don't need the mod to use it (vanilla chest screen).
 */
public class Menu extends ChestMenu {
	/** What happens when a button is clicked. right = right mouse button, shift = shift-click. */
	public interface Action { void run(ServerPlayer p, boolean right, boolean shift); }

	private final Map<Integer, Action> actions;
	private final int size;

	private Menu(MenuType<?> type, int id, net.minecraft.world.entity.player.Inventory inv, SimpleContainer c, int rows, Map<Integer, Action> actions) {
		super(type, id, inv, c, rows);
		this.actions = actions;
		this.size = rows * 9;
	}

	private static MenuType<?> type(int rows) {
		return switch (rows) {
			case 1 -> MenuType.GENERIC_9x1;
			case 2 -> MenuType.GENERIC_9x2;
			case 3 -> MenuType.GENERIC_9x3;
			case 4 -> MenuType.GENERIC_9x4;
			case 5 -> MenuType.GENERIC_9x5;
			default -> MenuType.GENERIC_9x6;
		};
	}

	/** Fill in the buttons of a menu. */
	public static final class Builder {
		final int rows;
		final SimpleContainer container;
		final Map<Integer, Action> actions = new HashMap<>();

		Builder(int rows) { this.rows = rows; this.container = new SimpleContainer(rows * 9); }

		public int size() { return rows * 9; }

		public Builder set(int slot, ItemStack icon, Action a) {
			if (slot < 0 || slot >= size()) return this;
			container.setItem(slot, icon);
			if (a != null) actions.put(slot, a); else actions.remove(slot);
			return this;
		}

		public Builder set(int slot, ItemStack icon) { return set(slot, icon, null); }

		/** Grey glass on the edge of the menu. */
		public Builder border() {
			for (int i = 0; i < size(); i++) {
				int r = i / 9, c = i % 9;
				if (r == 0 || r == rows - 1 || c == 0 || c == 8) if (container.getItem(i).isEmpty()) container.setItem(i, Icon.filler());
			}
			return this;
		}

		/** Grey glass in every empty slot. */
		public Builder fill() {
			for (int i = 0; i < size(); i++) if (container.getItem(i).isEmpty()) container.setItem(i, Icon.filler());
			return this;
		}

		/** The slots inside the border, in reading order (for lists). */
		public int[] inner() {
			int[] out = new int[(rows - 2) * 7];
			int n = 0;
			for (int r = 1; r < rows - 1; r++) for (int c = 1; c < 8; c++) out[n++] = r * 9 + c;
			return out;
		}

		public Builder close(int slot) { return set(slot, Icon.close(), (p, r, s) -> p.closeContainer()); }

		public Builder back(int slot, Consumer<ServerPlayer> to) { return set(slot, Icon.back(), (p, r, s) -> to.accept(p)); }
	}

	public static void open(ServerPlayer p, String title, int rows, Consumer<Builder> fill) {
		int r = Math.max(1, Math.min(6, rows));
		Builder b = new Builder(r);
		fill.accept(b);
		p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new Menu(type(r), id, inv, b.container, r, b.actions), Component.literal(Txt.c(title))));
	}

	@Override
	public void clicked(int slot, int button, ClickType type, Player player) {
		// Nothing moves in these menus. We only listen for clicks on our own buttons.
		if (player instanceof ServerPlayer sp && slot >= 0 && slot < size && (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE)) {
			Action a = actions.get(slot);
			if (a != null) {
				Txt.sound(sp, SoundEvents.UI_BUTTON_CLICK.value(), 1.2f);
				try { a.run(sp, button == 1, type == ClickType.QUICK_MOVE); }
				catch (Exception e) { dev.kuzey.freeplay.FreePlay.LOG.error("Menu button failed", e); Txt.msg(sp, "&cSomething went wrong with that button."); }
			}
		}
		// tell the client the real state again so nothing "ghosts" into the cursor
		if (player.containerMenu == this) { setCarried(ItemStack.EMPTY); sendAllDataToRemote(); }
		player.inventoryMenu.sendAllDataToRemote();
	}

	@Override
	public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

	@Override
	public boolean stillValid(Player player) { return true; }
}
