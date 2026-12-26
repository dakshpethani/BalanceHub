package com.balancehub.wallet;

import org.junit.jupiter.api.Test;
import static java.math.BigInteger.valueOf;
import static org.assertj.core.api.Assertions.assertThat;

class BudgetTest {
    @Test
    void reserveOnceRoundDownAndIncludeToday() {
        assertThat(PlanningService.daily(valueOf(1000),valueOf(800),valueOf(100),3)).isEqualTo(valueOf(233));
        assertThat(PlanningService.daily(valueOf(800),valueOf(1000),valueOf(100),1)).isEqualTo(valueOf(700));
        assertThat(PlanningService.daily(valueOf(800),valueOf(1000),valueOf(900),31)).isZero();
        assertThat(PlanningService.daily(valueOf(800),valueOf(-1),valueOf(0),1)).isZero();
    }
}
