package dev.kuzey.freeplay.npc;

import dev.kuzey.freeplay.FreePlay;
import dev.kuzey.freeplay.economy.Shops;
import dev.kuzey.freeplay.faction.Faction;
import dev.kuzey.freeplay.faction.FactionManager;
import dev.kuzey.freeplay.gui.Icon;
import dev.kuzey.freeplay.gui.Menu;
import dev.kuzey.freeplay.gui.Menus;
import dev.kuzey.freeplay.util.Txt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import java.util.Locale;

/**
 * The people in the bases. They are villagers that don't move, can't be hurt and don't trade:
 * right-clicking them opens their menu instead.
 */
public final class Npcs {
	private Npcs() {}

	public static final String TAG = "usmp_npc";

	public enum Role {
		GUIDE("&e&lTown Guide", "town", VillagerProfession.LIBRARIAN, VillagerType.PLAINS),
		MERCHANT("&2&lMerchant", "town", VillagerProfession.FARMER, VillagerType.PLAINS),
		STOREKEEPER("&2&lStorekeeper", "town", VillagerProfession.TOOLSMITH, VillagerType.PLAINS),
		BANKER("&6&lBanker", "town", VillagerProfession.CARTOGRAPHER, VillagerType.DESERT),
		SHERIFF("&9&lThe Sheriff", "law", VillagerProfession.ARMORER, VillagerType.SNOW),
		QUARTERMASTER("&9&lQuartermaster", "law", VillagerProfession.WEAPONSMITH, VillagerType.SNOW),
		WARDEN("&9&lJail Warden", "jail", VillagerProfession.MASON, VillagerType.SNOW),
		CONSIGLIERE("&4&lThe Consigliere", "mafia", VillagerProfession.CLERIC, VillagerType.SWAMP),
		FIXER("&4&lThe Fixer", "mafia", VillagerProfession.NITWIT, VillagerType.SWAMP),
		FORGEMASTER("&6&lForgemaster", "cindercrest", VillagerProfession.ARMORER, VillagerType.SAVANNA),
		SMITH("&6&lCinder Smith", "cindercrest", VillagerProfession.TOOLSMITH, VillagerType.SAVANNA),
		ARENA_MASTER("&5&lArena Master", "arena", VillagerProfession.BUTCHER, VillagerType.JUNGLE);

		public final String display, spot;
		public final ResourceKey<VillagerProfession> job;
		public final ResourceKey<VillagerType> type;

		Role(String display, String spot, ResourceKey<VillagerProfession> job, ResourceKey<VillagerType> type) {
			this.display = display; this.spot = spot; this.job = job; this.type = type;
		}

		public String tag() { return TAG + "_" + name().toLowerCase(Locale.ROOT); }

		public static Role parse(String s) {
			for (Role r : values()) if (r.name().equalsIgnoreCase(s)) return r;
			return null;
		}
	}

	public static boolean isNpc(Entity e) { return e.getTags().contains(TAG); }

	public static Role roleOf(Entity e) {
		for (Role r : Role.values()) if (e.getTags().contains(r.tag())) return r;
		return null;
	}

	/** Puts an NPC here (removes an old one with the same job standing close by first). */
	public static Villager spawn(ServerLevel level, BlockPos pos, Role role, float yaw) {
		for (Entity old : level.getEntities((Entity) null, new AABB(pos).inflate(6), e -> e.getTags().contains(role.tag()))) old.discard();
		Villager v = EntityType.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		if (v == null) return null;
		v.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
		v.setYHeadRot(yaw);
		v.setVillagerData(new VillagerData(BuiltInRegistries.VILLAGER_TYPE.getOrThrow(role.type), BuiltInRegistries.VILLAGER_PROFESSION.getOrThrow(role.job), 5));
		v.setNoAi(true);
		v.setInvulnerable(true);
		v.setSilent(true);
		v.setPersistenceRequired();
		v.setCustomName(Component.literal(Txt.c(role.display)));
		v.setCustomNameVisible(true);
		v.addTag(TAG);
		v.addTag(role.tag());
		level.addFreshEntity(v);
		return v;
	}

	public static int removeAll(ServerLevel level) {
		int n = 0;
		for (Entity e : level.getAllEntities()) if (e != null && isNpc(e)) { e.discard(); n++; }
		return n;
	}

