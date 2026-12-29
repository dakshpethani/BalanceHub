package com.balancehub.auth;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Collections;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class ClientAddress {
    private final Set<String> proxies;

    ClientAddress(@Value("${BH_TRUSTED_PROXIES:}") String configured) {
        var trusted=new java.util.HashSet<String>();
        if(!configured.isBlank()) {
            for(String entry:configured.split(",",-1)) {
                String address=literal(entry.trim());
                if(address==null) throw new IllegalArgumentException("Expected explicit trusted proxy addresses");
                trusted.add(address);
            }
        }
        proxies=Set.copyOf(trusted);
    }

    String of(HttpServletRequest request) {
        String peer=literal(request.getRemoteAddr());
        if(peer==null) return "unknown";
        if(!proxies.contains(peer)) return peer;
        // The single trusted edge must overwrite this header. Never walk a caller-supplied chain.
        var values=Collections.list(request.getHeaders("X-Forwarded-For"));
        String origin=values.size()==1 ? literal(values.getFirst().trim()) : null;
        return origin==null ? peer : origin;
    }

    private static String literal(String input) {
        if(input==null || input.length()>45) return null;
        if(input.contains(":")) {
            if(!input.matches("[0-9A-Fa-f:.]+")) return null;
        } else if(!input.matches("[0-9]{1,3}([.][0-9]{1,3}){3}")) return null;
        try { return InetAddress.getByName(input).getHostAddress(); }
        catch(UnknownHostException invalid) { return null; }
    }
}
