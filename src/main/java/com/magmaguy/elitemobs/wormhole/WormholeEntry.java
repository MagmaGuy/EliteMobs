package com.magmaguy.elitemobs.wormhole;

import com.magmaguy.elitemobs.config.CommandMessagesConfig;
import com.magmaguy.elitemobs.config.WormholesConfig;
import com.magmaguy.elitemobs.dungeons.EMPackage;
import com.magmaguy.elitemobs.entitytracker.EntityTracker;
import com.magmaguy.elitemobs.mobconstructor.PersistentObject;
import com.magmaguy.elitemobs.mobconstructor.PersistentObjectHandler;
import com.magmaguy.elitemobs.thirdparty.custommodels.CustomModel;
import com.magmaguy.elitemobs.utils.ConfigurationLocation;
import com.magmaguy.freeminecraftmodels.customentity.StaticEntity;
import com.magmaguy.magmacore.DrawLine;
import com.magmaguy.magmacore.util.ChatColorConverter;
import com.magmaguy.magmacore.util.ChunkLocationChecker;
import com.magmaguy.magmacore.util.Logger;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.*;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

public class WormholeEntry implements PersistentObject {
    @Getter
    // Concurrent set: entries can be added/removed off the main thread (config/chunk load) while
    // the per-tick wormhole task copies this set; the plain HashSet threw ArrayIndexOutOfBoundsException
    // from keysToArray when the set was structurally modified mid-copy. newKeySet() copies safely.
    private static final Set<WormholeEntry> wormholeEntries = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final float LINE_WIDTH = 0.04f;
    // Map of RGB colors to concrete materials
    private static final Material[] CONCRETE_COLORS_BY_RGB = {
            Material.WHITE_CONCRETE,      // 0xFFFFFF
            Material.ORANGE_CONCRETE,     // 0xFF6A00
            Material.MAGENTA_CONCRETE,    // 0xFF00FF
            Material.LIGHT_BLUE_CONCRETE, // 0x6699FF
            Material.YELLOW_CONCRETE,     // 0xFFFF00
            Material.LIME_CONCRETE,       // 0x80FF00
            Material.PINK_CONCRETE,       // 0xFF69B4
            Material.GRAY_CONCRETE,       // 0x808080
            Material.LIGHT_GRAY_CONCRETE, // 0xC0C0C0
            Material.CYAN_CONCRETE,       // 0x00FFFF
            Material.PURPLE_CONCRETE,     // 0x800080
            Material.BLUE_CONCRETE,       // 0x0000FF
            Material.BROWN_CONCRETE,      // 0x8B4513
            Material.GREEN_CONCRETE,      // 0x00FF00
            Material.RED_CONCRETE,        // 0xFF0000
            Material.BLACK_CONCRETE       // 0x000000
    };
    // RGB values for each concrete color (matching order above)
    private static final int[] CONCRETE_RGB_VALUES = {
            0xFFFFFF, // WHITE
            0xFF6A00, // ORANGE
            0xFF00FF, // MAGENTA
            0x6699FF, // LIGHT_BLUE
            0xFFFF00, // YELLOW
            0x80FF00, // LIME
            0xFF69B4, // PINK
            0x808080, // GRAY
            0xC0C0C0, // LIGHT_GRAY
            0x00FFFF, // CYAN
            0x800080, // PURPLE
            0x0000FF, // BLUE
            0x8B4513, // BROWN
            0x00FF00, // GREEN
            0xFF0000, // RED
            0x000000  // BLACK
    };
    @Getter
    private final Wormhole wormhole;
    private final int wormholeNumber;
    // Line rendering data (similar to HourglassStructure)
    private final List<DrawLine.LineData> lineDataList = new ArrayList<>();
    @Getter
    private Location location;
    @Getter
    private String locationString;
    private String armorStandText;
    // Use real TextDisplay entity - Minecraft handles visibility automatically
    private TextDisplay textDisplay = null;
    // Custom model for this entry point (FreeMinecraftModels only)
    private StaticEntity staticModel = null;
    private BedrockWormholeMarker bedrockWormholeMarker = null;
    private String worldName;
    @Getter
    @Setter
    private String portalMissingMessage = null;
    @Getter
    @Setter
    private String opMessage = null;
    @Getter
    private boolean showDownloadHint = false;
    private PersistentObjectHandler persistentObjectHandler = null;
    private long[] cachedEdges = null; // Cache edges as long array (p1 << 32 | p2)
    private Material concreteColor = null; // Cache the concrete color
    private boolean linesInitialized = false;
    private int rotationIndex = 0;
    private static final long LINES_RECREATION_COOLDOWN_MS = 500; // 500ms cooldown after clearing
    private static final int TICKS_WITHOUT_LOS_BEFORE_CLEAR = 100; // Clear lines after ~5 seconds without LOS
    private long lastLinesClearTime = 0; // Cooldown to prevent rapid recreation
    private int particleTickCounter = 0; // Counter for particle spawn rate
    private int ticksWithoutLOS = 0; // Track how long no player has had LOS
    private final Set<UUID> playersViewingLines = new HashSet<>(); // Track which players are viewing lines

