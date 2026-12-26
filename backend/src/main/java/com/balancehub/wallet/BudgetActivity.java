package com.balancehub.wallet;

/** One private, paise-denominated basis for planning reports and limit alerts. */
final class BudgetActivity {
    private BudgetActivity() {}

    // Bind start/end as local calendar dates. A wallet debit is never a second expense share.
    static final String SQL = """
            SELECT w.id,w.kind,w.amount_paise,w.description,w.category,w.fund_source AS source,
                   (w.created_at AT TIME ZONE 'Asia/Kolkata')::date AS day,w.created_at
            FROM wallet_transactions w
            WHERE w.wallet_id=:actor AND w.kind IN ('CASH_IN','CASH_OUT','PERSONAL_EXPENSE')
              AND w.created_at >= CAST(:start AS timestamp) AT TIME ZONE 'Asia/Kolkata'
              AND w.created_at < CAST(:end AS timestamp) AT TIME ZONE 'Asia/Kolkata'
            UNION ALL
            SELECT s.id,'SHARED_EXPENSE',s.amount_paise,e.description,e.category,'ALLOCATION',
                   e.expense_date,s.created_at
            FROM expense_shares s JOIN expenses e ON e.id=s.expense_id
            WHERE s.user_id=:actor AND s.status IN ('SELF','APPROVED')
              AND e.expense_date>=:start AND e.expense_date<:end
            """;
}
