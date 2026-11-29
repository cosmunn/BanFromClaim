package no.vestlandetmc.BanFromClaim.listener;

import no.vestlandetmc.BanFromClaim.BfcPlugin;
import no.vestlandetmc.BanFromClaim.config.Config;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RegionListener implements Listener {

	private static final Map<UUID, Long> lastMoveCheck = new ConcurrentHashMap<>();

	@EventHandler(ignoreCancelled = true)
	public void onPlayerEnterClaim(PlayerMoveEvent e) {
		if (!e.hasExplicitlyChangedBlock()) return;

		final Location locFrom = e.getFrom();
		final Location locTo = e.getTo();

		if (Config.MOVECHECK_IGNORE_Y_ONLY
				&& locFrom.getBlockX() == locTo.getBlockX()
				&& locFrom.getBlockZ() == locTo.getBlockZ()) {
			return;
		}

		final Player player = e.getPlayer();

		if (Config.MOVECHECK_INTERVAL_MS > 0) {
			final long now = System.currentTimeMillis();
			final Long lastCheck = lastMoveCheck.get(player.getUniqueId());
			if (lastCheck != null && (now - lastCheck) < Config.MOVECHECK_INTERVAL_MS) {
				return;
			}
			lastMoveCheck.put(player.getUniqueId(), now);
		}

		BfcPlugin.getBanManager().enforceBan(player, locTo, locFrom);
	}

	public static void clearPlayer(UUID uuid) {
		lastMoveCheck.remove(uuid);
	}
}