    public WormholeEntry(Wormhole wormhole, String locationString, int wormholeNumber) {
        this.wormhole = wormhole;
        this.wormholeNumber = wormholeNumber;
        this.locationString = locationString;
        if (wormholeNumber == 1) this.armorStandText = wormhole.getWormholeConfigFields().getLocation1Text();
        else this.armorStandText = wormhole.getWormholeConfigFields().getLocation2Text();
        if (locationString == null) {
            Logger.warn("Wormhole " + wormhole.getWormholeConfigFields().getFilename() + " is missing a wormhole location! Fix this!");
            return;
        }
        setLocationFromConfiguration();

        persistentObjectHandler = new PersistentObjectHandler(this);
        wormholeEntries.add(this);
    }

    /**
     * Gets the custom model name for this wormhole entry point.
     * @return The model name from customModel1 or customModel2 based on wormholeNumber
     */
    private String getCustomModelName() {
        return (wormholeNumber == 1)
                ? wormhole.getWormholeConfigFields().getCustomModel1()
                : wormhole.getWormholeConfigFields().getCustomModel2();
    }

    /**
     * Checks if this wormhole entry should use a custom model.
     * @return true if custom model is configured, enabled, and exists
     */
    private boolean shouldUseCustomModel() {
        String modelName = getCustomModelName();
        return modelName != null && !modelName.isEmpty()
                && CustomModel.customModelsEnabled()
                && CustomModel.getModelPlugin() == CustomModel.ModelPlugin.FREE_MINECRAFT_MODELS
                && CustomModel.modelExists(modelName);
    }

    /**
     * Initialize the custom model for this wormhole entry.
     * Uses StaticEntity from FreeMinecraftModels (no underlying entity needed).
     */
    private void initializeCustomModel() {
        String modelName = getCustomModelName();
        if (modelName == null || modelName.isEmpty()) return;
        if (location == null || location.getWorld() == null) return;
        if (!CustomModel.customModelsEnabled()) return;
        if (CustomModel.getModelPlugin() != CustomModel.ModelPlugin.FREE_MINECRAFT_MODELS) return;
        if (!CustomModel.modelExists(modelName)) return;

        if (staticModel != null) {
            staticModel.remove();
        }
        staticModel = StaticEntity.create(modelName, location.clone());
        if (staticModel != null) {
            // Decorative model — wormhole teleport is proximity-based (see WormholeManager),
            // so the model must not respond to clicks. StaticEntity's default left-click
            // callback damages the model by 1, and default internalHealth is 1, so a single
            // punch removes it. Same no-op-callback pattern used by PlayerDisguiseEntity.
            staticModel.setLeftClickCallback((player, entity) -> {});
            staticModel.setRightClickCallback((player, entity) -> {});
        }
    }

    /**
     * Encode two indices as a long: (smaller << 32) | larger
     */
    private static long encodeEdge(int p1, int p2) {
        if (p1 < p2) {
            return ((long) p1 << 32) | p2;
        } else {
            return ((long) p2 << 32) | p1;
        }
    }

    private Location getDungeonLocation() {
        EMPackage emPackage = EMPackage.getEmPackages().get(locationString);
        if (emPackage == null) {
            // During async init, packages may not be loaded yet; syncInitialization re-resolves wormhole destinations
            if (!EMPackage.getEmPackages().isEmpty()) {
                Logger.warn("Dungeon " + locationString + " is not a valid dungeon packager name! Wormhole " + wormhole.getWormholeConfigFields().getFilename() + " will not lead anywhere.");
            }
            setPortalMissingMessage(WormholesConfig.getDefaultPortalMissingMessage());
            return null;
        }
        if (!emPackage.isDownloaded() || !emPackage.isInstalled()) {
            //Logger.info("Wormhole " + wormhole.getWormholeConfigFields().getFilename() + " will not lead anywhere because the dungeon " + locationString + " is not installed!");
            setPortalMissingMessage(WormholesConfig.getDungeonNotInstalledMessage().replace("$dungeonID", emPackage.getContentPackagesConfigFields().getName()));

            this.showDownloadHint = true;
        }
        Location teleportLocation = emPackage.getContentPackagesConfigFields().getTeleportLocation();
        if (teleportLocation == null) return null;

        worldName = emPackage.getContentPackagesConfigFields().getWorldName();

        return teleportLocation.clone();
    }

    /**
     * The package this end leads to while that package exists but is not installed, or null. Read when a player
     * uses the portal rather than stored: wormholes load before packages do, and a package can be installed or
     * removed later, so a message chosen at construction goes stale.
     */
    public EMPackage getUninstalledDestinationPackage() {
        if (locationString == null || locationString.contains(",")) return null;
        EMPackage emPackage = EMPackage.getEmPackages().get(locationString);
        if (emPackage == null || (emPackage.isDownloaded() && emPackage.isInstalled())) return null;
        return emPackage;
    }

    /** True for a coordinate end whose world is not loaded. */
    boolean isCoordinateInUnloadedWorld() {
        if (locationString == null || !locationString.contains(",")) return false;
        try {
            return location == null || location.getWorld() == null;
        } catch (IllegalArgumentException unloaded) {
            return true;
        }
    }

