package no.vestlandetmc.BanFromClaim.utils;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collection;

public class PlayerNameSuggestions {

	public static Collection<String> onlinePlayerNames(String[] args) {
		final String input = args.length > 0 ? args[args.length - 1].toLowerCase() : "";

		return Bukkit.getOnlinePlayers().stream()
				.map(Player::getName)
				.filter(name -> name.toLowerCase().startsWith(input))
				.sorted(String.CASE_INSENSITIVE_ORDER)
				.toList();
	}
}
