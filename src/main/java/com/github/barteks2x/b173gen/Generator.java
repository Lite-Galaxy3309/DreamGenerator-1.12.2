package com.github.barteks2x.b173gen;

import com.github.barteks2x.b173gen.biome.BetaBiome;
import com.github.barteks2x.b173gen.biome.BiomeOld;
import com.github.barteks2x.b173gen.config.VersionTracker;
import com.github.barteks2x.b173gen.config.WorldConfig;
import com.github.barteks2x.b173gen.generator.ChunkProviderAlphaWinter;
import com.github.barteks2x.b173gen.generator.ChunkProviderGenerate;
import com.github.barteks2x.b173gen.generator.ChunkProviderHell;
import com.github.barteks2x.b173gen.generator.ChunkProviderInfdev;
import com.github.barteks2x.b173gen.generator.ChunkProviderSky;
import com.github.barteks2x.b173gen.listener.Beta173GenListener;
import com.github.barteks2x.b173gen.metrics.Metrics;
import com.github.barteks2x.b173gen.oldgen.MinecraftMethods;
import com.github.barteks2x.b173gen.oldgen.WorldChunkManagerAlphaWinterOld;
import com.github.barteks2x.b173gen.oldgen.WorldChunkManagerFixedOld;
import com.github.barteks2x.b173gen.oldgen.WorldChunkManagerOld;
import com.github.barteks2x.b173gen.regenbiomes.BiomeRegen;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.HashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

public class Generator extends JavaPlugin {

	public static Logger log;

	private HashMap<String, WorldConfig> worlds;
	private Beta173GenListener listener;
	private VersionTracker vTracker;

	@Override
	public void onDisable() {
	}

	@Override
	public void onLoad() {
		this.log = this.getLogger();
		MinecraftMethods.init();
	}

	@Override
	public void onEnable() {
		this.saveDefaultConfig();
        this.worlds = new HashMap<String, WorldConfig>(2);
		try {
			Metrics metrics = new Metrics(this);
			metrics.start();
		} catch (IOException ex) {
			logger().log(Level.WARNING, "Couldn't enable metrics!", ex);
		}
		BiomeOld.init(this.getConfig());
		listener = new Beta173GenListener(this);
		this.registerEvents();
		this.getCommand("173generator").setExecutor(this);
		vTracker = new VersionTracker(this);
		vTracker.init();
	}

	@Override
	public ChunkProviderGenerate getDefaultWorldGenerator(String worldName, String id) {
		if (!worlds.containsKey(worldName.trim())) {
			loadWorldConfig(worldName.trim(), id);
		}
		return worlds.get(worldName.trim()).chunkProvider;
	}

	/**
	 * Generator ids that select the Beta 1.7.3 sky dimension instead of the
	 * normal overworld generator. Set them in bukkit.yml like
	 * {@code generator: 173generator:sky}, or in another plugin through
	 * {@code WorldCreator#generator("173generator:sky")}.
	 */
	private static boolean isSkylandsId(String id) {
		if (id == null) {
			return false;
		}
		String trimmed = id.trim().toLowerCase(java.util.Locale.ROOT);
		return trimmed.equals("sky") || trimmed.equals("skylands") || trimmed.equals("sb173");
	}

	/** Default overworld generator (Beta 1.7.3 terrain). */
	public static final String ID_B173 = "b173";
	/** Alpha 1.1.x "winter" world: b173 terrain, snowy biomes, snow everywhere, frozen sea surface. */
	public static final String ID_ALPHA_WINTER = "alpha_winter";
	/** InfDev 20100227: height map terrain, brick pyramids, no bedrock. */
	public static final String ID_INFDEV = "infdev";
	/** Alpha 1.2.3_02, which shares the b173 terrain code; normalized to {@link #ID_B173}. */
	public static final String ID_ALPHA = "alpha";
	/** Alpha 1.2.3_02 nether ("hell") generator, also selected automatically for NETHER worlds. */
	public static final String ID_HELL = "hell";
	/** Alias of {@link #ID_HELL}, normalized to it. */
	public static final String ID_NETHER = "nether";