    private void clearUnavailableMessages() {
        portalMissingMessage = null;
        opMessage = null;
        showDownloadHint = false;
    }

    private void setLocationFromConfiguration() {
        // Recomputed from scratch each time: a world that loads after this entry was built (dungeon worlds load after
        // wormholes on every boot) must not keep the "set up this portal" message from the first, unresolved attempt.
        clearUnavailableMessages();
        if (locationString.contains(",")) {
            this.worldName = ConfigurationLocation.worldName(locationString);
            this.location = ConfigurationLocation.serialize(locationString);
            if (this.location == null || this.location.getWorld() == null) {
                setPortalMissingMessage(WormholesConfig.getDefaultPortalMissingMessage());
                String filename = wormhole.getWormholeConfigFields().getFilename();
                String setupMsg = CommandMessagesConfig.getWormholeOpSetupMessage();
                if (setupMsg != null) {
                    setupMsg = setupMsg
                            .replace("$filename", filename)
                            .replace("$number", String.valueOf(wormholeNumber));
                    if (filename.equals("adventurers_guild_wormhole.yml")) {
                        String agMsg = CommandMessagesConfig.getWormholeAgSpawnRecommendation();
                        if (agMsg != null) setupMsg += "\n" + agMsg;
                    }
                    setOpMessage(setupMsg);
                }
            }
        } else {
            this.location = getDungeonLocation();
        }
    }

    public void onDungeonInstall() {
        clearUnavailableMessages();
        this.location = getDungeonLocation();
        if (persistentObjectHandler != null) persistentObjectHandler.remove();
        persistentObjectHandler = new PersistentObjectHandler(this);
        chunkLoad();
    }

    public void onDungeonUninstall() {
        clearLines();
        if (staticModel != null) {
            staticModel.remove();
            staticModel = null;
        }
        location = null;
    }

    @Override
    public void chunkLoad() {
    }

    @Override
    public void chunkUnload() {
        clearLines();
        playersViewingLines.clear(); // Clear player tracking on chunk unload
        if (textDisplay != null && textDisplay.isValid()) {
            textDisplay.remove();
            textDisplay = null;
        }
        if (staticModel != null) {
            staticModel.remove();
            staticModel = null;
        }
        removeBedrockMarker();
    }

    @Override
    public void worldLoad(World world) {
        // Recalculate the Location from your config (coords or dungeon)
        setLocationFromConfiguration();

        // Only initialize if we have a valid world & chunk loaded
        if (location != null
                && location.getWorld() != null
                && ChunkLocationChecker.chunkAtLocationIsLoaded(location)) {
            chunkLoad();
        }
    }

    @Override
    public void worldUnload() {
        if (location != null) location.setWorld(null);
        remove();
    }

    @Override
    public Location getPersistentLocation() {
        return location;
    }

    @Override
    public String getWorldName() {
        return worldName;
    }

    public void stop() {
        remove();
    }

    /** Retires this entry for good: visuals, persistence registration and its place in the tick set. */
    void discard() {
        stop();
        if (persistentObjectHandler != null) {
            persistentObjectHandler.remove();
            persistentObjectHandler = null;
        }
        wormholeEntries.remove(this);
    }

    private void remove(){
        if (textDisplay != null && textDisplay.isValid()) {
            textDisplay.remove();
            textDisplay = null;
        }
        if (staticModel != null) {
            staticModel.remove();
            staticModel = null;
        }
        removeBedrockMarker();
        clearLines();
    }

    public void updateLocation(Player player) {
        // An instance copy shares the blueprint's config file; never write an instance world location into it.
        if (wormhole.isInstanceCopy()) return;
        Location replacement = player.getLocation().add(0,
                wormhole.getWormholeConfigFields().getSizeMultiplier(), 0);
        wormhole.getWormholeConfigFields().setWormholeEntryLocation(replacement, wormholeNumber);
        remove();
        if (persistentObjectHandler != null) persistentObjectHandler.remove();
        location = replacement;
        locationString = ConfigurationLocation.deserialize(replacement);
        worldName = replacement.getWorld().getName();
        portalMissingMessage = null;
        opMessage = null;
        showDownloadHint = false;
        persistentObjectHandler = new PersistentObjectHandler(this);
        // An end that had no location until now was not ticked yet.
        wormholeEntries.add(this);
    }

