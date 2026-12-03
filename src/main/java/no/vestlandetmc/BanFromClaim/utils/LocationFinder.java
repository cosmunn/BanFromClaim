package no.vestlandetmc.BanFromClaim.utils;

import no.vestlandetmc.BanFromClaim.BfcPlugin;
import no.vestlandetmc.BanFromClaim.config.Config;
import no.vestlandetmc.BanFromClaim.handler.CallbackReturnLocation;
import no.vestlandetmc.BanFromClaim.hooks.RegionHook;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class LocationFinder {

	private static final int MAX_CIRCLE_ITERATIONS = 6;
	private static final int CHECK_LOCATIONS_PER_CIRCUMFERENCE = 8;
	private static final int RING_STEP_BLOCKS = 16;
	private static final int MAX_ASYNC_CHUNK_CHECKS = 8;
	private static final int[] EDGE_OFFSETS = {4, 12, 24};

	public static void teleportToSafeLocation(Player player, Location foundLocation) {
		if (player == null || !player.isOnline()) return;

		final Location destination;
		if (foundLocation != null) {
			destination = foundLocation;
		} else if (Config.SAFE_LOCATION != null && Config.SAFE_LOCATION.getWorld() != null) {
			destination = Config.SAFE_LOCATION;
		} else {
			destination = player.getWorld().getSpawnLocation();
		}

		player.teleportAsync(destination);
	}

	private final Location circumferenceCenter;
	private final UUID circumferenceWorldUUID;
	private final int minX;
	private final int maxX;
	private final int minZ;
	private final int maxZ;
	private final int startRadius;

	public LocationFinder(Location loc1, Location loc2, UUID circumferenceWorldUUID, int circumferenceRadius) {
		this.minX = Math.min(loc1.getBlockX(), loc2.getBlockX());
		this.maxX = Math.max(loc1.getBlockX(), loc2.getBlockX());
		this.minZ = Math.min(loc1.getBlockZ(), loc2.getBlockZ());
		this.maxZ = Math.max(loc1.getBlockZ(), loc2.getBlockZ());
		this.circumferenceCenter = new Location(
				loc1.getWorld(),
				minX + (maxX - minX) / 2D,
				64D,
				minZ + (maxZ - minZ) / 2D
		);
		this.circumferenceWorldUUID = circumferenceWorldUUID;

		final double halfX = (maxX - minX) / 2D;
		final double halfZ = (maxZ - minZ) / 2D;
		final int cornerRadius = Math.max(4, (int) Math.ceil(Math.hypot(halfX, halfZ)) + 4);
		this.startRadius = Math.max(cornerRadius, Math.min(circumferenceRadius, cornerRadius + 16));
	}

	/**
	 * Finds a safe location outside any claim without ever synchronously loading or generating chunks.
	 * Checks already-loaded chunks immediately, then falls back to bounded async chunk loading
	 * ({@code gen = false}) before invoking {@code callback} on the main thread.
	 */
	public void IterateCircumferences(CallbackReturnLocation callback) {
		final World world = Bukkit.getWorld(this.circumferenceWorldUUID);
		if (world == null) {
			invokeOnMainThread(callback, null);
			return;
		}

		final List<int[]> unloadedCandidates = new ArrayList<>();
		final List<int[]> candidates = collectCandidates(world);

		for (final int[] coords : candidates) {
			final int bx = coords[0];
			final int bz = coords[1];
			final int chunkX = bx >> 4;
			final int chunkZ = bz >> 4;

			if (world.isChunkLoaded(chunkX, chunkZ)) {
				final Location safeLoc = findSafeLocationInLoadedChunk(world, world.getChunkAt(chunkX, chunkZ), bx, bz);
				if (safeLoc != null) {
					invokeOnMainThread(callback, safeLoc);
					return;
				}
			} else if (unloadedCandidates.size() < MAX_ASYNC_CHUNK_CHECKS) {
				unloadedCandidates.add(coords);
			}
		}

		if (unloadedCandidates.isEmpty()) {
			invokeOnMainThread(callback, null);
			return;
		}

		checkUnloadedCandidatesAsync(world, unloadedCandidates, 0, callback);
	}

	private void checkUnloadedCandidatesAsync(World world, List<int[]> candidates, int index, CallbackReturnLocation callback) {
		if (index >= candidates.size()) {
			invokeOnMainThread(callback, null);
			return;
		}

		final int[] coords = candidates.get(index);
		final int bx = coords[0];
		final int bz = coords[1];
		final int chunkX = bx >> 4;
		final int chunkZ = bz >> 4;

		world.getChunkAtAsync(chunkX, chunkZ, false).whenComplete((chunk, ex) -> {
			final Runnable handleChunk = () -> {
				if (ex == null && chunk != null) {
					final Location safeLoc = findSafeLocationInLoadedChunk(world, chunk, bx, bz);
					if (safeLoc != null) {
						callback.onDone(safeLoc);
						return;
					}
				}
				checkUnloadedCandidatesAsync(world, candidates, index + 1, callback);
			};

			if (Bukkit.isPrimaryThread()) {
				handleChunk.run();
			} else {
				Bukkit.getScheduler().runTask(BfcPlugin.getPlugin(), handleChunk);
			}
		});
	}

	private List<int[]> collectCandidates(World world) {
		final List<int[]> candidates = new ArrayList<>();
		final WorldBorder worldBorder = world.getWorldBorder();
		final int centerX = circumferenceCenter.getBlockX();
		final int centerZ = circumferenceCenter.getBlockZ();

		// First try points immediately outside the 4 claim edges (almost always already loaded)
		for (final int offset : EDGE_OFFSETS) {
			tryAddCandidate(world, worldBorder, candidates, minX - offset, centerZ);
			tryAddCandidate(world, worldBorder, candidates, maxX + offset, centerZ);
			tryAddCandidate(world, worldBorder, candidates, centerX, minZ - offset);
			tryAddCandidate(world, worldBorder, candidates, centerX, maxZ + offset);
		}

		// Then expand linearly in bounded circular rings
		for (int ring = 0; ring < MAX_CIRCLE_ITERATIONS; ring++) {
			final int radius = startRadius + ring * RING_STEP_BLOCKS;
			final double angleOffset = Math.random() * Math.PI * 2;

			for (int j = 0; j < CHECK_LOCATIONS_PER_CIRCUMFERENCE; j++) {
				final double angle = angleOffset + (j * (Math.PI * 2) / CHECK_LOCATIONS_PER_CIRCUMFERENCE);
				final int bx = (int) Math.floor(circumferenceCenter.getX() + Math.cos(angle) * radius);
				final int bz = (int) Math.floor(circumferenceCenter.getZ() + Math.sin(angle) * radius);
				tryAddCandidate(world, worldBorder, candidates, bx, bz);
			}
		}

		return candidates;
	}

	private void tryAddCandidate(World world, WorldBorder worldBorder, List<int[]> candidates, int bx, int bz) {
		final Location probe = new Location(world, bx + 0.5, 64, bz + 0.5);
		if (!worldBorder.isInside(probe)) return;
		if (!hasClaim(probe)) {
			candidates.add(new int[]{bx, bz});
		}
	}

	private Location findSafeLocationInLoadedChunk(World world, Chunk chunk, int blockX, int blockZ) {
		if (world.getEnvironment() == World.Environment.NETHER) {
			final int localX = blockX & 15;
			final int localZ = blockZ & 15;
			final int maxY = Math.min(122, world.getMaxHeight() - 3);
			final int minY = world.getMinHeight() + 1;

			for (int y = maxY; y >= minY; y--) {
				final Block block = chunk.getBlock(localX, y, localZ);
				if (SafeLocationCheck.BlockSafetyCheck(block)) {
					return new Location(world, block.getX() + 0.5, block.getY() + 1, block.getZ() + 0.5);
				}
			}
			return null;
		}

		final Block highestBlock = world.getHighestBlockAt(blockX, blockZ);
		if (SafeLocationCheck.BlockSafetyCheck(highestBlock)) {
			return new Location(world, highestBlock.getX() + 0.5, highestBlock.getY() + 1, highestBlock.getZ() + 0.5);
		}
		return null;
	}

	private void invokeOnMainThread(CallbackReturnLocation callback, Location result) {
		if (Bukkit.isPrimaryThread()) {
			callback.onDone(result);
		} else {
			Bukkit.getScheduler().runTask(BfcPlugin.getPlugin(), () -> callback.onDone(result));
		}
	}

	private boolean hasClaim(Location loc) {
		final RegionHook region = BfcPlugin.getHookManager().getActiveRegionHook();
		final String regionID = region.getRegionID(loc);
		return regionID != null;
	}
}
