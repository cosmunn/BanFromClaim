package no.vestlandetmc.BanFromClaim.utils;

import no.vestlandetmc.BanFromClaim.BfcPlugin;
import no.vestlandetmc.BanFromClaim.config.ClaimData;
import no.vestlandetmc.BanFromClaim.config.Config;
import no.vestlandetmc.BanFromClaim.config.Messages;
import no.vestlandetmc.BanFromClaim.handler.MessageHandler;
import no.vestlandetmc.BanFromClaim.handler.ParticleHandler;
import no.vestlandetmc.BanFromClaim.hooks.RegionHook;
import no.vestlandetmc.BanFromClaim.listener.CombatMode;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.UUID;

public class BanManager {

	private final ClaimData claimData = new ClaimData();

	public void enforceBan(Player player, Location locTo, Location locFrom) {
		final Player passenger = PlayerRidePlayer.getPassenger(player);
		final boolean playerCanBypass = canBypass(player);

		if (playerCanBypass && passenger == null) return;

		final boolean checkPlayer = !playerCanBypass && ClaimData.mightPlayerBeBanned(player.getUniqueId());
		final boolean checkPassenger = passenger != null && !canBypass(passenger)
				&& (ClaimData.mightPlayerBeBanned(passenger.getUniqueId()) || ClaimData.mightPlayerBeBanned(player.getUniqueId()));
		if (!checkPlayer && !checkPassenger) return;

		final RegionHook regionHook = BfcPlugin.getHookManager().getActiveRegionHook();
		final String regionID = regionHook.getRegionID(locTo);
		if (regionID == null) return;

		final boolean allBanned = claimData.isAllBanned(regionID);
		final boolean playerBannedInClaim = allBanned || claimData.isPlayerBanned(regionID, player.getUniqueId());

		if (checkPassenger
				&& (playerBannedInClaim || claimData.isPlayerBanned(regionID, passenger.getUniqueId()))
				&& !regionHook.hasTrust(passenger, regionID)) {
			passenger.teleport(player.getLocation().add(0, 4, 0));
		}

		if (!checkPlayer || !playerBannedInClaim) return;
		if (regionHook.hasTrust(player, regionID)) return;

		final UUID ownerUUID = regionHook.getOwnerID(regionID);
		if (ownerUUID == null) return;

		if (Config.COMBAT_ENABLED
				&& CombatMode.attackerContains(player.getUniqueId())
				&& CombatMode.getAttacker(player.getUniqueId()).equals(ownerUUID)) {
			return;
		}

		final String regionIdFrom = regionHook.getRegionID(locFrom);

		if (regionIdFrom != null && regionIdFrom.equals(regionID)) {
			teleportOutOfClaim(player, regionHook, regionID);
		} else {
			final Location tpLoc = player.getLocation().add(locFrom.toVector().subtract(locTo.toVector()).normalize().multiply(3));
			if (tpLoc.getBlock().getType().equals(Material.AIR)) {
				player.teleport(tpLoc);
			} else {
				final Location safeLoc = tpLoc.getWorld().getHighestBlockAt(tpLoc).getLocation().add(0D, 1D, 0D);
				player.teleport(safeLoc);
			}

			new ParticleHandler(locTo).drawCircle(1, locTo.getBlockX() == locFrom.getBlockX());
		}

		if (!MessageHandler.spamMessageClaim.contains(player.getUniqueId())) {
			MessageHandler.sendTitle(player, Messages.TITLE_MESSAGE, Messages.SUBTITLE_MESSAGE);
			MessageHandler.spamMessageClaim.add(player.getUniqueId());

			Bukkit.getScheduler().runTaskLater(BfcPlugin.getPlugin(), () -> MessageHandler.spamMessageClaim.remove(player.getUniqueId()), 5L * 20L);
		}
	}

	public void kickPlayer(Player player, Location locTo) {
		if (canBypass(player)) return;
		if (!ClaimData.mightPlayerBeBanned(player.getUniqueId())) return;

		final RegionHook regionHook = BfcPlugin.getHookManager().getActiveRegionHook();
		final String regionID = regionHook.getRegionID(locTo);
		if (regionID == null) return;

		if ((claimData.isAllBanned(regionID) || claimData.isPlayerBanned(regionID, player.getUniqueId()))
				&& !regionHook.hasTrust(player, regionID)) {
			teleportOutOfClaim(player, regionHook, regionID);
		}
	}

	private void teleportOutOfClaim(Player player, RegionHook regionHook, String regionID) {
		final Location greaterBoundaryCorner = regionHook.getGreaterBoundaryCorner(regionID);
		final Location lesserBoundaryCorner = regionHook.getLesserBoundaryCorner(regionID);

		if (greaterBoundaryCorner == null || lesserBoundaryCorner == null) {
			LocationFinder.teleportToSafeLocation(player, null);
		} else {
			final int sizeRadius = regionHook.sizeRadius(regionID);
			final LocationFinder lf = new LocationFinder(greaterBoundaryCorner, lesserBoundaryCorner, player.getWorld().getUID(), sizeRadius);
			Bukkit.getScheduler().runTask(BfcPlugin.getPlugin(), () -> lf.IterateCircumferences(randomCircumferenceRadiusLoc -> LocationFinder.teleportToSafeLocation(player, randomCircumferenceRadiusLoc)));
		}
	}

	private boolean canBypass(Player player) {
		return player.getGameMode() == GameMode.SPECTATOR || player.hasPermission("bfc.bypass");
	}
}
