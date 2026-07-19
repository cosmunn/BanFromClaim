package no.vestlandetmc.BanFromClaim.hooks;

import com.griefdefender.api.Core;
import com.griefdefender.api.GriefDefender;
import com.griefdefender.api.claim.Claim;
import com.griefdefender.api.claim.TrustTypes;
import com.griefdefender.api.event.RemoveClaimEvent;
import com.griefdefender.lib.flowpowered.math.vector.Vector3i;
import com.griefdefender.lib.kyori.event.EventSubscriber;
import no.vestlandetmc.BanFromClaim.BfcPlugin;
import no.vestlandetmc.BanFromClaim.config.ClaimData;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.checkerframework.checker.nullness.qual.NonNull;

import java.util.UUID;

public class GriefDefenderHook implements RegionHook {

	public GriefDefenderHook() {
		registerDeleteClaimEvent();
	}

	@Override
	public boolean isInsideRegion(Player player) {
		final Claim claim = claimAt(player.getLocation());
		return claim != null && !claim.isWilderness();
	}

	@Override
	public boolean isInsideRegion(Player player, String regionID) {
		final Claim claim = claimById(regionID);
		return claim != null && claim.contains(player.getLocation().getBlockX(), player.getLocation().getBlockY(), player.getLocation().getBlockZ());
	}

	@Override
	public boolean isManager(OfflinePlayer player, String regionID) {
		final Claim claim = claimById(regionID);
		return claim != null && claim.getUserTrusts(TrustTypes.MANAGER).contains(player.getUniqueId());
	}

	@Override
	public String getRegionID(Player player) {
		return getRegionID(player.getLocation());
	}

	@Override
	public String getRegionID(Location location) {
		final Claim claim = claimAt(location);
		if (claim == null || claim.isWilderness()) return null;
		return claim.getUniqueId().toString();
	}

	@Override
	public Object getRegion(Player player) {
		return getRegion(player.getLocation());
	}

	@Override
	public Object getRegion(Location location) {
		final Claim claim = claimAt(location);
		return claim != null && !claim.isWilderness() ? claim : null;
	}

	@Override
	public Location getGreaterBoundaryCorner(String regionID) {
		final Claim claim = claimById(regionID);
		if (claim == null) return null;
		return new Location(Bukkit.getWorld(claim.getWorldUniqueId()), claim.getGreaterBoundaryCorner().getX(), 64D, claim.getGreaterBoundaryCorner().getZ());
	}

	@Override
	public Location getLesserBoundaryCorner(String regionID) {
		final Claim claim = claimById(regionID);
		if (claim == null) return null;
		return new Location(Bukkit.getWorld(claim.getWorldUniqueId()), claim.getLesserBoundaryCorner().getX(), 64D, claim.getLesserBoundaryCorner().getZ());
	}

	@Override
	public int sizeRadius(String regionID) {
		final Claim claim = claimById(regionID);
		return claim != null ? Math.max(claim.getLength(), claim.getWidth()) : 0;
	}

	@Override
	public boolean isOwner(OfflinePlayer player, String claimID) {
		final Claim claim = claimById(claimID);
		return claim != null && claim.getOwnerUniqueId() != null && player.getUniqueId().toString().equals(claim.getOwnerUniqueId().toString());
	}

	@Override
	public UUID getOwnerID(String regionID) {
		final Claim claim = claimById(regionID);
		return claim != null ? claim.getOwnerUniqueId() : null;
	}

	@Override
	public String getClaimOwnerName(String regionID) {
		final Claim claim = claimById(regionID);
		return claim != null ? claim.getOwnerName() : null;
	}

	@Override
	public boolean hasTrust(OfflinePlayer player, String regionID) {
		final Claim claim = claimById(regionID);
		return claim != null && claim.isUserTrusted(player.getUniqueId(), TrustTypes.ACCESSOR);
	}

	@Override
	public boolean regionExist(String regionID) {
		final Claim claim = claimById(regionID);
		return claim != null && !claim.isWilderness();
	}

	private Claim claimById(String regionID) {
		return GriefDefender.getCore().getClaim(UUID.fromString(regionID));
	}

	private Claim claimAt(Location location) {
		final var claimManager = GriefDefender.getCore().getClaimManager(location.getWorld().getUID());
		if (claimManager == null) return null;

		final Vector3i vector = Vector3i.from(location.getBlockX(), location.getBlockY(), location.getBlockZ());
		return claimManager.getClaimAt(vector);
	}

	private void registerDeleteClaimEvent() {
		GriefDefender.getEventManager().getBus().subscribe(RemoveClaimEvent.class, new EventSubscriber<RemoveClaimEvent>() {

			@Override
			public void on(@NonNull RemoveClaimEvent event) throws Throwable {
				final FileConfiguration data = BfcPlugin.getDataFile();
				boolean dataChange = false;

				if (data.contains("bfc_claim_data." + event.getClaim().getUniqueId().toString())) {
					data.set("bfc_claim_data." + event.getClaim().getUniqueId().toString(), null);
					dataChange = true;
				}

				if (data.contains("claims-ban-all." + event.getClaim().getUniqueId().toString())) {
					data.set("claims-ban-all." + event.getClaim().getUniqueId().toString(), null);
					dataChange = true;
				}

				if (dataChange) {
					ClaimData.saveDatafile();
				}
			}
		});
	}
}