	/** A player right-clicked an NPC. */
	public static void interact(ServerPlayer p, Entity npc) {
		Role role = roleOf(npc);
		if (role == null) return;
		Txt.sound(p, SoundEvents.VILLAGER_AMBIENT, 1f);
		FreePlay.quests().onTalk(p, role);
		switch (role) {
			case GUIDE -> guide(p);
			case MERCHANT -> Shops.openSell(p, null);
			case STOREKEEPER -> Shops.open(p, Shops.Shop.GENERAL, null);
			case BANKER -> Menus.bank(p);
			case SHERIFF -> recruiter(p, Faction.LAW, "\"Keep the peace. Catch the wanted. Get paid.\"");
			case QUARTERMASTER -> Shops.open(p, Shops.Shop.ARMORY, null);
			case WARDEN -> Menus.warden(p);
			case CONSIGLIERE -> recruiter(p, Faction.MAFIA, "\"The Family looks after its own.\"");
			case FIXER -> Menus.fixer(p);
			case FORGEMASTER -> recruiter(p, Faction.CINDERCREST, "\"Steel and fire. Nothing else lasts.\"");
			case SMITH -> Shops.open(p, Shops.Shop.FORGE, null);
			case ARENA_MASTER -> arenaMaster(p);
		}
	}

	private static void guide(ServerPlayer p) {
		Menu.open(p, "&e&lTown Guide", 3, b -> {
			b.set(10, Icon.of(Items.WRITTEN_BOOK).name("&eGet the guide book").build(), (pl, r, s) -> { dev.kuzey.freeplay.hud.Guide.give(pl); pl.closeContainer(); });
			b.set(12, Icon.of(Items.WRITABLE_BOOK).name("&aQuests").lore("Daily quests and the story.").build(), (pl, r, s) -> FreePlay.quests().openMenu(pl));
			b.set(14, Icon.of(Items.WHITE_BANNER).name("&bFactions").build(), (pl, r, s) -> Menus.factions(pl));
			b.set(16, Icon.of(Items.CHEST).name("&6Main menu").build(), (pl, r, s) -> Menus.main(pl));
			b.close(26);
			b.border();
		});
	}

	private static void recruiter(ServerPlayer p, Faction f, String says) {
		boolean member = FactionManager.of(p) == f;
		Menu.open(p, f.color + "&l" + f.display, 3, b -> {
			b.set(4, Icon.of(Menus.banner(f)).name(f.color + "&l" + f.display).lore(says, "", "Perk: &a" + f.perk, "Leader: &f" + FactionManager.leader(f)).build());
			if (!member) b.set(13, Icon.of(Items.EMERALD).name("&aJoin " + f.display).lore("You start as a Recruit.").build(), (pl, r, s) -> { FactionManager.join(pl, f); pl.closeContainer(); });
			else {
				b.set(11, Icon.of(Items.GOLD_INGOT).name("&6Faction bank: " + FreePlay.data().bank(f)).build(), (pl, r, s) -> Menus.bank(pl));
				b.set(13, Icon.of(Items.WRITABLE_BOOK).name("&aQuests").build(), (pl, r, s) -> FreePlay.quests().openMenu(pl));
				b.set(15, Icon.of(Items.BARRIER).name("&cLeave " + f.display).lore("You lose your rank and points.").build(), (pl, r, s) -> { FactionManager.join(pl, Faction.FREE); pl.closeContainer(); });
			}
			if (f == Faction.LAW) b.set(22, Icon.of(Items.PAPER).name("&cBounty Board").build(), (pl, r, s) -> Menus.bounties(pl));
			b.close(26);
			b.border();
		});
	}

	private static void arenaMaster(ServerPlayer p) {
		Menu.open(p, "&5&lArena Master", 3, b -> {
			b.set(11, Icon.of(Items.NETHER_STAR).name("&5Buy boss sigils").lore("Use a sigil in the arena", "to summon its boss.").build(), (pl, r, s) -> Shops.open(pl, Shops.Shop.ARENA, Npcs::arenaMaster));
			b.set(15, Icon.of(Items.WITHER_SKELETON_SKULL).name("&cThe bosses").build(), (pl, r, s) -> FreePlay.bosses().openMenu(pl));
			b.close(26);
			b.border();
		});
	}
}