    /**
     * Ticks the wormhole entry visuals. Called by WormholeManager with pre-filtered nearby players.
     *
     * @param nearbyPlayers List of players within 30 blocks (already filtered by WormholeManager)
     */
    public void tick(List<Player> nearbyPlayers) {
        // CRITICAL: Check chunk loading FIRST - do nothing if chunk isn't loaded
        if (location == null || location.getWorld() == null ||
                !ChunkLocationChecker.chunkAtLocationIsLoaded(location)) {
            return;
        }

        // Initialize custom model if needed (lazy initialization like textDisplay)
        if (shouldUseCustomModel() && staticModel == null) {
            initializeCustomModel();
        }

        // Update text display if needed - use real TextDisplay entity
        if (armorStandText != null && (textDisplay == null || !textDisplay.isValid())) {
            initializeTextDisplay();
        }

        // Skip geometry rendering when custom model is active. If the model came
        // online after the wireframe path had already spawned line entities (e.g.
        // FMM models finish loading during async init, after a few wireframe ticks
        // have run), tear those leftover lines down here — otherwise the player
        // sees both the model AND the orphaned wireframe stacked at the same spot.
        if (staticModel != null) {
            if (linesInitialized || !lineDataList.isEmpty()) {
                clearLines();
            }
            removeBedrockMarker();
            return;
        }

        tickBedrockMarker(nearbyPlayers);

        // Track players who left the area - clear lines if player set changed significantly
        Set<UUID> currentNearbyPlayerUUIDs = new HashSet<>();
        for (Player player : nearbyPlayers) {
            currentNearbyPlayerUUIDs.add(player.getUniqueId());
        }

        // If players have left and lines are initialized, check if we should recreate
        // This prevents ghosting when players return after leaving
        if (linesInitialized && !playersViewingLines.isEmpty()) {
            Set<UUID> playersWhoLeft = new HashSet<>(playersViewingLines);
            playersWhoLeft.removeAll(currentNearbyPlayerUUIDs);

            // If any player who was viewing left the area, consider recreating lines
            // to ensure clean state when they return
            if (!playersWhoLeft.isEmpty()) {
                // Small grace period to avoid constant recreation
                if (ticksWithoutLOS > 20) { // ~1 second grace period
                    clearLines();
                }
            }
        }

        playersViewingLines.clear();
        playersViewingLines.addAll(currentNearbyPlayerUUIDs);

        // Update visual effects (lines) if enabled and at least one player has line of sight
        if (!WormholesConfig.isNoParticlesMode() &&
                wormhole.getWormholeConfigFields().getStyle() != Wormhole.WormholeStyle.NONE) {
            // Only update visuals if at least one player can see the wormhole
            if (anyPlayerHasLineOfSight(nearbyPlayers)) {
                ticksWithoutLOS = 0; // Reset counter when player has LOS
                updateVisualEffects();
            } else {
                // No player has LOS - track and clear lines after a while to prevent ghost artifacts
                ticksWithoutLOS++;
                if (ticksWithoutLOS >= TICKS_WITHOUT_LOS_BEFORE_CLEAR && linesInitialized) {
                    clearLines();
                    ticksWithoutLOS = 0;
                }
            }
        }
    }

    /**
     * Checks if any player in the list has line of sight to the wormhole center.
     * Uses raytrace to detect if blocks are obstructing the view.
     *
     * @param players List of nearby players to check
     * @return true if at least one player can see the wormhole
     */
    private boolean anyPlayerHasLineOfSight(List<Player> players) {
        if (players.isEmpty() || location == null || location.getWorld() == null) {
            return false;
        }

        World world = location.getWorld();

        for (Player player : players) {
            Location playerEyes = player.getEyeLocation();
            Vector direction = location.toVector().subtract(playerEyes.toVector());
            double distance = direction.length();

            if (distance < 0.1) {
                // Player is essentially at the wormhole center
                return true;
            }

            direction.normalize();

            // Raytrace from player eyes to wormhole center
            RayTraceResult result = world.rayTraceBlocks(
                    playerEyes,
                    direction,
                    distance,
                    FluidCollisionMode.NEVER,
                    true // ignore passable blocks like grass, flowers, etc.
            );

            // If no block was hit, the player has line of sight
            if (result == null) {
                return true;
            }
        }

        return false; // All players are blocked by terrain
    }

    /**
     * Initialize text display using real TextDisplay entity.
     * Minecraft handles visibility automatically.
     */
    public void initializeTextDisplay() {
        if (armorStandText == null) return;
        if (location == null || location.getWorld() == null) return;

        // Remove old text display if it exists
        if (textDisplay != null && textDisplay.isValid()) {
            textDisplay.remove();
        }

        // Adjust Y offset: higher when custom model is present to clear the model
        double sizeMultiplier = wormhole.getWormholeConfigFields().getSizeMultiplier();
        double yOffset = (staticModel != null) ? 2.0 * sizeMultiplier : 1.2 * sizeMultiplier;
        Location textLocation = location.clone().add(0, yOffset, 0);

        textDisplay = textLocation.getWorld().spawn(textLocation, TextDisplay.class, display -> {
            display.setText(ChatColorConverter.convert(armorStandText));
            display.setBillboard(Display.Billboard.CENTER);
            display.setShadowed(false);
            display.setPersistent(false);
        });
        EntityTracker.registerVisualEffects(textDisplay);
    }

