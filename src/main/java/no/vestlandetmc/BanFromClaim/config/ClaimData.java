package no.vestlandetmc.BanFromClaim.config;

import no.vestlandetmc.BanFromClaim.BfcPlugin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class ClaimData {

	private static final String PREFIX = "bfc_claim_data";
	private static final String BAN_ALL_PREFIX = "claims-ban-all";
	private static final Object SAVE_LOCK = new Object();

	private static final Map<String, Set<String>> bannedPlayersCache = new HashMap<>();
	private static final Set<String> banAllCache = new HashSet<>();
	private static final Map<String, Integer> playerBanCount = new HashMap<>();

	public ClaimData() {
	}

	/**
	 * Populates the in-memory ban caches from {@code data.dat}.
	 */
	public static void loadCache() {
		final FileConfiguration cfg = BfcPlugin.getDataFile();
		bannedPlayersCache.clear();
		banAllCache.clear();
		playerBanCount.clear();

		final ConfigurationSection bannedSection = cfg.getConfigurationSection(PREFIX);
		if (bannedSection != null) {
			for (final String claimID : bannedSection.getKeys(false)) {
				final List<String> players = cfg.getStringList(PREFIX + "." + claimID);
				if (!players.isEmpty()) {
					final Set<String> uniquePlayers = new HashSet<>(players);
					bannedPlayersCache.put(claimID, uniquePlayers);
					for (final String uuid : uniquePlayers) {
						playerBanCount.merge(uuid, 1, Integer::sum);
					}
				}
			}
		}

		final ConfigurationSection banAllSection = cfg.getConfigurationSection(BAN_ALL_PREFIX);
		if (banAllSection != null) {
			for (final String claimID : banAllSection.getKeys(false)) {
				if (cfg.getBoolean(BAN_ALL_PREFIX + "." + claimID + ".ban-all")) {
					banAllCache.add(claimID);
				}
			}
		}
	}

	/**
	 * Returns true if any claim has {@code ban-all} enabled or if {@code playerUUID}
	 * is banned in at least one claim, allowing O(1) fast-exit before spatial lookups.
	 */
	public static boolean mightPlayerBeBanned(UUID playerUUID) {
		return !banAllCache.isEmpty() || playerBanCount.containsKey(playerUUID.toString());
	}

	public boolean setClaimData(String claimID, String bannedUUID, boolean add) {
		if (add) {
			if (!existData(claimID, bannedUUID)) {
				addData(claimID, bannedUUID);
				return true;
			}
			return false;
		} else {
			if (existData(claimID, bannedUUID)) {
				removeData(claimID, bannedUUID);
				return true;
			}
			return false;
		}
	}

	public void changeRegionID(String oldID, String newID) {
		final FileConfiguration cfg = BfcPlugin.getDataFile();
		if (!cfg.contains(PREFIX + "." + oldID) && !banAllCache.contains(oldID)) {
			return;
		}

		final Set<String> oldBanned = bannedPlayersCache.remove(oldID);
		final boolean banAll = banAllCache.remove(oldID);

		if ((oldBanned == null || oldBanned.isEmpty()) && !banAll) {
			cfg.set(PREFIX + "." + oldID, null);
			saveDatafile();
			return;
		}

		if (banAll) {
			banAllCache.add(newID);
		}
		cfg.set(BAN_ALL_PREFIX + "." + newID + ".ban-all", banAll);

		if (oldBanned != null && !oldBanned.isEmpty()) {
			bannedPlayersCache.put(newID, oldBanned);
			cfg.set(PREFIX + "." + newID, new ArrayList<>(oldBanned));
		}

		cfg.set(BAN_ALL_PREFIX + "." + oldID, null);
		cfg.set(PREFIX + "." + oldID, null);
		saveDatafile();
	}

	private void addData(String claimID, String bannedUUID) {
		final FileConfiguration cfg = BfcPlugin.getDataFile();
		final Set<String> uuidSet = bannedPlayersCache.computeIfAbsent(claimID, k -> new HashSet<>());
		if (uuidSet.add(bannedUUID)) {
			playerBanCount.merge(bannedUUID, 1, Integer::sum);
		}

		cfg.set(PREFIX + "." + claimID, new ArrayList<>(uuidSet));
		saveDatafile();
	}

	public void banAll(String claimID) {
		final FileConfiguration cfg = BfcPlugin.getDataFile();
		final boolean newState = !banAllCache.contains(claimID);

		if (newState) {
			banAllCache.add(claimID);
		} else {
			banAllCache.remove(claimID);
		}

		cfg.set(BAN_ALL_PREFIX + "." + claimID + ".ban-all", newState);
		saveDatafile();
	}

	public boolean isAllBanned(String claimID) {
		return banAllCache.contains(claimID);
	}

	private void removeData(String claimID, String bannedUUID) {
		final FileConfiguration cfg = BfcPlugin.getDataFile();
		final Set<String> uuidSet = bannedPlayersCache.get(claimID);
		if (uuidSet == null || !uuidSet.remove(bannedUUID)) {
			return;
		}

		decrementBanCount(bannedUUID);

		if (uuidSet.isEmpty()) {
			bannedPlayersCache.remove(claimID);
			cfg.set(PREFIX + "." + claimID, null);
		} else {
			cfg.set(PREFIX + "." + claimID, new ArrayList<>(uuidSet));
		}

		saveDatafile();
	}

	private boolean existData(String claimID, String bannedUUID) {
		final Set<String> uuidSet = bannedPlayersCache.get(claimID);
		return uuidSet != null && uuidSet.contains(bannedUUID);
	}

	public boolean checkClaim(String claimID) {
		return bannedPlayersCache.containsKey(claimID);
	}

	public boolean isPlayerBanned(String claimID, UUID playerUUID) {
		final Set<String> uuidSet = bannedPlayersCache.get(claimID);
		return uuidSet != null && uuidSet.contains(playerUUID.toString());
	}

	public List<String> bannedPlayers(String claimID) {
		final Set<String> uuidSet = bannedPlayersCache.get(claimID);
		if (uuidSet == null || uuidSet.isEmpty()) {
			return null;
		}
		return new ArrayList<>(uuidSet);
	}

	/**
	 * Removes all stored ban data for a deleted claim and updates the cache.
	 */
	public static void deleteClaim(String claimID) {
		final FileConfiguration cfg = BfcPlugin.getDataFile();
		boolean dataChange = false;

		final Set<String> removed = bannedPlayersCache.remove(claimID);
		if (removed != null) {
			for (final String uuid : removed) {
				decrementBanCount(uuid);
			}
			dataChange = true;
		}

		if (banAllCache.remove(claimID)) {
			dataChange = true;
		}

		if (cfg.contains(PREFIX + "." + claimID)) {
			cfg.set(PREFIX + "." + claimID, null);
			dataChange = true;
		}

		if (cfg.contains(BAN_ALL_PREFIX + "." + claimID)) {
			cfg.set(BAN_ALL_PREFIX + "." + claimID, null);
			dataChange = true;
		}

		if (dataChange) {
			saveDatafile();
		}
	}

	private static void decrementBanCount(String uuid) {
		playerBanCount.computeIfPresent(uuid, (k, count) -> count <= 1 ? null : count - 1);
	}

	public static void saveDatafile() {
		final File file = new File(BfcPlugin.getPlugin().getDataFolder(), "data.dat");
		final String data = BfcPlugin.getDataFile().saveToString();

		Bukkit.getScheduler().runTaskAsynchronously(BfcPlugin.getPlugin(), () -> {
			synchronized (SAVE_LOCK) {
				try {
					Files.writeString(file.toPath(), data);
				} catch (final IOException e) {
					BfcPlugin.getPlugin().getLogger().severe(e.getMessage());
				}
			}
		});
	}

	public static void createSection() {
		final FileConfiguration cfg = BfcPlugin.getDataFile();
		boolean changed = false;

		if (!cfg.contains(PREFIX)) {
			cfg.createSection(PREFIX);
			changed = true;
		}
		if (!cfg.contains(BAN_ALL_PREFIX)) {
			cfg.createSection(BAN_ALL_PREFIX);
			changed = true;
		}

		loadCache();

		if (changed) {
			saveDatafile();
		}
	}
}
