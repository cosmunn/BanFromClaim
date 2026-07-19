package no.vestlandetmc.BanFromClaim.schedulers;

import no.vestlandetmc.BanFromClaim.BfcPlugin;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

public class StillCheckScheduler extends BukkitRunnable {

	@Override
	public void run() {
		for (final Player player : Bukkit.getOnlinePlayers()) {
			BfcPlugin.getBanManager().kickPlayer(player, player.getLocation());
		}
	}
}