    /**
     * Update visual effects using DrawLine (similar to HourglassStructure)
     */
    private void updateVisualEffects() {
        List<List<Vector>> cachedRotations = wormhole.getCachedRotations();
        if (cachedRotations.isEmpty()) return;

        // Update rotation index - cycle through all rotations smoothly
        if (rotationIndex >= cachedRotations.size()) {
            rotationIndex = 0;
        }

        // Update lines every frame (animation runs at tick rate)
        updateLines(cachedRotations.get(rotationIndex));

        // Add minimal particles at key points (only every 5 ticks)
        particleTickCounter++;
        if (particleTickCounter >= 5) {
            spawnMinimalParticles(cachedRotations.get(rotationIndex));
            particleTickCounter = 0;
        }

        // Increment for next frame - this ensures smooth animation
        rotationIndex++;
    }

    /**
     * Update lines for current rotation frame
     */
    private void updateLines(List<Vector> currentFrame) {
        if (currentFrame.size() < 2) return;

        World world = location.getWorld();
        if (world == null) return;

        // Check if lines need to be (re)created
        boolean needsRecreation = !linesInitialized || cachedEdges == null || areLinesDeleted();

        if (needsRecreation) {
            // Enforce cooldown to prevent rapid recreation (which causes UUID conflicts and jitter)
            if (System.currentTimeMillis() - lastLinesClearTime < LINES_RECREATION_COOLDOWN_MS) {
                // During cooldown, still try to update existing valid lines
                if (!lineDataList.isEmpty()) {
                    updateExistingLines(currentFrame);
                }
                return;
            }

            // Store old lines temporarily so we can remove them AFTER creating new ones
            List<DrawLine.LineData> oldLines = new ArrayList<>(lineDataList);
            lineDataList.clear();
            linesInitialized = false;

            // Get concrete color that matches the wormhole's particle color (only once)
            concreteColor = getConcreteColorForWormhole();

            // Get edges from shape (connect points based on shape type) - cache this
            if (cachedEdges == null) cachedEdges = getEdgesForShape(wormhole.getCachedRotations().getFirst());

            // Create lines for each edge
            try {
                for (long edge : cachedEdges) {
                    int p1 = (int) (edge >>> 32);
                    int p2 = (int) (edge & 0xFFFFFFFFL);
                    if (p1 >= currentFrame.size() || p2 >= currentFrame.size()) continue;

                    Vector v1 = currentFrame.get(p1);
                    Vector v2 = currentFrame.get(p2);

                    Location loc1 = location.clone().add(v1);
                    Location loc2 = location.clone().add(v2);

                    DrawLine.LineData line = DrawLine.drawLine(loc1, loc2, LINE_WIDTH, concreteColor, -1);
                    if (line != null) {
                        lineDataList.add(line);
                    }
                }
                linesInitialized = true;

                // Now remove old lines AFTER new ones are created to prevent flickering
                for (DrawLine.LineData oldLine : oldLines) {
                    if (oldLine != null) oldLine.remove();
                }
                lastLinesClearTime = System.currentTimeMillis();
            } catch (Exception e) {
                // If entity creation fails, restore old lines and retry next cycle
                for (DrawLine.LineData newLine : lineDataList) {
                    if (newLine != null) newLine.remove();
                }
                lineDataList.clear();
                lineDataList.addAll(oldLines);
                linesInitialized = !lineDataList.isEmpty();
                lastLinesClearTime = System.currentTimeMillis();
                return;
            }
        } else {
            // Update existing line positions instead of recreating
            int lineIndex = 0;
            for (long edge : cachedEdges) {
                int p1 = (int) (edge >>> 32);
                int p2 = (int) (edge & 0xFFFFFFFFL);
                if (p1 >= currentFrame.size() || p2 >= currentFrame.size()) continue;
                if (lineIndex >= lineDataList.size()) break;

                Vector v1 = currentFrame.get(p1);
                Vector v2 = currentFrame.get(p2);

                Location loc1 = location.clone().add(v1);
                Location loc2 = location.clone().add(v2);

                DrawLine.LineData line = lineDataList.get(lineIndex);
                if (line != null) {
                    DrawLine.updateLine(line, loc1, loc2);
                }
                lineIndex++;
            }
        }
    }

    /**
     * Check if lines have been deleted and need to be recreated
     */
    private boolean areLinesDeleted() {
        if (lineDataList.isEmpty()) return true;

        // Add chunk check
        if (location == null || location.getWorld() == null ||
                !ChunkLocationChecker.chunkAtLocationIsLoaded(location)) {
            return true;
        }

        for (DrawLine.LineData line : lineDataList) {
            if (line == null || !line.getDisplay().isValid()) {
                return true;
            }
        }

        return false;
    }

    /**
     * Update existing lines during cooldown period - only updates valid lines
     */
    private void updateExistingLines(List<Vector> currentFrame) {
        if (cachedEdges == null) return;

        int lineIndex = 0;
        for (long edge : cachedEdges) {
            int p1 = (int) (edge >>> 32);
            int p2 = (int) (edge & 0xFFFFFFFFL);
            if (p1 >= currentFrame.size() || p2 >= currentFrame.size()) continue;
            if (lineIndex >= lineDataList.size()) break;

            Vector v1 = currentFrame.get(p1);
            Vector v2 = currentFrame.get(p2);

            Location loc1 = location.clone().add(v1);
            Location loc2 = location.clone().add(v2);

            DrawLine.LineData line = lineDataList.get(lineIndex);
            if (line != null && line.getDisplay().isValid()) {
                DrawLine.updateLine(line, loc1, loc2);
            }
            lineIndex++;
        }
    }

