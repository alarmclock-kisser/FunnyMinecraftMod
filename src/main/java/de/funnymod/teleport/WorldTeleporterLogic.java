package de.funnymod.teleport;

/**
 * Testbare Logik für den WorldTeleporter ohne MC-Abhängigkeiten.
 */
public final class WorldTeleporterLogic {
    
    private WorldTeleporterLogic() {}
    
    /**
     * Bestimmt ob der WorldTeleporter als Item gedroppt werden soll.
     * 
     * @param isClientSide ob der Client ist (nur Server soll droppen)
     * @param hasPlayer ob ein Spieler den Block zerstört hat
     * @param blockWasDestroyed ob der Block zerstört wurde
     * @return true wenn der Block als Item gedroppt werden soll
     */
    public static boolean shouldDropAsItem(boolean isClientSide, boolean hasPlayer, boolean blockWasDestroyed) {
        // Nur auf dem Server droppen
        if (isClientSide) {
            return false;
        }
        
        // Nur wenn ein Spieler den Block zerstört hat
        if (!hasPlayer) {
            return false;
        }
        
        // Nur wenn der Block tatsächlich destroyed wurde
        if (!blockWasDestroyed) {
            return false;
        }
        
        return true;
    }
    
    /**
     * Bestimmt ob der Block die richtigen Properties für Self-Drop hat.
     * 
     * @param hardness die Hardness des Blocks (sollte >= 0 sein für Mining)
     * @param toolTier die Tool-Tier (0 = Hand, 1 = Holz, 2 = Stein, etc.)
     * @param requiredTier die benötigte Tool-Tier (-1 = keine, 0 = Hand, etc.)
     * @return true wenn der Block mit dem Tool gebrochen werden kann
     */
    public static boolean canBreakWithTool(float hardness, int toolTier, int requiredTier) {
        // Kann nicht brechen wenn Hardness negativ
        if (hardness < 0) {
            return false;
        }
        
        // Keine Tool-Anforderung → kann immer brechen
        if (requiredTier < 0) {
            return true;
        }
        
        // Tool-Tier muss >= required Tier sein
        return toolTier >= requiredTier;
    }
    
    /**
     * Bestimmt die Drop-Tier für einen Block.
     * 
     * @param blockHardness die Hardness des Blocks
     * @return die Drop-Tier (0 = Hand, 1 = Holz, 2 = Stein, etc.)
     */
    public static int calculateDropTier(float blockHardness) {
        // Hardness-basierte Tier-Zuweisung
        if (blockHardness < 0.1f) {
            return 0;  // Hand
        } else if (blockHardness < 1.0f) {
            return 1;  // Holz
        } else if (blockHardness < 2.0f) {
            return 2;  // Stein
        } else if (blockHardness < 4.0f) {
            return 3;  // Eisen
        } else {
            return 4;  // Diamant
        }
    }
}