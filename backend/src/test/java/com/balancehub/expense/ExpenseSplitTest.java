package com.balancehub.expense;

import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;

class ExpenseSplitTest {
    @Test
    void equalSplitsConservePaiseRegardlessOfSelectionOrder() {
        var mapper = new JsonMapper();
        var random = new Random(13);
        var date = LocalDate.of(2026,1,1);
        for(int size=2;size<=51;size++) {
            var ids = new ArrayList<String>();
            for(int i=0;i<size;i++) ids.add(new UUID(random.nextLong(),random.nextLong()).toString());
            var payer = UUID.fromString(ids.getFirst());
            for(long total : new long[]{size,size+1,100000000,random.nextLong(size,100000001)}) {
                var sorted = ids.stream().sorted().toList();
                Collections.shuffle(ids, random);
                var body = mapper.valueToTree(Map.of("participantIds",ids,"splitType","EQUAL",
                        "currency","INR","totalPaise",String.valueOf(total),"expenseDate",date.toString(),
                        "description","Pilot","category","OTHER"));
                var shares = ExpenseCommand.parse(body,payer,date).shares();
                long sum = 0;
                for(int i=0;i<size;i++) {
                    long amount=shares.get(sorted.get(i));
                    assertThat(amount).isEqualTo(total/size+(i<total%size?1:0)).isPositive();
                    sum=Math.addExact(sum,amount);
                }
                assertThat(sum).isEqualTo(total);
            }
        }
    }
}