    /**
     * Spawn minimal particles at key points for visual enhancement
     */
    private void spawnMinimalParticles(List<Vector> currentFrame) {
        World world = location.getWorld();
        if (world == null) return;

        // Only spawn particles at a subset of points to keep it minimal
        int particleInterval = Math.max(1, currentFrame.size() / 8); // ~8 particles max

        for (int i = 0; i < currentFrame.size(); i += particleInterval) {
            Vector v = currentFrame.get(i);
            Location particleLoc = location.clone().add(v);

            // Use the wormhole's particle color
            world.spawnParticle(
                    Particle.DUST,
                    particleLoc,
                    1, .25, .25, .25, 0,
                    new Particle.DustOptions(wormhole.getParticleColor(), 0.5f)
            );
        }
    }

    /**
     * Get edges for the current shape type - matches the trace() calls in VisualEffects
     * This draws lines directly between the points that trace() would connect
     * Returns array of longs encoding edge pairs: (p1 << 32) | p2 where p1 < p2
     */
    private long[] getEdgesForShape(List<Vector> allPoints) {
        Wormhole.WormholeStyle style = wormhole.getWormholeConfigFields().getStyle();
        double sizeMultiplier = wormhole.getWormholeConfigFields().getSizeMultiplier();

        // Generate edges based on shape type, matching the trace() calls in VisualEffects
        switch (style) {
            case CUBE:
                return getCubeEdges(allPoints, sizeMultiplier);
            case CRYSTAL:
                return getCrystalEdges(allPoints, sizeMultiplier);
            case ICOSAHEDRON:
                return getIcosahedronEdges(allPoints, sizeMultiplier);
            default:
                return new long[0];
        }
    }

    /**
     * Generate edges for cube - matches trace() calls: top->front, bottom->front, front->side
     * Plus rotated versions for all 4 sides
     */
    private long[] getCubeEdges(List<Vector> allPoints, double sizeMultiplier) {
        Set<Long> edgeSet = new HashSet<>();

        // Find vertices by matching the original vectors
        // top (0, 1, 0), bottom (0, -1, 0), front (1, 0, 0), side (0, 0, 1)
        // Then rotated versions at 90, 180, 270 degrees

        // For each rotation frame, find the vertices and connect them as trace() would
        // We'll find points that match the original vertex positions (within tolerance)
        double tolerance = 0.1 * sizeMultiplier;

        // Find indices for key vertices in current frame
        Integer topIdx = findVertexIndex(allPoints, new Vector(0, 1, 0).multiply(sizeMultiplier), tolerance);
        Integer bottomIdx = findVertexIndex(allPoints, new Vector(0, -1, 0).multiply(sizeMultiplier), tolerance);
        Integer frontIdx = findVertexIndex(allPoints, new Vector(1, 0, 0).multiply(sizeMultiplier), tolerance);
        Integer sideIdx = findVertexIndex(allPoints, new Vector(0, 0, 1).multiply(sizeMultiplier), tolerance);

        // Also find rotated versions
        Integer backIdx = findVertexIndex(allPoints, new Vector(-1, 0, 0).multiply(sizeMultiplier), tolerance);
        Integer leftIdx = findVertexIndex(allPoints, new Vector(0, 0, -1).multiply(sizeMultiplier), tolerance);

        // Connect edges as trace() does: top->front, bottom->front, front->side
        if (topIdx != null && frontIdx != null) edgeSet.add(encodeEdge(topIdx, frontIdx));
        if (bottomIdx != null && frontIdx != null) edgeSet.add(encodeEdge(bottomIdx, frontIdx));
        if (frontIdx != null && sideIdx != null) edgeSet.add(encodeEdge(frontIdx, sideIdx));

        // Connect rotated sides
        if (topIdx != null && backIdx != null) edgeSet.add(encodeEdge(topIdx, backIdx));
        if (bottomIdx != null && backIdx != null) edgeSet.add(encodeEdge(bottomIdx, backIdx));
        if (backIdx != null && leftIdx != null) edgeSet.add(encodeEdge(backIdx, leftIdx));
        if (frontIdx != null && leftIdx != null) edgeSet.add(encodeEdge(frontIdx, leftIdx));
        if (topIdx != null && sideIdx != null) edgeSet.add(encodeEdge(topIdx, sideIdx));
        if (topIdx != null && leftIdx != null) edgeSet.add(encodeEdge(topIdx, leftIdx));
        if (bottomIdx != null && sideIdx != null) edgeSet.add(encodeEdge(bottomIdx, sideIdx));
        if (bottomIdx != null && leftIdx != null) edgeSet.add(encodeEdge(bottomIdx, leftIdx));

        // Connect the side points in a square around the center (missing center edges)
        if (frontIdx != null && backIdx != null) edgeSet.add(encodeEdge(frontIdx, backIdx));
        if (sideIdx != null && leftIdx != null) edgeSet.add(encodeEdge(sideIdx, leftIdx));

        return edgeSet.stream().mapToLong(Long::longValue).toArray();
    }

