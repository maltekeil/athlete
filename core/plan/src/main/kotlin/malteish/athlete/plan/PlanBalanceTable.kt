package malteish.athlete.plan

/** One projection for the on-screen table and the fresh snapshot taken before writing the CSV. */
object PlanBalanceTable {
    fun of(planId: String, balances: List<WeeklyBalance>): DataTable = DataTable(
        "plan-vs-actual-$planId",
        listOf(
            TableColumn("week_start"), TableColumn("planned_date"), TableColumn("session_key"),
            TableColumn("title"), TableColumn("status"), TableColumn("plan_changed_since"),
        ),
        balances.flatMap { b ->
            b.entries.map { e ->
                listOf(b.weekStart, e.localDate, e.sessionKey, e.target.title, e.status.name.lowercase(), e.planChangedSince?.toString())
            } + b.quotas.map { q ->
                val status = "${q.count} of ${q.times}" + (if (!q.owed) ", removed" else "") + (if (q.paused) ", paused" else "")
                listOf(b.weekStart, null, "quota:${q.quotaKey}", q.quota.title, status, null)
            }
        },
        timeBase = "plan week by planned local date, Monday to Sunday outside plan weeks, shorter at boundaries",
        filter = "plan $planId, every week with planned sessions or weekly quotas",
        gaps = "plan_changed_since compares the pinned session with the plan at week end or today for a running week. " +
            "Empty for open or paused sessions, unavailable comparisons and quotas. A quota has no planned_date. Its status is counted of asked.",
    )

    /** Keep the selection across a week boundary. A missing or ambiguous row must never select a neighbour. */
    fun selected(fresh: DataTable, selection: DataTable): DataTable {
        require(fresh.view == selection.view)
        val byKey = fresh.rows.groupBy { it.take(3) }
        val rows = selection.rows.map { row ->
            val matches = byKey.getValue(row.take(3))
            matches.singleOrNull() ?: matches.first { it == row }
        }
        return fresh.copy(rows = rows, filter = "${fresh.filter}, selected ${rows.size} of ${fresh.rows.size} rows")
    }
}