	/**
	 * Canonical form of a generator id.
	 *
	 * <p>{@code alpha} is not a separate implementation: Alpha 1.2.3_02 and Beta 1.7.3 really do
	 * use the same terrain function (checked line by line against the 1.2.3_02 sources for the
	 * 1.20.1 build), so the id is routed to {@code b173} and the only difference is in the log.</p>
	 *
	 * <p>{@code hell} and {@code nether} both select the nether provider. They only matter for
	 * worlds that are not created with the NETHER environment - a NETHER world always gets the
	 * nether generator, whatever id it was created with (see
	 * {@link #initWorld(World)}).</p>
	 */
	private String normalizeGeneratorId(String id) {
		if (id == null) {
			return ID_B173;
		}
		String trimmed = id.trim().toLowerCase(java.util.Locale.ROOT);
		if (trimmed.isEmpty()) {
			return ID_B173;
		}
		if (trimmed.equals(ID_ALPHA)) {
			this.getLogger().info("Generator id \"alpha\": Alpha 1.2.3_02 uses the same terrain code "
					+ "as Beta 1.7.3, routing to \"b173\" (only the log differs).");
			return ID_B173;
		}
		if (trimmed.equals(ID_HELL) || trimmed.equals(ID_NETHER)) {
			return ID_HELL;
		}
		if (trimmed.equals(ID_B173) || trimmed.equals(ID_ALPHA_WINTER) || trimmed.equals(ID_INFDEV)
				|| isSkylandsId(trimmed)) {
			return trimmed;
		}
		this.getLogger().warning("Unknown generator id \"" + id + "\", falling back to \"" + ID_B173 + "\".");
		return ID_B173;
	}

	/**
	 * Chunk manager for a world, picked by generator id.
	 *
	 * <p>This is the injection point the 1.20.1 build uses through its chunk provider constructor:
	 * {@code alpha_winter} swaps the biome source (and the snow decision), {@code infdev} pins the
	 * whole world to a single biome, {@code hell} pins it to the nether biome, everything else gets
	 * the plain b173 source.</p>
	 *
	 * <p>The other half of {@code alpha_winter} - the frozen sea surface at y = 63 - is not part of
	 * the chunk manager. It lives in {@link ChunkProviderAlphaWinter}, which
	 * {@code loadWorldConfig} installs for that id.</p>
	 */
	private WorldChunkManagerOld createWorldChunkManager(World world, String generatorId) {
		long seed = world.getSeed();
		if (ID_ALPHA_WINTER.equals(generatorId)) {
			return new WorldChunkManagerAlphaWinterOld(seed);
		}
		if (ID_INFDEV.equals(generatorId)) {
			// Same constants as WorldChunkManagerHell173(PLAINS, 0.8, 0.4) in the 1.20.1 build.
			return new WorldChunkManagerFixedOld(seed, BetaBiome.PLAINS, 0.8D, 0.4D);
		}
		if (ID_HELL.equals(generatorId)) {
			return createHellChunkManager(world);
		}
		return new WorldChunkManagerOld(seed);
	}

	/**
	 * The fixed {@code HELL} biome source used by the nether provider.
	 *
	 * <p>Same constants as {@code WorldChunkManagerHell173(BiomeBase173.HELL, 1.0D, 0.0D)} in the
	 * 1.20.1 build. The temperature/humidity values are irrelevant for terrain, but they keep the
	 * snow populator (which the nether does not use) and the populator state deterministic.</p>
	 */
	public static WorldChunkManagerOld createHellChunkManager(World world) {
		return new WorldChunkManagerFixedOld(world.getSeed(), BetaBiome.HELL, 1.0D, 0.0D);
	}

	public void initWorld(World world) {
		if (!(this.worlds.containsKey(world.getName().trim()))) {
			return;
		}

		WorldConfig worldSetting = getOrCreateWorldConfig(world.getName());
		if (worldSetting.isInit) {
			return;
		}
		String generatorId = worldSetting.generatorId == null ? ID_B173 : worldSetting.generatorId;
		boolean nether = world.getEnvironment() == World.Environment.NETHER;

		// The environment wins over the generator id, exactly like in the 1.20.1 build: a world
		// with the NETHER environment always gets the Alpha 1.2.3_02 nether provider.
		if (nether && !(worldSetting.chunkProvider instanceof ChunkProviderHell)) {
			ChunkProviderHell hell = new ChunkProviderHell(worldSetting, this);
			// Bukkit keeps the ChunkGenerator instance it got from getDefaultWorldGenerator(),
			// which happened before this World (and therefore its environment) existed. Point that
			// instance at the nether provider: it forwards chunk generation and populators here.
			worldSetting.chunkProvider.setHellProvider(hell);
			worldSetting.chunkProvider = hell;
			logger().log(Level.INFO, "World {0} uses the NETHER environment: generator id \"{1}\" is "
					+ "overridden by the Alpha 1.2.3_02 nether generator.",
					new Object[] { world.getName(), generatorId });
		}

		if (nether) {
			generatorId = ID_HELL;
		}

		worldSetting.chunkProvider.init(world, createWorldChunkManager(world, generatorId));
		worldSetting.generatorId = generatorId;
		worldSetting.isInit = true;

		logger().log(Level.INFO, "{0} enabled for {1}, generator id: {2}, world seed: {3}",
				new Object[] { this.getDescription().getName(), world.getName(), generatorId, world.getSeed() });

	}

