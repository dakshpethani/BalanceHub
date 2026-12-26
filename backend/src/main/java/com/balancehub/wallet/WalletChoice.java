package com.balancehub.wallet;

import com.balancehub.auth.Problems.Failure;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

// Keep wallet choices out of shared DTOs and preserve the hashes of pre-wallet commands.
public record WalletChoice(boolean enabled,JsonNode body) {
    public static WalletChoice parse(JsonNode input) {
        if (input==null || !input.has("useWallet")) return new WalletChoice(false,input);
        if (!input.get("useWallet").isBoolean()) throw new Failure(400,"VALIDATION_ERROR");
        ObjectNode copy=((ObjectNode)input).deepCopy();
        copy.remove("useWallet");
        return new WalletChoice(input.get("useWallet").asBoolean(),copy);
    }

    private record WithWallet(Object command,boolean useWallet) {}
    public static Object intent(Object command,boolean enabled) {
        return enabled ? new WithWallet(command,true) : command;
    }
}