    /**
     * Generate edges for crystal - matches trace() calls: top->front, bottom->front, front->side
     */
    private long[] getCrystalEdges(List<Vector> allPoints, double sizeMultiplier) {
        Set<Long> edgeSet = new HashSet<>();

        double tolerance = 0.1 * sizeMultiplier;

        Integer topIdx = findVertexIndex(allPoints, new Vector(0, 1, 0).multiply(sizeMultiplier), tolerance);
        Integer bottomIdx = findVertexIndex(allPoints, new Vector(0, -1, 0).multiply(sizeMultiplier), tolerance);
        Integer frontIdx = findVertexIndex(allPoints, new Vector(0.5, 0, 0).multiply(sizeMultiplier), tolerance);
        Integer sideIdx = findVertexIndex(allPoints, new Vector(0, 0, 0.5).multiply(sizeMultiplier), tolerance);

        // Connect as trace() does
        if (topIdx != null && frontIdx != null) edgeSet.add(encodeEdge(topIdx, frontIdx));
        if (bottomIdx != null && frontIdx != null) edgeSet.add(encodeEdge(bottomIdx, frontIdx));
        if (frontIdx != null && sideIdx != null) edgeSet.add(encodeEdge(frontIdx, sideIdx));

        // Find and connect rotated versions
        Integer backIdx = findVertexIndex(allPoints, new Vector(-0.5, 0, 0).multiply(sizeMultiplier), tolerance);
        Integer leftIdx = findVertexIndex(allPoints, new Vector(0, 0, -0.5).multiply(sizeMultiplier), tolerance);

        if (topIdx != null && backIdx != null) edgeSet.add(encodeEdge(topIdx, backIdx));
        if (bottomIdx != null && backIdx != null) edgeSet.add(encodeEdge(bottomIdx, backIdx));
        if (backIdx != null && leftIdx != null) edgeSet.add(encodeEdge(backIdx, leftIdx));
        if (frontIdx != null && leftIdx != null) edgeSet.add(encodeEdge(frontIdx, leftIdx));
        if (topIdx != null && sideIdx != null) edgeSet.add(encodeEdge(topIdx, sideIdx));
        if (topIdx != null && leftIdx != null) edgeSet.add(encodeEdge(topIdx, leftIdx));
        if (bottomIdx != null && sideIdx != null) edgeSet.add(encodeEdge(bottomIdx, sideIdx));
        if (bottomIdx != null && leftIdx != null) edgeSet.add(encodeEdge(bottomIdx, leftIdx));

        // Connect the side points in a square around the center (missing center edges)
        if (frontIdx != null && backIdx != null) edgeSet.add(encodeEdge(frontIdx, backIdx));
        if (sideIdx != null && leftIdx != null) edgeSet.add(encodeEdge(sideIdx, leftIdx));

        return edgeSet.stream().mapToLong(Long::longValue).toArray();
    }

    /**
     * Generate edges for icosahedron - matches trace() calls in getPentagonVectors and generateIcosahedron
     */
    private long[] getIcosahedronEdges(List<Vector> allPoints, double sizeMultiplier) {
        Set<Long> edgeSet = new HashSet<>();

        double tolerance = 0.2 * sizeMultiplier;

        // Find top and bottom vertices
        Integer topIdx = findVertexIndex(allPoints, new Vector(0, 1, 0).multiply(sizeMultiplier), tolerance);
        Integer bottomIdx = findVertexIndex(allPoints, new Vector(0, -1, 0).multiply(sizeMultiplier), tolerance);

        // Find pentagon vertices - they're at specific angles around Y axis
        // Top pentagon: rotated around (1, 0.5, 0) at 0, 72, 144, 216, 288 degrees
        // Bottom pentagon: rotated around (1, -0.5, 0) at 36, 108, 180, 252, 324 degrees

        List<Integer> topPentagonIndices = new ArrayList<>();
        List<Integer> bottomPentagonIndices = new ArrayList<>();

        Vector topOffset = new Vector(1, 0.5, 0).multiply(sizeMultiplier);
        Vector bottomOffset = new Vector(1, -0.5, 0).multiply(sizeMultiplier);
        bottomOffset.rotateAroundY(2 * Math.PI / 5D / 2D);

        for (int i = 0; i < 5; i++) {
            Vector topVec = topOffset.clone().rotateAroundY(2 * Math.PI / 5D * i);
            Vector bottomVec = bottomOffset.clone().rotateAroundY(2 * Math.PI / 5D * i);

            Integer topPentIdx = findVertexIndex(allPoints, topVec, tolerance);
            Integer bottomPentIdx = findVertexIndex(allPoints, bottomVec, tolerance);

            if (topPentIdx != null) topPentagonIndices.add(topPentIdx);
            if (bottomPentIdx != null) bottomPentagonIndices.add(bottomPentIdx);
        }

        // Connect top to top pentagon vertices
        if (topIdx != null) {
            for (Integer pentIdx : topPentagonIndices) {
                edgeSet.add(encodeEdge(topIdx, pentIdx));
            }
        }

        // Connect bottom to bottom pentagon vertices
        if (bottomIdx != null) {
            for (Integer pentIdx : bottomPentagonIndices) {
                edgeSet.add(encodeEdge(bottomIdx, pentIdx));
            }
        }

        // Connect top pentagon vertices to each other (pentagon edges)
        for (int i = 0; i < topPentagonIndices.size(); i++) {
            int next = (i + 1) % topPentagonIndices.size();
            edgeSet.add(encodeEdge(topPentagonIndices.get(i), topPentagonIndices.get(next)));
        }

        // Connect bottom pentagon vertices to each other
        for (int i = 0; i < bottomPentagonIndices.size(); i++) {
            int next = (i + 1) % bottomPentagonIndices.size();
            edgeSet.add(encodeEdge(bottomPentagonIndices.get(i), bottomPentagonIndices.get(next)));
        }

        // Connect top pentagon to bottom pentagon (vertical edges)
        for (int i = 0; i < Math.min(topPentagonIndices.size(), bottomPentagonIndices.size()); i++) {
            edgeSet.add(encodeEdge(topPentagonIndices.get(i), bottomPentagonIndices.get(i)));
            // Also connect to next bottom vertex (as trace() does)
            if (i + 1 < topPentagonIndices.size() - 1) {
                edgeSet.add(encodeEdge(topPentagonIndices.get(i + 1), bottomPentagonIndices.get(i)));
            }
        }
        // Connect first top to last bottom
        if (!topPentagonIndices.isEmpty() && !bottomPentagonIndices.isEmpty()) {
            edgeSet.add(encodeEdge(topPentagonIndices.get(0), bottomPentagonIndices.get(4 % bottomPentagonIndices.size())));
        }

        return edgeSet.stream().mapToLong(Long::longValue).toArray();
    }