	public WorldConfig getOrCreateWorldConfig(String name) {
		name = name.trim();
		if (!worlds.containsKey(name)) {
			return loadWorldConfig(name);
		}
		return worlds.get(name);
	}

	@Override
	public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
		if (args.length == 0) {
			return false;
		}
		if ("regenbiomes".equalsIgnoreCase(args[0])) {
			if (!sender.hasPermission("b173gen.regenbiomes")) {
				sender.sendMessage("You don't have permission to use this command");
				return true;
			}
			World world = null;
			String tickMillis = "10";
			for (int i = 1; i < args.length; i++) {
				if (args[i].toLowerCase().startsWith("world=")) {
					world = this.getServer().getWorld(args[i].substring("world=".length()));
				} else if (args[i].toLowerCase().startsWith("maxtickmillis=")) {
					tickMillis = args[i].substring("maxtickmillis=".length());
				} else {
					sender.sendMessage("Unknown command argument: " + args[i]);
					return true;
				}
			}
			if (world == null && sender instanceof Entity) {
				world = ((Entity) sender).getWorld();
			}
			if (world == null) {
				sender.sendMessage("No world specified or specified world doesn't exist! ");
				return true;
			}
            if (!this.worlds.containsKey(world.getName().trim())) {
				sender.sendMessage("Specified world isnt 173generator world!");
				return true;
			}
            if(this.worlds.get(world.getName().trim()).chunkProvider.wcm == null) {
                sender.sendMessage("World \""+ world.getName()+"\" is not initialized. It's most likely result of using /reload command or an error during initialization.");
                return true;
            }
			int tickMillisInt;
			try {
				tickMillisInt = Integer.parseInt(tickMillis);
			} catch (NumberFormatException ex) {
				sender.sendMessage(tickMillis + " is not a number, is too big or too small.");
				return true;
			}
			if (tickMillisInt <= 0) {
				sender.sendMessage("maxTickMillis must be positive!");
				return true;
			}
            
			BiomeRegen.regenBiomes(world, sender, this, tickMillisInt);
		}
		return false;
	}

	private void registerEvents() {
		PluginManager pm = this.getServer().getPluginManager();
		pm.registerEvents(listener, this);
	}

	private WorldConfig loadWorldConfig(String name) {
		return loadWorldConfig(name, null);
	}

	private WorldConfig loadWorldConfig(String name, String id) {
		name = name.trim();
		WorldConfig config = new WorldConfig(this, name);
		worlds.put(name, config);
		config.loadConfig();
		String generatorId = normalizeGeneratorId(id);
		config.generatorId = generatorId;
		if (ID_HELL.equals(generatorId)) {
			config.chunkProvider = new ChunkProviderHell(config, this);
		} else if (isSkylandsId(generatorId)) {
			config.chunkProvider = new ChunkProviderSky(config, this);
		} else if (ID_INFDEV.equals(generatorId)) {
			config.chunkProvider = new ChunkProviderInfdev(config, this);
		} else if (ID_ALPHA_WINTER.equals(generatorId)) {
			// Alpha 1.1.x "winter": b173 terrain plus the frozen sea surface (y = 63). The chunk
			// manager injected in initWorld is still WorldChunkManagerAlphaWinterOld.
			config.chunkProvider = new ChunkProviderAlphaWinter(config, this);
		} else {
			// b173 / alpha (normalized): same provider, only the chunk manager injected in
			// initWorld differs.
			config.chunkProvider = new ChunkProviderGenerate(config, this);
		}

		// Alpha 1.2.3_02 passes the gravel noise X/Z swapped
		// ((var2*16), 109.0134, (var1*16)); Beta 1.7.3 does not.
		// Only alpha / alpha_winter enable it; b173 / infdev / sky / hell keep Beta behaviour.
		if (config.chunkProvider instanceof ChunkProviderGenerate && isAlphaSurfaceId(id)) {
			((ChunkProviderGenerate) config.chunkProvider).setSwapGravelNoise(true);
		}
		return config;
	}

	/** Alpha family (1.2.3_02 / 1.0.4 winter) uses the swapped gravel noise. */
	private static boolean isAlphaSurfaceId(String id) {
		if (id == null) {
			return false;
		}
		String trimmed = id.trim().toLowerCase(java.util.Locale.ROOT);
		return trimmed.equals("alpha") || trimmed.equals("alpha_winter");
	}

	public static final Logger logger() {
		return log;
	}
}
