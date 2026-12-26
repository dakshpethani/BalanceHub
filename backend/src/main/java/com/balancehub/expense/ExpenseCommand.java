package com.balancehub.expense;

import com.balancehub.auth.Problems.Failure;
import tools.jackson.databind.JsonNode;

import java.time.*;
import java.util.*;

record ExpenseCommand(String description, String category, LocalDate date, long total, String split,
                      SortedMap<String,Long> shares, UUID replacement) {
    static final Set<String> CATEGORIES = Set.of("FOOD","GROCERIES","RENT","UTILITIES","TRAVEL","ENTERTAINMENT","OTHER");
    private static final Set<String> FIELDS = Set.of("description","category","expenseDate","currency",
            "totalPaise","splitType","participantIds","shares","replacementOfId","groupId");

    static Failure invalid() { return new Failure(400,"VALIDATION_ERROR"); }

    private static String text(JsonNode node) {
        if (node==null || !node.isString()) throw invalid();
        return node.asString();
    }

    static UUID uuid(String value) {
        if (value==null || value.length()!=36) throw invalid();
        try {
            UUID id = UUID.fromString(value);
            if (!id.toString().equalsIgnoreCase(value)) throw invalid();
            return id;
        } catch (IllegalArgumentException ex) {
            throw invalid();
        }
    }

    private static long amount(JsonNode node) {
        String value = text(node);
        if (!value.matches("[1-9][0-9]{0,8}")) throw invalid();
        long paise = Long.parseLong(value);
        if (paise>100_000_000) throw invalid();
        return paise;
    }

    static ExpenseCommand parse(JsonNode body, UUID payer, LocalDate today) {
        if (!body.isObject() || !FIELDS.containsAll(body.propertyNames())) throw invalid();
        String description = text(body.get("description")).strip();
        String category = text(body.get("category"));
        if (description.isEmpty() || description.length()>200 || description.indexOf(0)>=0 ||
                !CATEGORIES.contains(category) || !"INR".equals(text(body.get("currency")))) throw invalid();
        LocalDate date;
        try {
            date = LocalDate.parse(text(body.get("expenseDate")));
        } catch (DateTimeException ex) {
            throw invalid();
        }
        if (date.getYear()<1 || date.isAfter(today)) throw invalid();
        long total = amount(body.get("totalPaise"));
        String split = text(body.get("splitType"));
        boolean equal = split.equals("EQUAL");
        boolean percent=split.equals("PERCENT");
        if ((!equal && !percent && !split.equals("EXACT")) || body.has(equal?"shares":"participantIds")) throw invalid();
        JsonNode entries = body.get(equal?"participantIds":"shares");
        if (entries==null || !entries.isArray() || entries.isEmpty() || entries.size()>51) throw invalid();

        var shares = new TreeMap<String,Long>();
        for (JsonNode entry : entries) {
            if (!equal && (!entry.isObject() || entry.size()!=2)) throw invalid();
            String user = uuid(text(equal?entry:entry.get("userId"))).toString();
            if (shares.put(user,equal?0L:amount(entry.get(percent?"basisPoints":"amountPaise")))!=null) throw invalid();
        }
        int others = shares.size() - (shares.containsKey(payer.toString())?1:0);
        if (others<1 || others>50) throw invalid();
        if (percent) {
            if (shares.values().stream().mapToLong(Long::longValue).sum()!=10000) throw invalid();
            var order=new ArrayList<>(shares.keySet());
            order.sort(Comparator.comparingLong(id -> -(total*shares.get(id)%10000)));
            shares.replaceAll((id,bp)->Math.multiplyExact(total,bp)/10000);
            long left=total-shares.values().stream().mapToLong(Long::longValue).sum();
            for(int i=0;i<left;i++) shares.merge(order.get(i),1L,Math::addExact);
            split="EXACT";
        }
        int index=0;
        long sum=0;
        for (var entry : shares.entrySet()) {
            if (equal) entry.setValue(Math.addExact(total/shares.size(),index++ < total%shares.size()?1L:0L));
            if (entry.getValue()==0) throw invalid();
            sum = Math.addExact(sum,entry.getValue());
        }
        if (sum!=total) throw invalid();
        UUID replacement = body.has("replacementOfId")?uuid(text(body.get("replacementOfId"))):null;
        return new ExpenseCommand(description,category,date,total,split,shares,replacement);
    }
}
