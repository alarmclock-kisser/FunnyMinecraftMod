package de.funnymod.client.abyss;

import de.funnymod.abyss.AbyssClientCompatibility;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;

import java.util.concurrent.CompletableFuture;

/** Answers the server's optional full-depth capability query. Vanilla clients simply do not answer it. */
public final class AbyssClientCompatibilityClient {
    private AbyssClientCompatibilityClient() {}

    public static void initialize() {
        ClientLoginNetworking.registerGlobalReceiver(AbyssClientCompatibility.QUERY_CHANNEL,
                (client, listener, query, callbacks) ->
                        CompletableFuture.completedFuture(AbyssClientCompatibility.responsePayload(query)));
    }
}
