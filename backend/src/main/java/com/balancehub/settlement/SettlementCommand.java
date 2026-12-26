package com.balancehub.settlement;

import com.balancehub.auth.Problems.Failure;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

record SettlementCommand(UUID connectionId,long amount,String method,String note) {
    private static final Set<String> FIELDS=Set.of("connectionId","amountPaise","method","currency","note","reference");
    private static final Set<String> METHODS=Set.of("CASH","UPI","BANK_TRANSFER","OTHER");

    static Failure invalid() { return new Failure(400,"VALIDATION_ERROR"); }

    static UUID uuid(String value) {
        if (value==null || value.length()!=36) throw invalid();
        try {
            var id=UUID.fromString(value);
            if (!id.toString().equalsIgnoreCase(value)) throw invalid();
            return id;
        } catch (IllegalArgumentException ex) { throw invalid(); }
    }

    private static String text(JsonNode value) {
        if (value==null || !value.isString()) throw invalid();
        return value.asString();
    }

    private static String optional(JsonNode value,int max) {
        if (value==null) return "";
        String result=text(value).strip();
        if (result.length()>max || result.codePoints().anyMatch(Character::isISOControl)) throw invalid();
        return result;
    }

    static SettlementCommand parse(JsonNode body) {
        if (!body.isObject() || !FIELDS.containsAll(body.propertyNames()) ||
                !"INR".equals(text(body.get("currency")))) throw invalid();
        String paise=text(body.get("amountPaise"));
        String method=text(body.get("method"));
        if (!paise.matches("[1-9][0-9]{0,8}") || Long.parseLong(paise)>100_000_000 || !METHODS.contains(method))
            throw invalid();
        return new SettlementCommand(uuid(text(body.get("connectionId"))),Long.parseLong(paise),method,
                optional(body.get("note"),250));
    }

    static String reference(JsonNode body) {
        String value=optional(body.get("reference"),64);
        if(!value.isEmpty() && !value.matches("[A-Za-z0-9._/-]+")) throw invalid();
        return value;
    }

    static String reason(String action,JsonNode body) {
        if (body==null || body.isObject() && body.isEmpty()) return "";
        if (!(action.equals("reject") || action.equals("dispute")) || !body.isObject() || body.size()!=1 || !body.has("reason")) throw invalid();
        return optional(body.get("reason"),200);
    }
}
