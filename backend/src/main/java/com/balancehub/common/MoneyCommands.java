package com.balancehub.common;

import com.balancehub.auth.Problems.Failure;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.security.*;
import java.util.*;

@Component
public class MoneyCommands {
    private final JdbcClient db;
    private final ObjectMapper json;

    MoneyCommands(JdbcClient db, ObjectMapper json) {
        this.db=db;
        this.json=json;
    }

    private String hash(Object command) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(command)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @Transactional(propagation=Propagation.MANDATORY)
    public JsonNode once(UUID actor, UUID key, String route, Object command, int status,
                          java.util.function.Supplier<?> write) {
        String digest = hash(command);
        // PostgreSQL waits on an in-flight duplicate. The next statement sees its committed result.
        UUID reservation = UUID.randomUUID();
        int inserted = db.sql("""
                INSERT INTO idempotency_keys(id,actor_id,method,route,key,request_hash)
                VALUES (?,?,'POST',?,?,?)
                ON CONFLICT (actor_id,method,route,key) DO NOTHING
                """).params(reservation,actor,route,key,digest).update();
        if (inserted==0) {
            var prior = db.sql("""
                    SELECT request_hash,response_body::text AS body FROM idempotency_keys
                    WHERE actor_id=? AND method='POST' AND route=? AND key=?
                    """).params(actor,route,key).query().singleRow();
            if (!digest.equals(prior.get("request_hash"))) throw new Failure(409,"IDEMPOTENCY_CONFLICT");
            return json.readTree((String)prior.get("body"));
        }
        JsonNode result=json.valueToTree(write.get());
        db.sql("UPDATE idempotency_keys SET response_status=?,response_body=CAST(? AS jsonb) WHERE id=?")
                .params(status,json.writeValueAsString(result),reservation).update();
        return result;
    }
}