    /**
     * Find the index of a vertex in the points list that matches the target vector (within tolerance)
     */
    private Integer findVertexIndex(List<Vector> points, Vector target, double tolerance) {
        for (int i = 0; i < points.size(); i++) {
            if (points.get(i).distance(target) <= tolerance) {
                return i;
            }
        }
        return null;
    }

    private void clearLines() {
        for (DrawLine.LineData line : lineDataList) {
            if (line != null) line.remove();
        }
        lineDataList.clear();
        linesInitialized = false;
        playersViewingLines.clear(); // Clear player tracking to force fresh state
        lastLinesClearTime = System.currentTimeMillis();
    }

    /**
     * Called by {@link WormholeManager} when no players are within the wormhole's
     * nearby radius this tick. Tears down any in-memory line entities so they
     * can't accumulate as orphans across reload / restart cycles — players who
     * walk back will get a freshly recreated set on next tick.
     */
    public void onNoNearbyPlayers() {
        removeBedrockMarker();
        if (linesInitialized || !lineDataList.isEmpty()) {
            clearLines();
        }
    }

    private void tickBedrockMarker(List<Player> nearbyPlayers) {
        if (!WormholesConfig.isReducedParticlesMode() && !WormholesConfig.isNoParticlesMode()) {
            removeBedrockMarker();
            return;
        }
        if (bedrockWormholeMarker == null) {
            bedrockWormholeMarker = new BedrockWormholeMarker();
        }
        bedrockWormholeMarker.tick(wormhole, location, nearbyPlayers);
    }

    private void removeBedrockMarker() {
        if (bedrockWormholeMarker == null) {
            return;
        }
        bedrockWormholeMarker.remove();
        bedrockWormholeMarker = null;
    }

    /**
     * Maps the wormhole's particle color (RGB) to the closest matching concrete color
     */
    private Material getConcreteColorForWormhole() {
        org.bukkit.Color wormholeColor = wormhole.getParticleColor();
        int targetRGB = (wormholeColor.getRed() << 16) | (wormholeColor.getGreen() << 8) | wormholeColor.getBlue();

        // Find the closest matching concrete color
        int closestIndex = 0;
        double minDistance = Double.MAX_VALUE;

        for (int i = 0; i < CONCRETE_RGB_VALUES.length; i++) {
            int concreteRGB = CONCRETE_RGB_VALUES[i];
            double distance = colorDistance(targetRGB, concreteRGB);
            if (distance < minDistance) {
                minDistance = distance;
                closestIndex = i;
            }
        }

        return CONCRETE_COLORS_BY_RGB[closestIndex];
    }

    /**
     * Calculate color distance using Euclidean distance in RGB space
     */
    private double colorDistance(int rgb1, int rgb2) {
        int r1 = (rgb1 >> 16) & 0xFF;
        int g1 = (rgb1 >> 8) & 0xFF;
        int b1 = rgb1 & 0xFF;

        int r2 = (rgb2 >> 16) & 0xFF;
        int g2 = (rgb2 >> 8) & 0xFF;
        int b2 = rgb2 & 0xFF;

        int dr = r1 - r2;
        int dg = g1 - g2;
        int db = b1 - b2;

        return Math.sqrt(dr * dr + dg * dg + db * db);
    }
}
