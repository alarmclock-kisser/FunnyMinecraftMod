package de.funnymod.teleport;

/**
 * Testbare Logik für den Hearthstone ohne MC-Abhängigkeiten.
 */
public final class HearthstoneLogic {
    
    private HearthstoneLogic() {}
    
    /**
     * Bestimmt das Ziel für den weltgebundenen Hearthstone.
     * 
     * @param respawnWorldName Name der Welt, in der der Respawn-Punkt liegt
     * @param currentWorldName Name der aktuellen Welt
     * @param respawnPos Die Respawn-Position (kann null sein)
     * @return Ziel-Information: {@link Target}.sameWorld() wenn Respawn-Punkt in aktueller Welt ist,
     *         {@link Target}.fallbackToCurrentWorldSpawn() wenn Respawn-Punkt woanders ist
     */
    public static Target resolveTarget(String respawnWorldName, String currentWorldName, boolean hasRespawnPos) {
        if (!hasRespawnPos) {
            return Target.noRespawnPoint();
        }
        
        if (respawnWorldName == null || currentWorldName == null) {
            return Target.fallbackToCurrentWorldSpawn();
        }
        
        if (respawnWorldName.equals(currentWorldName)) {
            return Target.sameWorld(respawnWorldName);
        }
        
        return Target.fallbackToCurrentWorldSpawn();
    }
    
    /**
     * Ziel-Information für den Hearthstone-Teleport.
     */
    public static final class Target {
        private final String worldName;
        private final boolean useCurrentWorldSpawn;
        private final boolean hasRespawnPoint;
        
        private Target(String worldName, boolean useCurrentWorldSpawn, boolean hasRespawnPoint) {
            this.worldName = worldName;
            this.useCurrentWorldSpawn = useCurrentWorldSpawn;
            this.hasRespawnPoint = hasRespawnPoint;
        }
        
        public static Target sameWorld(String worldName) {
            return new Target(worldName, false, true);
        }
        
        public static Target fallbackToCurrentWorldSpawn() {
            return new Target(null, true, true);
        }
        
        public static Target noRespawnPoint() {
            return new Target(null, false, false);
        }
        
        /**
         * @return true wenn der Respawn-Punkt in der aktuellen Welt ist
         */
        public boolean sameWorld() {
            return !useCurrentWorldSpawn && worldName != null;
        }
        
        /**
         * @return true wenn zum Welt-Spawn der aktuellen Welt teleportiert werden soll
         */
        public boolean useCurrentWorldSpawn() {
            return useCurrentWorldSpawn;
        }
        
        /**
         * @return true wenn überhaupt ein Respawn-Punkt existiert
         */
        public boolean hasRespawnPoint() {
            return hasRespawnPoint;
        }
        
        /**
         * @return die Welt in der teleportiert werden soll (oder null wenn Welt-Spawn verwendet wird)
         */
        public String worldName() {
            return worldName;
        }
    }
}