package no.vestlandetmc.BanFromClaim.utils;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

public class PlayerRidePlayer {

	public static Player getPassenger(Player player) {
		for (Entity passenger : player.getPassengers()) {
			if (passenger instanceof Player target) {
				return target;
			}
		}

		return null;
	}
}
